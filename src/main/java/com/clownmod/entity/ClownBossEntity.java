package com.clownmod.entity;

import java.util.List;

import com.clownmod.ModSounds;
import net.minecraft.block.BlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.ActiveTargetGoal;
import net.minecraft.entity.ai.goal.LookAroundGoal;
import net.minecraft.entity.ai.goal.LookAtEntityGoal;
import net.minecraft.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.entity.ai.goal.RevengeGoal;
import net.minecraft.entity.ai.goal.SwimGoal;
import net.minecraft.entity.ai.goal.WanderAroundFarGoal;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.boss.BossBar;
import net.minecraft.entity.boss.ServerBossBar;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.mob.VexEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.SmallFireballEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.packet.s2c.play.StopSoundS2CPacket;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.joml.Vector3f;

/**
 * Le Clown aux Quatre Visages.
 *
 * Phases 1-2 : 4 têtes / 4 émotions (joie, colère, tristesse, folie), phase 2 sous 50 % de vie.
 * Phase 3 (sous 25 %) : il s'arrête, parle, ses têtes explosent ; il ne reste qu'une tête de rage
 * et une faux apparaît dans sa main (balayage, onde de faux, charge, hurlement).
 */
public class ClownBossEntity extends HostileEntity {

    private static final TrackedData<Integer> HEAD_STEP =
            DataTracker.registerData(ClownBossEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Integer> ACTION =
            DataTracker.registerData(ClownBossEntity.class, TrackedDataHandlerRegistry.INTEGER);
    /** 0 = normal, 1 = transformation en cours, 2 = forme de rage (une tête + faux). */
    private static final TrackedData<Integer> RAGE_STATE =
            DataTracker.registerData(ClownBossEntity.class, TrackedDataHandlerRegistry.INTEGER);

    public static final int ACT_NONE = 0, ACT_WINDUP = 1, ACT_SLAM = 2, ACT_CAST = 3, ACT_CRY = 4, ACT_TELE = 5,
            ACT_TRANSFORM = 6, ACT_SWING = 7, ACT_WAVE = 8, ACT_DASH = 9, ACT_SCREAM = 10,
            ACT_PILLARS = 11, ACT_RAIN = 12, ACT_HARVEST = 13, ACT_SPAWN = 14, ACT_TOP = 15, ACT_STUN = 16, ACT_STOMP = 17;
    public static final int SPIN_TIME = 36;
    public static final int SPAWN_TIME = 130;
    public static final int TRANSFORM_TIME = 410;

    private static final BossBar.Color[] BAR_COLORS = {
            BossBar.Color.YELLOW, BossBar.Color.RED, BossBar.Color.BLUE, BossBar.Color.PURPLE
    };
    private static final float[][] EMO_COLORS = {
            {1f, 0.8f, 0.1f}, {1f, 0.12f, 0.1f}, {0.25f, 0.45f, 1f}, {0.75f, 0.15f, 1f}
    };
    private static final float[][] CONFETTI = {
            {1f, 0.15f, 0.2f}, {1f, 0.85f, 0.1f}, {0.2f, 0.5f, 1f}, {0.2f, 0.9f, 0.4f}, {1f, 0.4f, 0.8f}
    };
    private static final float[] RAGE_RED = {0.9f, 0.05f, 0.05f};

    private static final SoundEvent NOTE_BASEDRUM = snd("block.note_block.basedrum");
    private static final SoundEvent NOTE_BASS = snd("block.note_block.bass");
    private static final SoundEvent HEARTBEAT = snd("entity.warden.heartbeat");
    private static final SoundEvent WOOD_HIT = snd("block.wood.hit");
    private static final SoundEvent GOLEM_STEP = snd("entity.iron_golem.step");
    private static final SoundEvent GHAST_WARN = snd("entity.ghast.warn");
    private static final SoundEvent GENERIC_EXPLODE = snd("entity.generic.explode");

    private final ServerBossBar bossBar =
            new ServerBossBar(getDisplayName(), BossBar.Color.YELLOW, BossBar.Style.NOTCHED_10);

    // --- état serveur ---
    private boolean spawned = false;
    private int spawnTicks = 0;
    private int sayCooldown = 0;
    // nouvelles attaques de phase 1 (2 par visage)
    private int p1Mode = 0, p1Timer = 0, p1Aux = 0;
    private final double[] bx = new double[6], bz = new double[6];
    private double by = 0;
    private int bCount = 0;
    private final double[] chDir = new double[2];
    private final List<double[]> puddles = new java.util.ArrayList<>();
    private final List<double[]> shocks = new java.util.ArrayList<>();
    private int activeEmotion = 0;
    private int spinTicks = 0;
    private int switchTimer = 240;
    private int attackTimer = 60;
    private int slamStart = 0;
    private boolean slamming = false;
    private int windup = 0, castDelay = 0, teleDelay = 0;
    private int actionTicks = 0;
    private int ringT = 0, ringKind = 0;
    private double ringMax = 0;
    private boolean phase2 = false;
    // phase de rage
    private int rageTicks = 0;
    private int rageMode = 0;      // 0 libre, 1 balayage, 2 onde, 3 élan, 4 charge, 5 hurlement
    private int rageTimer = 0;
    private int rageCount = 0;

    // --- état client (animation) ---
    public float headAngle;
    public float prevHeadAngle;
    public int settleAge = 100;
    public int actionAge = 100;
    /** 0..1 : à quel point la faux est portée derrière la tête (pose d'attente de la phase de rage). */
    public float carryBlend = 0f;

    public ClownBossEntity(EntityType<? extends ClownBossEntity> type, World world) {
        super(type, world);
        this.experiencePoints = 150;
        this.setPersistent();
    }

    public static DefaultAttributeContainer.Builder createClownAttributes() {
        return HostileEntity.createHostileAttributes()
                .add(EntityAttributes.GENERIC_MAX_HEALTH, 300.0)
                .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.28)
                .add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 8.0)
                .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 40.0)
                .add(EntityAttributes.GENERIC_ARMOR, 6.0)
                .add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 0.8);
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        super.initDataTracker(builder);
        builder.add(HEAD_STEP, 0);
        builder.add(ACTION, 0);
        builder.add(RAGE_STATE, 0);
    }

    @Override
    protected void initGoals() {
        this.goalSelector.add(0, new SwimGoal(this));
        this.goalSelector.add(2, new MeleeAttackGoal(this, 1.0, false));
        this.goalSelector.add(5, new WanderAroundFarGoal(this, 0.8));
        this.goalSelector.add(6, new LookAtEntityGoal(this, PlayerEntity.class, 12.0f));
        this.goalSelector.add(7, new LookAroundGoal(this));
        this.targetSelector.add(1, new RevengeGoal(this));
        this.targetSelector.add(2, new ActiveTargetGoal<>(this, PlayerEntity.class, true));
    }

    // ------------------------------------------------------------------ API visuelle

    public int getEmotion() {
        return Math.floorMod(this.dataTracker.get(HEAD_STEP), 4);
    }

    public int getAction() {
        return this.dataTracker.get(ACTION);
    }

    public int getRageState() {
        return this.dataTracker.get(RAGE_STATE);
    }

    public boolean isHeadTurning() {
        return Math.abs(this.dataTracker.get(HEAD_STEP) * 90f - this.headAngle) > 2f;
    }

    @Override
    public void onTrackedDataSet(TrackedData<?> data) {
        super.onTrackedDataSet(data);
        if (ACTION.equals(data)) {
            this.actionAge = 0;
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (this.getWorld().isClient) {
            updateClientAnimation();
        }
    }

    private void updateClientAnimation() {
        float target = this.dataTracker.get(HEAD_STEP) * 90f;
        this.prevHeadAngle = this.headAngle;
        if (this.actionAge < 1000) this.actionAge++;
        float carryTarget = (getRageState() == 2 && getAction() == ACT_NONE) ? 1f : 0f;
        this.carryBlend += (carryTarget - this.carryBlend) * 0.18f;
        if (this.age < 3) {
            this.headAngle = this.prevHeadAngle = target;
            return;
        }
        float delta = target - this.headAngle;
        float move = Math.max(delta * 0.12f, Math.min(delta, 3.0f));
        this.headAngle += move;
        if (Math.abs(target - this.headAngle) < 0.1f) this.headAngle = target;
        if (Math.abs(target - this.headAngle) > 1f) this.settleAge = 0;
        else if (this.settleAge < 1000) this.settleAge++;
    }

    // ------------------------------------------------------------------ outils

    private static SoundEvent snd(String path) {
        return SoundEvent.of(Identifier.of("minecraft", path));
    }

    private static float pitchOf(float semitones) {
        return (float) Math.pow(2.0, MathHelper.clamp(semitones, -12f, 12f) / 12.0);
    }

    private static DustParticleEffect dust(float[] c, float scale) {
        return new DustParticleEffect(new Vector3f(c[0], c[1], c[2]), scale);
    }

    private ServerWorld sw() {
        return (ServerWorld) this.getWorld();
    }

    private int cd(int base) {
        return this.getHealth() < this.getMaxHealth() / 2f ? (int) (base * 0.65f) : base;
    }

    private double headY() {
        return getY() + 3.4;
    }

    private void burst(ParticleEffect p, int n, double spread) {
        sw().spawnParticles(p, getX(), getBodyY(0.6), getZ(), n, spread, spread, spread, 0.05);
    }

    private void setAction(int action, int duration) {
        this.dataTracker.set(ACTION, action);
        this.actionTicks = duration;
    }

    private void tickAction() {
        if (actionTicks > 0 && --actionTicks == 0) {
            this.dataTracker.set(ACTION, ACT_NONE);
        }
    }

    private boolean idle() {
        return windup == 0 && castDelay == 0 && teleDelay == 0 && !slamming && p1Mode == 0;
    }

    private List<LivingEntity> around(double r) {
        return getWorld().getEntitiesByClass(LivingEntity.class, getBoundingBox().expand(r),
                e -> e != this && e.isAlive() && !e.isSpectator()
                        && !(e instanceof VexEntity) && !(e instanceof ClownBossEntity)
                        && e.squaredDistanceTo(this) <= r * r);
    }

    /** Le clown parle : voix (son) + texte discret en bas d'écran, plus de message dans le chat. */
    /** Volume réduit en phase de rage (il faisait trop de bruit). */
    private float rv(float v) {
        return getRageState() == 2 ? v * 0.5f : v;
    }

    private void say(String key, SoundEvent voice) {
        MutableText line = Text.translatable(key).formatted(Formatting.DARK_RED, Formatting.ITALIC);
        playSound(voice, 3.0f, 1.0f);
        for (ServerPlayerEntity p : sw().getPlayers()) {
            if (p.squaredDistanceTo(this) < 64.0 * 64.0) p.sendMessage(line, true);
        }
    }

    // ------------------------------------------------------------------ VFX : anneaux

    private void drawRing(double r, ParticleEffect a, ParticleEffect b) {
        int pts = Math.max(10, (int) (r * 4.5));
        for (int k = 0; k < pts; k++) {
            double ang = 2 * Math.PI * k / pts;
            sw().spawnParticles(k % 2 == 0 ? a : b, getX() + Math.cos(ang) * r, getY() + 0.15,
                    getZ() + Math.sin(ang) * r, 1, 0.05, 0.15, 0.05, 0.0);
        }
    }

    private ParticleEffect[] ringFx(int kind) {
        return switch (kind) {
            case 0 -> new ParticleEffect[] { dust(CONFETTI[random.nextInt(CONFETTI.length)], 1.3f), ParticleTypes.FIREWORK };
            case 1 -> new ParticleEffect[] { ParticleTypes.FLAME, ParticleTypes.LARGE_SMOKE };
            case 2 -> new ParticleEffect[] { ParticleTypes.SPLASH, dust(EMO_COLORS[2], 1.4f) };
            case 3 -> new ParticleEffect[] { ParticleTypes.PORTAL, dust(EMO_COLORS[3], 1.4f) };
            default -> new ParticleEffect[] { dust(RAGE_RED, 1.6f), ParticleTypes.SOUL_FIRE_FLAME };
        };
    }

    private void startRing(int kind, double max) {
        this.ringT = 1;
        this.ringKind = kind;
        this.ringMax = max;
    }

    private void tickRing() {
        if (ringT <= 0) return;
        double r = ringT * 0.9;
        if (r > ringMax) {
            ringT = 0;
            return;
        }
        ParticleEffect[] fx = ringFx(ringKind);
        drawRing(r, fx[0], fx[1]);
        ringT++;
    }

    // ------------------------------------------------------------------ musique de boss
    private int musicTrack = 0;   // 0 aucune, 1 thème (phases 1-2), 2 rage
    private int musicTimer = 0;
    private int calmTicks = 0;

    /** Joue en boucle la bonne piste : thème pendant le combat, silence pendant la transformation, rage ensuite. */
    private void updateMusic(boolean fighting, boolean silent) {
        int rs = getRageState();
        if (fighting) calmTicks = 0; else calmTicks++;
        int desired = (silent || rs == 1 || calmTicks > 120) ? 0 : (rs == 2 ? 2 : 1);
        if (desired != musicTrack) {
            stopMusic();
            musicTrack = desired;
            musicTimer = 0;
        }
        if (musicTrack == 0) return;
        if (musicTimer <= 0) {
            getWorld().playSound(null, getX(), getY(), getZ(),
                    musicTrack == 2 ? ModSounds.MUSIC_RAGE : ModSounds.MUSIC_THEME, SoundCategory.RECORDS, 4.0f, 1.0f);
            musicTimer = musicTrack == 2 ? 1024 : 960;
        }
        musicTimer--;
    }

    private void stopMusic() {
        if (getWorld() instanceof ServerWorld w) {
            for (ServerPlayerEntity p : w.getPlayers()) {
                if (p.squaredDistanceTo(this) < 160.0 * 160.0) {
                    p.networkHandler.sendPacket(new StopSoundS2CPacket(Identifier.of("clownmod", "boss_theme"), SoundCategory.RECORDS));
                    p.networkHandler.sendPacket(new StopSoundS2CPacket(Identifier.of("clownmod", "boss_rage"), SoundCategory.RECORDS));
                }
            }
        }
        musicTrack = 0;
    }

    private void phaseHeartbeat() {
        if (phase2 && age % 40 == 0) playSound(HEARTBEAT, 0.8f, 0.9f);
    }

    // ------------------------------------------------------------------ boucle principale

    @Override
    protected void mobTick() {
        super.mobTick();
        bossBar.setPercent(getHealth() / getMaxHealth());
        tickAction();
        tickRing();
        tickWave();
        tickShocks();
        tickPuddles();
        LivingEntity musicTarget = getTarget();
        if (!spawned) {
            spawned = true;
            startSpawn();
        }
        if (sayCooldown > 0) sayCooldown--;
        updateMusic(musicTarget != null && musicTarget.isAlive(), spawnTicks > 0);
        if (spawnTicks > 0) {
            spawnTick();
            return;
        }

        int rs = getRageState();
        if (rs == 1) {
            transformTick();
            return;
        }
        if (rs == 0 && getHealth() < getMaxHealth() * 0.25f) {
            startTransform();
            return;
        }

        if (!phase2 && getHealth() < getMaxHealth() * 0.5f) enterPhase2();
        if (phase2 && age % 4 == 0) {
            sw().spawnParticles(ParticleTypes.LARGE_SMOKE, getX(), getY() + 1.5, getZ(), 2, 0.5, 1.2, 0.5, 0.01);
        }

        if (rs == 2) {
            rageTick(getTarget());
            return;
        }

        // ---- rotation des têtes
        if (spinTicks > 0) {
            spinTicks--;
            getNavigation().stop();
            spinVfx();
            if (spinTicks % 9 == 0) playSound(WOOD_HIT, 1.0f, 0.7f);
            if (spinTicks % 4 == 0) {
                playSound(ModSounds.MUSIC_BOX, 1.0f, pitchOf(-12 + (SPIN_TIME - spinTicks) * 0.6f));
            }
            if (spinTicks == 0) onSpinEnd();
            return;
        }

        LivingEntity target = getTarget();
        if (target == null || !target.isAlive()) {
            slamming = false;
            windup = castDelay = teleDelay = 0;
            p1Mode = 0;
            return;
        }

        phaseHeartbeat();

        switchTimer--;
        if (switchTimer <= 0 && idle()) {
            startSpin();
            return;
        }
        if (attackTimer > 0) attackTimer--;
        if (p1Mode != 0) {
            p1Tick(target);
            return;
        }
        if (tryNewAttack(target)) return;

        switch (activeEmotion) {
            case 0 -> joy(target);
            case 1 -> anger(target);
            case 2 -> sadness(target);
            default -> madness(target);
        }
    }

    private void enterPhase2() {
        phase2 = true;
        say("dialogue.clownmod.half", ModSounds.VOICE_HALF);
        sayCooldown = 360;
        startRing(4, 14);
        playSound(SoundEvents.ENTITY_RAVAGER_ROAR, 3.0f, 0.5f);
        playSound(ModSounds.GROWL, 3.0f, 0.55f);
        burst(ParticleTypes.LARGE_SMOKE, 60, 1.5);
        addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, 1000000, 0, false, false));
    }

    // ================================================================== APPARITION

    private void startSpawn() {
        spawnTicks = SPAWN_TIME;
        setAction(ACT_SPAWN, SPAWN_TIME);
        sayCooldown = 600;
        playSound(GENERIC_EXPLODE, 1.2f, 0.4f);
        playSound(HEARTBEAT, 2.0f, 0.7f);
    }

    /** Il sort de terre (0-50), bondit en confettis (50), salue et se présente (62), tour de têtes final. */
    private void spawnTick() {
        int e = SPAWN_TIME - spawnTicks;
        spawnTicks--;
        getNavigation().stop();
        setVelocity(getVelocity().multiply(0, 1, 0));
        ServerWorld w = sw();
        for (ServerPlayerEntity pl : w.getPlayers()) {          // mode cinématique : joueur figé, caméra braquée sur le boss
            if (pl.squaredDistanceTo(this) > 40.0 * 40.0) continue;
            double ty = getY() + (e < 50 ? 0.4 + e * 0.04 : 3.4);
            double ddx = getX() - pl.getX(), ddz = getZ() - pl.getZ(), ddy = ty - pl.getEyeY();
            float yaw = (float) (MathHelper.atan2(ddz, ddx) * 57.29577951308232) - 90f;
            float pitch = (float) -(MathHelper.atan2(ddy, Math.sqrt(ddx * ddx + ddz * ddz)) * 57.29577951308232);
            float ny = MathHelper.lerpAngleDegrees(0.2f, pl.getYaw(), yaw);
            float np = MathHelper.lerp(0.2f, pl.getPitch(), pitch);
            pl.networkHandler.requestTeleport(pl.getX(), pl.getY(), pl.getZ(), ny, np);
            if (e % 60 == 0) pl.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 90, 4, false, false));
        }
        if (e < 50) {
            if (e % 2 == 0) {
                w.spawnParticles(ParticleTypes.CLOUD, getX(), getY() + 0.2, getZ(), 4, 1.3, 0.05, 1.3, 0.02);
                w.spawnParticles(ParticleTypes.ASH, getX(), getY() + 0.3, getZ(), 6, 1.4, 0.3, 1.4, 0.0);
            }
            if (e % 4 == 0) playSound(ModSounds.MUSIC_BOX, 1.4f, pitchOf(-12 + e * 0.45f));
            if (e % 10 == 5) playSound(HEARTBEAT, 1.6f, 0.7f + e * 0.01f);
            if (e == 20) playSound(ModSounds.WHISPER, 2.5f, 0.7f);
        } else if (e == 50) {
            playSound(ModSounds.HONK, 3.5f, 1.0f);
            playSound(GENERIC_EXPLODE, 1.5f, 1.2f);
            for (float[] c : CONFETTI) w.spawnParticles(dust(c, 1.6f), getX(), headY(), getZ(), 40, 1.5, 1.2, 1.5, 0.3);
            w.spawnParticles(ParticleTypes.FIREWORK, getX(), headY(), getZ(), 80, 1.5, 1.0, 1.5, 0.25);
            startRing(0, 9);
            for (LivingEntity ent : around(6)) {
                ent.takeKnockback(1.0, getX() - ent.getX(), getZ() - ent.getZ());
            }
        }
        if (e > 50 && e < 120 && e % 2 == 0) {              // pluie de confettis pendant le salut
            float[] c = CONFETTI[random.nextInt(CONFETTI.length)];
            w.spawnParticles(dust(c, 1.2f), getX(), getY() + 4.5, getZ(), 6, 2.0, 0.5, 2.0, 0.0);
        }
        if (e == 62) say("dialogue.clownmod.intro", ModSounds.VOICE_INTRO);
        if (spawnTicks == 0) {                               // tour de têtes complet : on retombe sur le même visage
            this.dataTracker.set(HEAD_STEP, this.dataTracker.get(HEAD_STEP) + 4);
            this.spinTicks = SPIN_TIME;
            playSound(ModSounds.HEAD_SPIN, 2.2f, 1.0f);
        }
    }

    // ================================================================== PHASE 3 : TRANSFORMATION

    private void startTransform() {
        this.rageTicks = 0;
        this.spinTicks = 0;
        this.slamming = false;
        this.windup = this.castDelay = this.teleDelay = 0;
        this.ringT = 0;
        this.p1Mode = 0;
        this.shocks.clear();
        this.puddles.clear();
        if (!phase2) {
            phase2 = true;
            addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, 1000000, 0, false, false));
        }
        this.dataTracker.set(RAGE_STATE, 1);
        setAction(ACT_TRANSFORM, TRANSFORM_TIME + 20);
        this.bossBar.setColor(BossBar.Color.RED);
        getNavigation().stop();
        playSound(ModSounds.SOB, 3.0f, 0.5f);
    }

    private void transformTick() {
        rageTicks++;
        getNavigation().stop();
        setVelocity(getVelocity().multiply(0, 1, 0));
        float p = Math.min(rageTicks / (float) TRANSFORM_TIME, 1f);

        // chaque tête fuit sa couleur : spirale de plus en plus violente
        for (int i = 0; i < 4; i++) {
            double ang = i * Math.PI / 2 + age * 0.3;
            sw().spawnParticles(dust(EMO_COLORS[i], 1.6f), getX() + Math.cos(ang) * 1.1, headY(),
                    getZ() + Math.sin(ang) * 1.1, 2 + (int) (p * 6), 0.2, 0.3, 0.2, 0.05 + 0.1 * p);
        }
        if (age % 3 == 0) {
            sw().spawnParticles(ParticleTypes.ELECTRIC_SPARK, getX(), headY(), getZ(), 3 + (int) (p * 10), 0.8, 0.6, 0.8, 0.3);
        }
        if (age % 5 == 0) {
            sw().spawnParticles(ParticleTypes.LARGE_SMOKE, getX(), headY() + 0.5, getZ(), 2, 0.5, 0.3, 0.5, 0.02);
        }
        int beat = Math.max(4, (int) (22 - p * 18));
        if (rageTicks % beat == 0) playSound(HEARTBEAT, 2.2f, 0.8f + p * 0.6f);

        // il parle (voix + texte en bas d'écran)
        switch (rageTicks) {
            case 10 -> say("dialogue.clownmod.rage.1", ModSounds.VOICE_1);
            case 60 -> say("dialogue.clownmod.rage.2", ModSounds.VOICE_2);
            case 170 -> { say("dialogue.clownmod.rage.3", ModSounds.VOICE_3); startRing(3, 8); }
            case 320 -> { say("dialogue.clownmod.rage.4", ModSounds.VOICE_4); startRing(4, 10); }
            default -> { }
        }
        if (rageTicks >= TRANSFORM_TIME) explodeHeads();
    }

    private void explodeHeads() {
        this.dataTracker.set(RAGE_STATE, 2);
        this.activeEmotion = 1;
        this.attackTimer = 50;
        this.rageMode = 0;
        this.rageTimer = 0;
        setAction(ACT_SCREAM, 40);

        playSound(ModSounds.HEAD_EXPLODE, 5.0f, 1.0f);
        playSound(GENERIC_EXPLODE, 4.0f, 0.6f);
        playSound(ModSounds.ROAR, 4.0f, 0.6f);

        ServerWorld w = sw();
        double hx = getX(), hy = headY(), hz = getZ();
        w.spawnParticles(ParticleTypes.EXPLOSION_EMITTER, hx, hy, hz, 3, 0.8, 0.5, 0.8, 0);
        for (float[] c : EMO_COLORS) w.spawnParticles(dust(c, 2.0f), hx, hy, hz, 70, 1.6, 1.2, 1.6, 0.25);
        w.spawnParticles(ParticleTypes.FIREWORK, hx, hy, hz, 120, 1.5, 1.2, 1.5, 0.3);
        w.spawnParticles(ParticleTypes.FLAME, hx, hy, hz, 120, 1.2, 1.0, 1.2, 0.25);
        w.spawnParticles(ParticleTypes.LAVA, hx, hy, hz, 40, 1.0, 0.8, 1.0, 0.0);
        w.spawnParticles(ParticleTypes.SOUL_FIRE_FLAME, hx, hy, hz, 80, 1.2, 1.0, 1.2, 0.2);
        w.spawnParticles(ParticleTypes.LARGE_SMOKE, hx, hy, hz, 80, 1.5, 1.0, 1.5, 0.1);
        startRing(4, 16);

        for (LivingEntity e : around(9)) {
            e.damage(getDamageSources().mobAttack(this), 6.0f);
            e.takeKnockback(2.2, getX() - e.getX(), getZ() - e.getZ());
        }

        this.bossBar.setColor(BossBar.Color.RED);
        this.bossBar.setStyle(BossBar.Style.NOTCHED_20);
        this.bossBar.setName(Text.translatable("entity.clownmod.clown_boss_rage"));
        addStatusEffect(new StatusEffectInstance(StatusEffects.STRENGTH, 1000000, 1, false, false));
    }

    // ================================================================== PHASE 3 : FORME DE RAGE

    private final List<double[]> waves = new java.util.ArrayList<>();
    private double sweepDx, sweepDz;
    private final double[] pilX = new double[6], pilZ = new double[6];
    private double pilY;
    private int pilCount = 0;
    private int tauntTimer = 240;

    private SoundEvent tauntSound(int n) {
        return switch (n) {
            case 1 -> ModSounds.TAUNT_1;
            case 2 -> ModSounds.TAUNT_2;
            default -> ModSounds.TAUNT_3;
        };
    }

    /**
     * Modes : 0 libre, 1 armement du balayage, 9 balayage en cours, 2 onde, 3 élan, 4 charge, 5 hurlement,
     * 6 piliers de flammes, 7 pluie de feu, 8 moisson (aspiration + tourbillon).
     */
    private void rageTick(LivingEntity target) {
        // ambiance : couronne de flammes, fumée, braises, battements de cœur
        if (age % 2 == 0) {
            sw().spawnParticles(ParticleTypes.FLAME, getX(), headY() + 0.7, getZ(), 3, 0.5, 0.4, 0.5, 0.03);
            sw().spawnParticles(ParticleTypes.SOUL_FIRE_FLAME, getX(), headY() + 0.2, getZ(), 1, 0.6, 0.3, 0.6, 0.02);
        }
        if (age % 3 == 0) {
            sw().spawnParticles(ParticleTypes.LARGE_SMOKE, getX(), headY() + 1.1, getZ(), 1, 0.4, 0.3, 0.4, 0.02);
        }
        if (age % 5 == 0) {
            sw().spawnParticles(dust(RAGE_RED, 1.3f), getX(), getY() + 1.8, getZ(), 4, 0.7, 1.0, 0.7, 0.0);
        }
        if (age % 40 == 0) { // braises qui retombent autour de lui
            sw().spawnParticles(ParticleTypes.LAVA, getX(), getY() + 3.0, getZ(), 4, 3.0, 1.0, 3.0, 0.0);
        }
        if (age % 32 == 0) playSound(HEARTBEAT, rv(0.9f), 0.7f);
        if (age % 420 == 0) playSound(ModSounds.ROAR, rv(1.2f), 0.9f);

        if (target == null || !target.isAlive()) {
            rageMode = 0;
            return;
        }
        if (rageTimer > 0) rageTimer--;

        if (rageMode == 0 && --tauntTimer <= 0) {          // il provoque de temps en temps
            tauntTimer = 240 + random.nextInt(200);
            int n = 1 + random.nextInt(3);
            say("dialogue.clownmod.taunt." + n, tauntSound(n));
        }

        switch (rageMode) {
            case 0 -> {
                if (attackTimer > 0) attackTimer--;
                else chooseRageAttack(target);
            }
            case 1 -> { // armement du balayage
                getNavigation().stop();
                getLookControl().lookAt(target, 60f, 60f);
                sw().spawnParticles(ParticleTypes.SOUL_FIRE_FLAME, getX(), getY() + 1.5, getZ(), 2, 0.8, 0.5, 0.8, 0.02);
                if (rageTimer == 0) {
                    Vec3d f = getRotationVec(1.0f);
                    Vec3d h = new Vec3d(f.x, 0, f.z).normalize();
                    sweepDx = h.x;
                    sweepDz = h.z;
                    rageMode = 9;
                    rageTimer = 5;
                    playSound(ModSounds.SCYTHE_SWING, rv(2.8f), 0.9f);
                    playSound(ModSounds.GROWL, rv(2.0f), 0.6f);
                }
            }
            case 9 -> { // balayage : l'arc se dessine tick par tick, de droite à gauche
                getNavigation().stop();
                sweepSlice(Math.toRadians(-110 + (4 - rageTimer) * 55));
                if (rageTimer == 0) {
                    rageMode = 0;
                    attackTimer = cd(35);
                }
            }
            case 2 -> { // onde de faux
                getNavigation().stop();
                getLookControl().lookAt(target, 60f, 60f);
                sw().spawnParticles(ParticleTypes.SOUL_FIRE_FLAME, getX(), getY() + 3.0, getZ(), 3, 0.5, 0.5, 0.5, 0.05);
                if (rageTimer == 0) {
                    launchWaves(target);
                    rageMode = 0;
                    attackTimer = cd(40);
                }
            }
            case 3 -> { // élan avant la charge
                getNavigation().stop();
                getLookControl().lookAt(target, 60f, 60f);
                sw().spawnParticles(ParticleTypes.LARGE_SMOKE, getX(), getY() + 0.2, getZ(), 3, 0.6, 0.1, 0.6, 0.02);
                if (rageTimer == 0) {
                    rageMode = 4;
                    rageTimer = 16;
                    playSound(ModSounds.ROAR, rv(2.5f), 1.3f);
                }
            }
            case 4 -> { // charge, puis coup de faux
                Vec3d d = target.getPos().subtract(getPos());
                Vec3d h = new Vec3d(d.x, 0, d.z).normalize().multiply(1.15);
                setVelocity(h.x, getVelocity().y, h.z);
                velocityModified = true;
                getLookControl().lookAt(target, 60f, 60f);
                sw().spawnParticles(ParticleTypes.SOUL_FIRE_FLAME, getX(), getY() + 0.3, getZ(), 4, 0.4, 0.2, 0.4, 0.02);
                sw().spawnParticles(ParticleTypes.SWEEP_ATTACK, getX(), getY() + 1.2, getZ(), 1, 0, 0, 0, 0);
                if (squaredDistanceTo(target) < 9 || rageTimer == 0) {
                    rageMode = 1;
                    rageTimer = 12;
                    setAction(ACT_SWING, 20);
                    getNavigation().stop();
                }
            }
            case 5 -> { // hurlement : onde de choc, aveuglement, vex
                getNavigation().stop();
                sw().spawnParticles(ParticleTypes.LARGE_SMOKE, getX(), getY() + 2.5, getZ(), 4, 0.7, 0.7, 0.7, 0.05);
                if (rageTimer == 0) {
                    for (LivingEntity e : around(10)) {
                        e.damage(getDamageSources().mobAttack(this), 6.0f);
                        e.takeKnockback(2.0, getX() - e.getX(), getZ() - e.getZ());
                        if (e instanceof PlayerEntity) e.addStatusEffect(new StatusEffectInstance(StatusEffects.DARKNESS, 80, 0));
                    }
                    startRing(4, 14);
                    burst(ParticleTypes.EXPLOSION, 3, 1.5);
                    spawnVexes(target);
                    rageMode = 0;
                    attackTimer = cd(45);
                }
            }
            case 6 -> { // piliers de flammes : cercles rouges au sol, puis éruption
                getNavigation().stop();
                getLookControl().lookAt(target, 60f, 60f);
                for (int k = 0; k < pilCount; k++) {
                    for (int j = 0; j < 8; j++) {
                        double a = j * Math.PI / 4 + age * 0.2;
                        sw().spawnParticles(dust(RAGE_RED, 1.2f), pilX[k] + Math.cos(a) * 2.3, pilY + 0.1,
                                pilZ[k] + Math.sin(a) * 2.3, 1, 0, 0, 0, 0);
                    }
                    if (rageTimer < 20) {
                        sw().spawnParticles(ParticleTypes.FLAME, pilX[k], pilY + 0.2, pilZ[k], 2, 0.8, 0.05, 0.8, 0.02);
                    }
                }
                if (rageTimer == 0) {
                    eruptPillars();
                    rageMode = 0;
                    attackTimer = cd(40);
                }
            }
            case 7 -> { // pluie de feu
                getNavigation().stop();
                if (age % 3 == 0) {
                    double x = target.getX() + (random.nextDouble() - 0.5) * 18;
                    double z = target.getZ() + (random.nextDouble() - 0.5) * 18;
                    double y = target.getY() + 14;
                    sw().spawnParticles(dust(RAGE_RED, 1.5f), x, y, z, 6, 0.4, 0.4, 0.4, 0.0);
                    SmallFireballEntity f = new SmallFireballEntity(getWorld(), this, new Vec3d(0, -1, 0));
                    f.setPosition(x, y, z);
                    f.setVelocity(0, -1.3, 0);
                    getWorld().spawnEntity(f);
                }
                if (rageTimer % 10 == 0) {
                    sw().spawnParticles(ParticleTypes.LARGE_SMOKE, getX(), getY() + 4, getZ(), 6, 0.5, 0.5, 0.5, 0.1);
                }
                if (rageTimer == 0) {
                    rageMode = 0;
                    attackTimer = cd(50);
                }
            }
            default -> { // moisson : il aspire les joueurs, puis tourbillonne
                getNavigation().stop();
                int el = 40 - rageTimer;
                if (el <= 22) {
                    for (LivingEntity e : around(18)) {
                        if (e instanceof PlayerEntity) {
                            Vec3d d = getPos().subtract(e.getPos());
                            Vec3d h = new Vec3d(d.x, 0, d.z).normalize().multiply(0.13);
                            e.addVelocity(h.x, 0.02, h.z);
                            e.velocityModified = true;
                        }
                    }
                    for (int k = 0; k < 3; k++) { // âmes aspirées
                        double a = random.nextDouble() * Math.PI * 2;
                        double x = getX() + Math.cos(a) * 12, z = getZ() + Math.sin(a) * 12;
                        sw().spawnParticles(ParticleTypes.SOUL, x, getY() + 1, z, 0, (getX() - x) * 0.02, 0.01, (getZ() - z) * 0.02, 1.0);
                    }
                } else {
                    double a = age * 0.6;
                    for (int k = 0; k < 4; k++) {
                        double aa = a + k * Math.PI / 2;
                        for (double r : new double[] { 3.0, 5.0 }) {
                            sw().spawnParticles(ParticleTypes.SWEEP_ATTACK, getX() + Math.cos(aa) * r, getY() + 1.3,
                                    getZ() + Math.sin(aa) * r, 1, 0, 0, 0, 0);
                        }
                    }
                    if (el == 23) playSound(ModSounds.SCYTHE_SWING, rv(3.0f), 0.7f);
                }
                if (rageTimer == 0) {
                    harvestFinisher();
                    rageMode = 0;
                    attackTimer = cd(50);
                }
            }
        }
    }

    private void chooseRageAttack(LivingEntity target) {
        double dist = Math.sqrt(squaredDistanceTo(target));
        rageCount++;
        getLookControl().lookAt(target, 60f, 60f);
        int r = random.nextInt(100);
        if (rageCount % 5 == 0) {
            rageMode = 5;
            rageTimer = 30;
            setAction(ACT_SCREAM, 30);
            playSound(ModSounds.ROAR, rv(3.5f), 0.8f);
        } else if (dist < 6.5) {
            if (r < 45) startSweep();
            else if (r < 65) startHarvest();
            else if (r < 85) startPillars(target);
            else startWave();
        } else if (dist < 18) {
            if (r < 30) startWave();
            else if (r < 55) startDash();
            else if (r < 80) startPillars(target);
            else startRain();
        } else {
            if (r < 40) startRain();
            else if (r < 80) startWave();
            else startDash();
        }
    }

    private void startSweep() {
        rageMode = 1;
        rageTimer = 12;
        setAction(ACT_SWING, 20);
        playSound(ModSounds.GROWL, rv(2.0f), 0.7f);
    }

    private void startWave() {
        rageMode = 2;
        rageTimer = 12;
        setAction(ACT_WAVE, 16);
        playSound(ModSounds.GROWL, rv(2.0f), 0.8f);
    }

    private void startDash() {
        rageMode = 3;
        rageTimer = 10;
        setAction(ACT_DASH, 10);
        playSound(GHAST_WARN, rv(2.0f), 0.6f);
    }

    private void startRain() {
        rageMode = 7;
        rageTimer = 60;
        setAction(ACT_RAIN, 62);
        playSound(ModSounds.ROAR, rv(3.0f), 1.0f);
    }

    private void startHarvest() {
        rageMode = 8;
        rageTimer = 40;
        setAction(ACT_HARVEST, 42);
        playSound(ModSounds.ROAR, rv(3.0f), 0.7f);
    }

    private void startPillars(LivingEntity target) {
        rageMode = 6;
        rageTimer = 45;
        setAction(ACT_PILLARS, 50);
        pilCount = 5;
        pilY = target.getY();
        pilX[0] = target.getX();
        pilZ[0] = target.getZ();
        for (int k = 1; k < pilCount; k++) {
            double a = random.nextDouble() * Math.PI * 2;
            double d = 3.0 + random.nextDouble() * 4.0;
            pilX[k] = target.getX() + Math.cos(a) * d;
            pilZ[k] = target.getZ() + Math.sin(a) * d;
        }
        playSound(GHAST_WARN, rv(2.5f), 0.5f);
    }

    /** Une tranche du balayage : particules + dégâts dans un cône de ±38° autour de l'angle courant. */
    private void sweepSlice(double ang) {
        double c = Math.cos(ang), s = Math.sin(ang);
        double dx = sweepDx * c + sweepDz * s;
        double dz = sweepDz * c - sweepDx * s;
        for (double r : new double[] { 2.2, 3.4, 4.6, 5.8 }) {
            sw().spawnParticles(ParticleTypes.SWEEP_ATTACK, getX() + dx * r, getY() + 1.3, getZ() + dz * r, 1, 0, 0, 0, 0);
        }
        sw().spawnParticles(ParticleTypes.SOUL_FIRE_FLAME, getX() + dx * 5.8, getY() + 1.3, getZ() + dz * 5.8, 3, 0.15, 0.25, 0.15, 0.02);
        for (LivingEntity e : around(6.8)) {
            double ex = e.getX() - getX(), ez = e.getZ() - getZ();
            double len = Math.sqrt(ex * ex + ez * ez);
            if (len < 0.001 || (ex * dx + ez * dz) / len >= 0.788) {
                e.damage(getDamageSources().mobAttack(this), 14.0f);
                e.takeKnockback(1.8, getX() - e.getX(), getZ() - e.getZ());
            }
        }
    }

    /** Onde(s) de faux : croissant qui avance en ligne droite ; 3 ondes en éventail sous 15 % de vie. */
    private void launchWaves(LivingEntity target) {
        Vec3d d = target.getPos().subtract(getPos());
        Vec3d h = new Vec3d(d.x, 0, d.z).normalize();
        int n = getHealth() < getMaxHealth() * 0.15f ? 3 : 1;
        for (int k = 0; k < n; k++) {
            double ang = (k - (n - 1) / 2.0) * 0.45;
            double c = Math.cos(ang), s = Math.sin(ang);
            double dx = h.x * c + h.z * s, dz = h.z * c - h.x * s;
            waves.add(new double[] { getX() + dx * 1.5, getY() + 0.2, getZ() + dz * 1.5, dx, dz, 16, 0 });
        }
        playSound(ModSounds.SCYTHE_SWING, rv(3.0f), 0.7f);
        playSound(ModSounds.ROAR, rv(2.0f), 1.2f);
    }

    private void tickWave() {
        if (waves.isEmpty()) return;
        java.util.Iterator<double[]> it = waves.iterator();
        while (it.hasNext()) {
            double[] w = it.next();
            w[5]--;
            if (w[5] < 0) {
                it.remove();
                continue;
            }
            w[0] += w[3] * 1.3;
            w[2] += w[4] * 1.3;
            boolean tear = w[6] > 0.5;
            double px = -w[4], pz = w[3];
            for (int k = -3; k <= 3; k++) {
                double off = k * 0.8;
                double cx = w[0] + px * off - w[3] * Math.abs(k) * 0.15;
                double cz = w[2] + pz * off - w[4] * Math.abs(k) * 0.15;
                if (tear) {
                    sw().spawnParticles(ParticleTypes.SPLASH, cx, w[1] + 0.5, cz, 2, 0.1, 0.3, 0.1, 0.0);
                    sw().spawnParticles(dust(EMO_COLORS[2], 1.4f), cx, w[1] + 0.9, cz, 1, 0.1, 0.4, 0.1, 0.0);
                } else {
                    sw().spawnParticles(ParticleTypes.SOUL_FIRE_FLAME, cx, w[1] + 0.4, cz, 1, 0.05, 0.1, 0.05, 0.0);
                    if (k % 2 == 0) sw().spawnParticles(ParticleTypes.SWEEP_ATTACK, cx, w[1] + 1.0, cz, 1, 0, 0, 0, 0);
                }
            }
            List<LivingEntity> hit = getWorld().getEntitiesByClass(LivingEntity.class,
                    new Box(w[0] - 2.2, w[1] - 1, w[2] - 2.2, w[0] + 2.2, w[1] + 2.5, w[2] + 2.2),
                    ent -> ent != this && ent.isAlive() && !ent.isSpectator()
                            && !(ent instanceof VexEntity) && !(ent instanceof ClownBossEntity));
            for (LivingEntity e : hit) {
                e.damage(getDamageSources().mobAttack(this), tear ? 7.0f : 12.0f);
                e.takeKnockback(1.2, -w[3], -w[4]);
                if (tear) e.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 70, 1));
            }
        }
    }

    private void eruptPillars() {
        for (int k = 0; k < pilCount; k++) {
            double x = pilX[k], z = pilZ[k];
            List<LivingEntity> hit = getWorld().getEntitiesByClass(LivingEntity.class,
                    new Box(x - 2.5, pilY - 1, z - 2.5, x + 2.5, pilY + 4, z + 2.5),
                    ent -> ent != this && ent.isAlive() && !ent.isSpectator()
                            && !(ent instanceof VexEntity) && !(ent instanceof ClownBossEntity));
            for (LivingEntity e : hit) {
                e.damage(getDamageSources().mobAttack(this), 11.0f);
                e.setVelocity(e.getVelocity().add(0, 0.9, 0));
                e.velocityModified = true;
            }
            sw().spawnParticles(ParticleTypes.FLAME, x, pilY + 2.5, z, 50, 0.6, 2.5, 0.6, 0.05);
            sw().spawnParticles(ParticleTypes.LAVA, x, pilY + 1.0, z, 12, 0.6, 0.5, 0.6, 0.0);
            sw().spawnParticles(ParticleTypes.SOUL_FIRE_FLAME, x, pilY + 1.5, z, 20, 0.4, 1.5, 0.4, 0.05);
            sw().spawnParticles(ParticleTypes.EXPLOSION, x, pilY + 0.5, z, 1, 0, 0, 0, 0);
        }
        playSound(GENERIC_EXPLODE, rv(2.0f), 0.8f);
        playSound(ModSounds.SCYTHE_SWING, rv(2.0f), 0.6f);
    }

    private void harvestFinisher() {
        for (LivingEntity e : around(7.8)) {
            e.damage(getDamageSources().mobAttack(this), 16.0f);
            e.takeKnockback(2.4, getX() - e.getX(), getZ() - e.getZ());
        }
        for (int k = 0; k < 24; k++) {
            double a = k * Math.PI / 12;
            sw().spawnParticles(ParticleTypes.SWEEP_ATTACK, getX() + Math.cos(a) * 5.5, getY() + 1.2, getZ() + Math.sin(a) * 5.5, 1, 0, 0, 0, 0);
        }
        startRing(4, 10);
        playSound(ModSounds.SCYTHE_SWING, rv(3.0f), 0.6f);
        playSound(ModSounds.GROWL, rv(2.5f), 0.6f);
    }

    private void spawnVexes(LivingEntity target) {
        int vexes = getWorld().getEntitiesByClass(VexEntity.class, getBoundingBox().expand(30), v -> true).size();
        if (vexes >= 4) return;
        for (int i = 0; i < 2; i++) {
            VexEntity v = EntityType.VEX.create(getWorld());
            if (v == null) continue;
            v.refreshPositionAndAngles(getX() + random.nextInt(5) - 2, getY() + 1.5,
                    getZ() + random.nextInt(5) - 2, 0, 0);
            v.setOwner(this);
            v.setLifeTicks(20 * 20);
            v.setTarget(target);
            getWorld().spawnEntity(v);
        }
    }

    // ================================================================== PHASES 1-2 : NOUVELLES ATTAQUES (2 par visage)

    /** Choisit une des 2 nouvelles attaques du visage actuel (une fois sur deux environ, sinon l'attaque classique). */
    private boolean tryNewAttack(LivingEntity target) {
        if (!idle() || !isOnGround()) return false;
        boolean ready = activeEmotion == 2 ? attackTimer == 21 : attackTimer <= 0;   // tristesse : décidé avant l'anneau de télégraphie
        if (!ready || random.nextInt(100) >= 55) return false;
        double dist = Math.sqrt(squaredDistanceTo(target));
        boolean second = random.nextBoolean();
        switch (activeEmotion) {
            case 0 -> { if (second && dist > 4 && dist < 22) startTop(target); else startBalloons(target); }
            case 1 -> { if (second || dist < 5) startStomp(); else startBull(target); }
            case 2 -> { if (second) startTearWaves(); else startPuddles(target); }
            default -> { if (second) startTriple(); else startBoxes(target); }
        }
        return true;
    }

    private void pickSpots(LivingEntity target, int count, double minD, double maxD) {
        bCount = count;
        by = target.getY();
        bx[0] = target.getX();
        bz[0] = target.getZ();
        for (int k = 1; k < count; k++) {
            double a = random.nextDouble() * Math.PI * 2;
            double d = minD + random.nextDouble() * (maxD - minD);
            bx[k] = target.getX() + Math.cos(a) * d;
            bz[k] = target.getZ() + Math.sin(a) * d;
        }
    }

    // ---- JOIE 1 : pluie de ballons (cercles colorés au sol, ballons qui tombent, explosion de confettis)
    private void startBalloons(LivingEntity target) {
        p1Mode = 1;
        p1Timer = 50;
        pickSpots(target, 5, 2.5, 7.0);
        setAction(ACT_RAIN, 52);
        playSound(ModSounds.WHISTLE, 1.6f, 1.2f);
        playSound(ModSounds.KAZOO, 1.4f, 1.0f);
    }

    // ---- JOIE 2 : toupie (il tournoie vers le joueur en laissant une traînée de confettis)
    private void startTop(LivingEntity target) {
        p1Mode = 2;
        p1Timer = 10;
        chDir[0] = 0;
        chDir[1] = 0;
        setAction(ACT_TOP, 38);
        playSound(ModSounds.WHISTLE, 1.6f, 0.9f);
    }

    // ---- COLÈRE 1 : charge de taureau (esquivable ; s'il rate, il s'écrase et prend 50 % de dégâts en plus)
    private void startBull(LivingEntity target) {
        p1Mode = 4;
        p1Timer = 14;
        setAction(ACT_DASH, 14);
        playSound(GHAST_WARN, 1.6f, 0.7f);
        playSound(ModSounds.GROWL, 1.6f, 1.2f);
    }

    // ---- COLÈRE 2 : coup de pied au sol (3 ondes de feu qu'on esquive en sautant)
    private void startStomp() {
        p1Mode = 7;
        p1Timer = 22;
        setAction(ACT_STOMP, 30);
        playSound(ModSounds.BOING, 1.8f, 0.8f);
        playSound(GHAST_WARN, 1.4f, 0.9f);
    }

    // ---- TRISTESSE 1 : mares de larmes (zones qui ralentissent et font mal pendant 7 s)
    private void startPuddles(LivingEntity target) {
        p1Mode = 8;
        p1Timer = 25;
        pickSpots(target, 3, 3.0, 5.0);
        setAction(ACT_CRY, 25);
        playSound(ModSounds.SOB, 1.4f, 1.1f);
    }

    // ---- TRISTESSE 2 : torrent de larmes (3 vagues en éventail qui ralentissent)
    private void startTearWaves() {
        p1Mode = 9;
        p1Timer = 24;
        setAction(ACT_CRY, 24);
        playSound(ModSounds.SOB, 1.6f, 0.9f);
    }

    // ---- FOLIE 1 : boîtes à surprise (explosion + effet aléatoire : nausée, cécité, lévitation, lenteur, projection)
    private void startBoxes(LivingEntity target) {
        p1Mode = 10;
        p1Timer = 40;
        pickSpots(target, 4, 2.0, 5.0);
        setAction(ACT_RAIN, 42);
        playSound(ModSounds.KAZOO, 1.4f, 0.8f);
        playSound(ModSounds.GLITCH, 1.4f, 1.2f);
    }

    // ---- FOLIE 2 : triple saut (3 téléportations autour du joueur, onde de choc à chaque arrivée)
    private void startTriple() {
        p1Mode = 11;
        p1Timer = 48;
        p1Aux = 0;
        playSound(ModSounds.GLITCH, 1.8f, 0.9f);
    }

    private void p1Tick(LivingEntity target) {
        ServerWorld w = sw();
        if (p1Timer > 0) p1Timer--;
        switch (p1Mode) {
            case 1 -> { // pluie de ballons
                getNavigation().stop();
                getLookControl().lookAt(target, 60f, 60f);
                for (int k = 0; k < bCount; k++) {
                    float[] c = CONFETTI[(k + age / 8) % CONFETTI.length];
                    for (int j = 0; j < 6; j++) {
                        double a = j * Math.PI / 3 + age * 0.25;
                        w.spawnParticles(dust(c, 1.1f), bx[k] + Math.cos(a) * 2.6, by + 0.1, bz[k] + Math.sin(a) * 2.6, 1, 0, 0, 0, 0);
                    }
                    if (p1Timer < 28) {
                        double yy = by + 0.6 + 9.0 * (p1Timer / 28.0);
                        w.spawnParticles(dust(c, 2.4f), bx[k], yy, bz[k], 3, 0.2, 0.2, 0.2, 0.0);
                        w.spawnParticles(dust(new float[] { 0.9f, 0.9f, 0.9f }, 0.6f), bx[k], yy - 0.8, bz[k], 1, 0.02, 0.4, 0.02, 0.0);
                    }
                }
                if (p1Timer == 0) {
                    for (int k = 0; k < bCount; k++) {
                        groundShock(bx[k], by, bz[k], 2.8, 8.0f, 1.5);
                        for (float[] c : CONFETTI) w.spawnParticles(dust(c, 1.5f), bx[k], by + 1.0, bz[k], 12, 1.2, 0.8, 1.2, 0.2);
                        w.spawnParticles(ParticleTypes.FIREWORK, bx[k], by + 1.0, bz[k], 14, 0.8, 0.6, 0.8, 0.15);
                    }
                    playSound(ModSounds.BALLOON_POP, 2.2f, 1.0f);
                    p1Mode = 0;
                    attackTimer = cd(70);
                }
            }
            case 2 -> { // toupie : armement
                getNavigation().stop();
                getLookControl().lookAt(target, 60f, 60f);
                w.spawnParticles(ParticleTypes.CLOUD, getX(), getY() + 0.1, getZ(), 3, 0.7, 0.05, 0.7, 0.02);
                if (p1Timer == 0) {
                    p1Mode = 3;
                    p1Timer = 28;
                    playSound(ModSounds.KAZOO, 1.8f, 1.1f);
                }
            }
            case 3 -> { // toupie : il fonce en tournant (se réoriente toutes les 5 ticks : on peut l'esquiver)
                if (p1Timer % 5 == 0 || (chDir[0] == 0 && chDir[1] == 0)) {
                    Vec3d d = target.getPos().subtract(getPos());
                    Vec3d h = new Vec3d(d.x, 0, d.z).normalize();
                    chDir[0] = h.x;
                    chDir[1] = h.z;
                }
                setVelocity(chDir[0] * 0.85, getVelocity().y, chDir[1] * 0.85);
                velocityModified = true;
                float[] c = CONFETTI[random.nextInt(CONFETTI.length)];
                w.spawnParticles(dust(c, 1.4f), getX(), getY() + 1.5, getZ(), 6, 1.2, 1.0, 1.2, 0.05);
                w.spawnParticles(ParticleTypes.CLOUD, getX(), getY() + 0.2, getZ(), 2, 0.6, 0.05, 0.6, 0.02);
                if (age % 5 == 0) groundShock(getX(), getY(), getZ(), 3.0, 7.0f, 1.6);
                if (p1Timer == 0) {
                    p1Mode = 0;
                    attackTimer = cd(80);
                }
            }
            case 4 -> { // taureau : il gratte le sol
                getNavigation().stop();
                getLookControl().lookAt(target, 60f, 60f);
                w.spawnParticles(ParticleTypes.LARGE_SMOKE, getX(), getY() + 0.2, getZ(), 3, 0.6, 0.1, 0.6, 0.02);
                if (p1Timer == 0) {
                    Vec3d d = target.getPos().subtract(getPos());
                    Vec3d h = new Vec3d(d.x, 0, d.z).normalize();
                    chDir[0] = h.x;
                    chDir[1] = h.z;
                    p1Mode = 5;
                    p1Timer = 24;
                    playSound(ModSounds.GROWL, 2.0f, 0.8f);
                }
            }
            case 5 -> { // taureau : charge en ligne droite (direction verrouillée)
                setVelocity(chDir[0] * 1.25, getVelocity().y, chDir[1] * 1.25);
                velocityModified = true;
                w.spawnParticles(ParticleTypes.FLAME, getX(), getY() + 0.3, getZ(), 6, 0.5, 0.2, 0.5, 0.03);
                w.spawnParticles(ParticleTypes.LARGE_SMOKE, getX(), getY() + 1.0, getZ(), 2, 0.5, 0.5, 0.5, 0.02);
                boolean hit = false;
                for (LivingEntity e : around(2.7)) {
                    e.damage(getDamageSources().mobAttack(this), 12.0f);
                    e.takeKnockback(2.4, getX() - e.getX(), getZ() - e.getZ());
                    hit = true;
                }
                if (hit) {
                    playSound(GENERIC_EXPLODE, 1.2f, 0.9f);
                    p1Mode = 0;
                    attackTimer = cd(60);
                } else if (horizontalCollision || p1Timer == 0) {   // raté : il s'écrase et reste étourdi
                    p1Mode = 6;
                    p1Timer = 36;
                    setAction(ACT_STUN, 36);
                    playSound(ModSounds.CYMBAL, 2.0f, 0.8f);
                    playSound(GENERIC_EXPLODE, 1.6f, 0.6f);
                    w.spawnParticles(ParticleTypes.EXPLOSION, getX(), getY() + 1.0, getZ(), 2, 0.6, 0.4, 0.6, 0);
                }
            }
            case 6 -> { // étourdi
                getNavigation().stop();
                setVelocity(0, getVelocity().y, 0);
                if (age % 4 == 0) w.spawnParticles(ParticleTypes.CRIT, getX(), getY() + 4.1, getZ(), 4, 0.5, 0.1, 0.5, 0.3);
                if (p1Timer == 0) {
                    p1Mode = 0;
                    attackTimer = cd(60);
                }
            }
            case 7 -> { // coup de pied au sol : 3 anneaux de feu
                getNavigation().stop();
                getLookControl().lookAt(target, 60f, 60f);
                if (p1Timer > 6) w.spawnParticles(ParticleTypes.SMOKE, getX(), getY() + 0.2, getZ(), 2, 0.6, 0.05, 0.6, 0.01);
                if (p1Timer == 6) {
                    for (int k = 0; k < 3; k++) shocks.add(new double[] { getX(), getY(), getZ(), 0.0, k * 9.0 });
                    playSound(GENERIC_EXPLODE, 1.8f, 0.7f);
                    playSound(ModSounds.CYMBAL, 1.2f, 1.3f);
                    burst(ParticleTypes.EXPLOSION, 2, 0.8);
                    burst(ParticleTypes.FLAME, 30, 0.8);
                }
                if (p1Timer == 0) {
                    p1Mode = 0;
                    attackTimer = cd(75);
                }
            }
            case 8 -> { // mares de larmes : télégraphie
                getNavigation().stop();
                for (int k = 0; k < bCount; k++) {
                    for (int j = 0; j < 8; j++) {
                        double a = j * Math.PI / 4 + age * 0.15;
                        w.spawnParticles(dust(EMO_COLORS[2], 1.2f), bx[k] + Math.cos(a) * 3.2, by + 0.1, bz[k] + Math.sin(a) * 3.2, 1, 0, 0, 0, 0);
                    }
                }
                if (p1Timer == 0) {
                    for (int k = 0; k < bCount; k++) puddles.add(new double[] { bx[k], by, bz[k], 140 });
                    while (puddles.size() > 6) puddles.remove(0);
                    playSound(SoundEvents.ENTITY_GENERIC_SPLASH, 2.0f, 0.7f);
                    p1Mode = 0;
                    attackTimer = cd(80);
                }
            }
            case 9 -> { // torrent de larmes
                getNavigation().stop();
                getLookControl().lookAt(target, 60f, 60f);
                w.spawnParticles(ParticleTypes.FALLING_WATER, getX(), headY(), getZ(), 6, 0.8, 0.2, 0.8, 0.0);
                if (p1Timer == 0) {
                    launchTearWaves(target);
                    p1Mode = 0;
                    attackTimer = cd(85);
                }
            }
            case 10 -> { // boîtes à surprise
                getNavigation().stop();
                getLookControl().lookAt(target, 60f, 60f);
                for (int k = 0; k < bCount; k++) {
                    for (int j = 0; j < 6; j++) {
                        double a = j * Math.PI / 3 - age * 0.2;
                        w.spawnParticles(dust(EMO_COLORS[3], 1.2f), bx[k] + Math.cos(a) * 1.8, by + 0.1, bz[k] + Math.sin(a) * 1.8, 1, 0, 0, 0, 0);
                    }
                    w.spawnParticles(ParticleTypes.END_ROD, bx[k], by + 0.6 + (40 - p1Timer) * 0.02, bz[k], 1, 0.2, 0.1, 0.2, 0.01);
                    if (p1Timer < 12) w.spawnParticles(ParticleTypes.CLOUD, bx[k], by + 0.8, bz[k], 2, 0.3, 0.3, 0.3, 0.02);
                }
                if (p1Timer == 0) {
                    for (int k = 0; k < bCount; k++) {
                        final double cx = bx[k], cz = bz[k], cy = by;
                        List<LivingEntity> hit = getWorld().getEntitiesByClass(LivingEntity.class,
                                new Box(cx - 2.6, cy - 1.5, cz - 2.6, cx + 2.6, cy + 3.0, cz + 2.6),
                                ent -> ent != this && ent.isAlive() && !ent.isSpectator() && !(ent instanceof VexEntity)
                                        && !(ent instanceof ClownBossEntity)
                                        && (ent.getX() - cx) * (ent.getX() - cx) + (ent.getZ() - cz) * (ent.getZ() - cz) <= 2.6 * 2.6);
                        for (LivingEntity e : hit) {
                            e.damage(getDamageSources().mobAttack(this), 5.0f);
                            applyChaos(e);
                        }
                        w.spawnParticles(dust(EMO_COLORS[3], 1.6f), cx, cy + 1.0, cz, 25, 1.0, 0.8, 1.0, 0.2);
                        w.spawnParticles(ParticleTypes.PORTAL, cx, cy + 1.0, cz, 25, 0.8, 0.8, 0.8, 0.3);
                        w.spawnParticles(ParticleTypes.FIREWORK, cx, cy + 1.0, cz, 10, 0.6, 0.5, 0.6, 0.1);
                    }
                    playSound(ModSounds.BOING, 2.0f, 1.0f);
                    playSound(ModSounds.BALLOON_POP, 1.8f, 0.8f);
                    if (random.nextInt(3) == 0) spawnVexes(target);
                    p1Mode = 0;
                    attackTimer = cd(85);
                }
            }
            case 11 -> { // triple saut
                getNavigation().stop();
                if (p1Timer == 47 || p1Timer == 31 || p1Timer == 15) {
                    teleportNear(target);
                    setAction(ACT_TELE, 10);
                    p1Aux = 6;
                }
                if (p1Aux > 0 && --p1Aux == 0) {
                    groundShock(getX(), getY(), getZ(), 3.8, 6.0f, 1.3);
                    startRing(3, 5);
                    burst(ParticleTypes.PORTAL, 40, 1.0);
                    playSound(ModSounds.BOING, 1.4f, 1.3f);
                }
                if (p1Timer == 0) {
                    p1Mode = 0;
                    attackTimer = cd(90);
                }
            }
            default -> p1Mode = 0;
        }
    }

    private void applyChaos(LivingEntity e) {
        switch (random.nextInt(5)) {
            case 0 -> e.addStatusEffect(new StatusEffectInstance(StatusEffects.NAUSEA, 120, 0));
            case 1 -> e.addStatusEffect(new StatusEffectInstance(StatusEffects.BLINDNESS, 60, 0));
            case 2 -> e.addStatusEffect(new StatusEffectInstance(StatusEffects.LEVITATION, 30, 0));
            case 3 -> e.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 80, 2));
            default -> {
                e.setVelocity(e.getVelocity().add(0, 1.0, 0));
                e.velocityModified = true;
            }
        }
    }

    private void teleportNear(LivingEntity target) {
        Vec3d from = getPos();
        for (int tries = 0; tries < 4; tries++) {
            double a = random.nextDouble() * Math.PI * 2;
            double nx = target.getX() + Math.cos(a) * 3.8, nz = target.getZ() + Math.sin(a) * 3.8;
            if (getWorld().isSpaceEmpty(this, getBoundingBox().offset(nx - getX(), target.getY() - getY(), nz - getZ()))) {
                sw().spawnParticles(ParticleTypes.PORTAL, from.x, from.y + 1, from.z, 40, 0.5, 1, 0.5, 0.2);
                sw().spawnParticles(ParticleTypes.SQUID_INK, from.x, from.y + 1, from.z, 15, 0.5, 1, 0.5, 0.05);
                requestTeleport(nx, target.getY(), nz);
                playSound(SoundEvents.ENTITY_ENDERMAN_TELEPORT, 1.2f, 0.6f);
                playSound(ModSounds.GIGGLE, 1.6f, 1.0f + random.nextFloat() * 0.3f);
                return;
            }
        }
    }

    private void launchTearWaves(LivingEntity target) {
        Vec3d d = target.getPos().subtract(getPos());
        Vec3d h = new Vec3d(d.x, 0, d.z).normalize();
        for (int k = -1; k <= 1; k++) {
            double ang = k * 0.5;
            double c = Math.cos(ang), s = Math.sin(ang);
            double dx = h.x * c + h.z * s, dz = h.z * c - h.x * s;
            waves.add(new double[] { getX() + dx * 1.5, getY() + 0.2, getZ() + dz * 1.5, dx, dz, 18, 1 });
        }
        playSound(SoundEvents.ENTITY_GENERIC_SPLASH, 2.0f, 0.6f);
        playSound(ModSounds.WHISTLE, 1.4f, 0.7f);
    }

    /** Dégâts dans un disque horizontal (hauteur limitée). */
    private void groundShock(double x, double y, double z, double r, float dmg, double kb) {
        List<LivingEntity> hit = getWorld().getEntitiesByClass(LivingEntity.class,
                new Box(x - r, y - 1.5, z - r, x + r, y + 3.0, z + r),
                ent -> ent != this && ent.isAlive() && !ent.isSpectator() && !(ent instanceof VexEntity)
                        && !(ent instanceof ClownBossEntity)
                        && (ent.getX() - x) * (ent.getX() - x) + (ent.getZ() - z) * (ent.getZ() - z) <= r * r);
        for (LivingEntity e : hit) {
            e.damage(getDamageSources().mobAttack(this), dmg);
            e.takeKnockback(kb, x - e.getX(), z - e.getZ());
        }
    }

    /** Anneaux de feu du coup de pied : ils touchent seulement ceux qui sont au sol (on les saute). */
    private void tickShocks() {
        if (shocks.isEmpty()) return;
        java.util.Iterator<double[]> it = shocks.iterator();
        while (it.hasNext()) {
            double[] s = it.next();
            if (s[4] > 0) {
                s[4]--;
                continue;
            }
            s[3] += 0.95;
            if (s[3] > 15.0) {
                it.remove();
                continue;
            }
            final double r0 = s[3], sx = s[0], sy = s[1], sz = s[2];
            int pts = Math.max(10, (int) (r0 * 2.2));
            for (int k = 0; k < pts; k++) {
                double a = 2 * Math.PI * k / pts;
                sw().spawnParticles(k % 2 == 0 ? ParticleTypes.FLAME : ParticleTypes.LARGE_SMOKE,
                        sx + Math.cos(a) * r0, sy + 0.2, sz + Math.sin(a) * r0, 1, 0.05, 0.1, 0.05, 0.0);
            }
            List<LivingEntity> hit = getWorld().getEntitiesByClass(LivingEntity.class,
                    new Box(sx - r0 - 1.2, sy - 0.5, sz - r0 - 1.2, sx + r0 + 1.2, sy + 1.4, sz + r0 + 1.2),
                    ent -> ent != this && ent.isAlive() && !ent.isSpectator() && !(ent instanceof VexEntity)
                            && !(ent instanceof ClownBossEntity)
                            && Math.abs(Math.sqrt((ent.getX() - sx) * (ent.getX() - sx) + (ent.getZ() - sz) * (ent.getZ() - sz)) - r0) <= 1.1);
            for (LivingEntity e : hit) {
                e.damage(getDamageSources().mobAttack(this), 9.0f);
                e.takeKnockback(1.4, sx - e.getX(), sz - e.getZ());
            }
        }
    }

    /** Mares de larmes : ralentissent et blessent ceux qui restent dedans. */
    private void tickPuddles() {
        if (puddles.isEmpty()) return;
        java.util.Iterator<double[]> it = puddles.iterator();
        while (it.hasNext()) {
            double[] pd = it.next();
            pd[3]--;
            if (pd[3] <= 0) {
                it.remove();
                continue;
            }
            final double px = pd[0], py = pd[1], pz = pd[2];
            if (age % 3 == 0) {
                for (int j = 0; j < 6; j++) {
                    double a = random.nextDouble() * Math.PI * 2;
                    double rr = Math.sqrt(random.nextDouble()) * 3.2;
                    sw().spawnParticles(ParticleTypes.SPLASH, px + Math.cos(a) * rr, py + 0.15, pz + Math.sin(a) * rr, 1, 0.05, 0.02, 0.05, 0.0);
                }
                sw().spawnParticles(dust(EMO_COLORS[2], 1.3f), px, py + 0.1, pz, 4, 1.6, 0.02, 1.6, 0.0);
            }
            if (age % 10 == 0) {
                List<LivingEntity> in = getWorld().getEntitiesByClass(LivingEntity.class,
                        new Box(px - 3.2, py - 1, pz - 3.2, px + 3.2, py + 2, pz + 3.2),
                        ent -> ent != this && ent.isAlive() && !ent.isSpectator() && !(ent instanceof VexEntity)
                                && !(ent instanceof ClownBossEntity)
                                && (ent.getX() - px) * (ent.getX() - px) + (ent.getZ() - pz) * (ent.getZ() - pz) <= 3.2 * 3.2);
                for (LivingEntity e : in) {
                    e.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 50, 2));
                    e.damage(getDamageSources().mobAttack(this), 2.0f);
                }
            }
        }
    }

    // ================================================================== PHASES 1-2 : ÉMOTIONS

    private void spinVfx() {
        float[] c = EMO_COLORS[getEmotion()];
        double a = age * 0.9;
        for (int j = 0; j < 3; j++) {
            double aa = a + j * 2.094;
            sw().spawnParticles(dust(c, 1.4f), getX() + Math.cos(aa) * 1.3, headY(), getZ() + Math.sin(aa) * 1.3,
                    2, 0.05, 0.05, 0.05, 0.0);
        }
        sw().spawnParticles(ParticleTypes.END_ROD, getX(), headY(), getZ(), 1, 0.4, 0.3, 0.4, 0.02);
        sw().spawnParticles(ParticleTypes.POOF, getX(), getY() + 1.2, getZ(), 2, 0.6, 0.3, 0.6, 0.02);
    }

    private void startSpin() {
        int k = 1 + this.random.nextInt(3);
        this.dataTracker.set(HEAD_STEP, this.dataTracker.get(HEAD_STEP) + 4 + k);
        this.spinTicks = SPIN_TIME;
        this.slamming = false;
        this.switchTimer = getHealth() < getMaxHealth() / 2f ? 220 : 320;
        this.playSound(ModSounds.HEAD_SPIN, 2.2f, 1.0f);
        this.playSound(SoundEvents.ENTITY_ILLUSIONER_MIRROR_MOVE, 1.5f, 0.8f);
    }

    private void onSpinEnd() {
        this.activeEmotion = getEmotion();
        this.attackTimer = 25;
        this.bossBar.setColor(BAR_COLORS[activeEmotion]);
        boolean spoke = false;
        if (sayCooldown <= 0 && random.nextInt(100) < 80) {          // il commente son nouveau visage
            int v = random.nextInt(2);
            say("dialogue.clownmod.emo." + activeEmotion + (v == 0 ? "a" : "b"), ModSounds.EMO_VOICE[activeEmotion][v]);
            sayCooldown = 360;
            spoke = true;
        }
        if (!spoke) {
            switch (activeEmotion) {
                case 0 -> playSound(ModSounds.LAUGH, 2.8f, 1.0f);
                case 1 -> playSound(ModSounds.GROWL, 2.8f, 0.9f);
                case 2 -> playSound(ModSounds.SOB, 2.8f, 1.0f);
                default -> playSound(ModSounds.GIGGLE, 2.8f, 0.9f);
            }
        }
        startRing(activeEmotion, 8);
        ParticleEffect p = switch (activeEmotion) {
            case 0 -> ParticleTypes.FIREWORK;
            case 1 -> ParticleTypes.ANGRY_VILLAGER;
            case 2 -> ParticleTypes.FALLING_WATER;
            default -> ParticleTypes.WITCH;
        };
        sw().spawnParticles(p, getX(), headY(), getZ(), 40, 1.0, 0.6, 1.0, 0.05);
    }

    // ---- JOIE
    private void joy(LivingEntity target) {
        float[] c = CONFETTI[random.nextInt(CONFETTI.length)];
        if (age % 2 == 0) sw().spawnParticles(dust(c, 1.1f), getX(), getY() + 3.0, getZ(), 4, 0.8, 0.4, 0.8, 0.0);
        if (age % 12 == 0) burst(ParticleTypes.NOTE, 1, 0.8);
        if (age % 280 == 0) playSound(ModSounds.GIGGLE, 1.4f, 1.1f);

        if (windup > 0) {
            windup--;
            getNavigation().stop();
            getLookControl().lookAt(target, 40f, 40f);
            sw().spawnParticles(ParticleTypes.CLOUD, getX(), getY() + 0.1, getZ(), 3, 0.7, 0.05, 0.7, 0.02);
            if (windup == 0) leap(target);
            return;
        }

        if (slamming) {
            if (isOnGround() && age - slamStart > 6) {
                slamming = false;
                attackTimer = cd(70);
                setAction(ACT_SLAM, 10);
                for (LivingEntity e : around(5.5)) {
                    e.damage(getDamageSources().mobAttack(this), 9.0f);
                    e.takeKnockback(1.3, getX() - e.getX(), getZ() - e.getZ());
                }
                playSound(SoundEvents.ENTITY_IRON_GOLEM_ATTACK, 2.5f, 0.6f);
                playSound(ModSounds.HONK, 2.5f, 0.65f);
                startRing(0, 8);
                burst(ParticleTypes.FIREWORK, 70, 2.0);
                burst(ParticleTypes.EXPLOSION, 2, 1.2);
            } else if (age - slamStart > 60) {
                slamming = false;
            }
        } else if (attackTimer <= 0 && isOnGround() && squaredDistanceTo(target) < 20 * 20) {
            windup = 12;
            setAction(ACT_WINDUP, 12);
            playSound(ModSounds.LAUGH, 2.2f, 1.25f);
        }
    }

    private void leap(LivingEntity target) {
        Vec3d d = target.getPos().subtract(getPos());
        double dist = Math.sqrt(d.x * d.x + d.z * d.z);
        Vec3d h = new Vec3d(d.x, 0, d.z).normalize().multiply(MathHelper.clamp(dist * 0.09, 0.3, 1.3));
        setVelocity(h.x, 0.9, h.z);
        velocityModified = true;
        slamming = true;
        slamStart = age;
    }

    // ---- COLÈRE
    private void anger(LivingEntity target) {
        if (age % 2 == 0) {
            sw().spawnParticles(ParticleTypes.FLAME, getX(), headY(), getZ(), 2, 0.5, 0.3, 0.5, 0.02);
        }
        if (age % 4 == 0) {
            sw().spawnParticles(ParticleTypes.LARGE_SMOKE, getX(), headY() + 0.5, getZ(), 1, 0.4, 0.2, 0.4, 0.01);
            sw().spawnParticles(dust(EMO_COLORS[1], 1.0f), getX(), getY() + 2.0, getZ(), 3, 0.6, 0.6, 0.6, 0.0);
        }
        if (age % 300 == 0) playSound(ModSounds.GROWL, 1.5f, 0.8f);

        if (castDelay > 0) {
            castDelay--;
            getNavigation().stop();
            getLookControl().lookAt(target, 40f, 40f);
            burst(ParticleTypes.SMALL_FLAME, 4, 0.5);
            if (castDelay == 0) fireFan(target);
            return;
        }
        if (attackTimer <= 0) {
            attackTimer = cd(45);
            castDelay = 8;
            setAction(ACT_CAST, 12);
            playSound(GHAST_WARN, 2.0f, 0.8f);
            playSound(ModSounds.GROWL, 2.2f, 1.3f);
        }
    }

    private void fireFan(LivingEntity target) {
        Vec3d base = target.getEyePos().subtract(getEyePos()).normalize();
        for (float a : new float[] { -0.3f, 0f, 0.3f }) {
            Vec3d dir = base.rotateY(a);
            SmallFireballEntity f = new SmallFireballEntity(getWorld(), this, dir);
            f.setPosition(getX() + dir.x * 1.6, getBodyY(0.75), getZ() + dir.z * 1.6);
            getWorld().spawnEntity(f);
        }
        playSound(SoundEvents.ENTITY_BLAZE_SHOOT, 2.0f, 0.7f);
        burst(ParticleTypes.FLAME, 25, 0.5);
        if (random.nextInt(3) == 0) {
            addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, 50, 2));
        }
    }

    // ---- TRISTESSE
    private void sadness(LivingEntity target) {
        sw().spawnParticles(ParticleTypes.FALLING_WATER, getX(), headY() - 0.2, getZ(), 3, 0.7, 0.1, 0.7, 0.0);
        if (age % 3 == 0) {
            sw().spawnParticles(dust(EMO_COLORS[2], 0.9f), getX(), getY() + 3.0, getZ(), 3, 0.6, 0.3, 0.6, 0.0);
        }
        if (age % 8 == 0) {
            sw().spawnParticles(ParticleTypes.SCULK_SOUL, getX(), getY() + 0.3, getZ(), 1, 0.8, 0.1, 0.8, 0.01);
        }
        if (age % 320 == 0) playSound(ModSounds.SOB, 1.5f, 0.9f);

        if (age % 20 == 0) {
            for (LivingEntity e : around(12)) {
                if (e instanceof PlayerEntity) {
                    e.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 60, 1));
                    e.addStatusEffect(new StatusEffectInstance(StatusEffects.MINING_FATIGUE, 60, 0));
                }
            }
        }
        if (attackTimer == 20) {
            setAction(ACT_CRY, 20);
            playSound(ModSounds.SOB, 2.6f, 0.75f);
        }
        if (attackTimer > 0 && attackTimer <= 20) {
            drawRing(attackTimer * 0.35, ParticleTypes.SPLASH, dust(EMO_COLORS[2], 1.2f));
        }
        if (attackTimer <= 0) {
            attackTimer = cd(80);
            for (LivingEntity e : around(7)) {
                e.damage(getDamageSources().mobAttack(this), 7.0f);
                e.addStatusEffect(new StatusEffectInstance(StatusEffects.WEAKNESS, 100, 0));
                e.takeKnockback(0.8, getX() - e.getX(), getZ() - e.getZ());
            }
            startRing(2, 8);
            burst(ParticleTypes.SPLASH, 120, 3.0);
            playSound(SoundEvents.ENTITY_GENERIC_SPLASH, 3.0f, 0.5f);
        }
    }

    // ---- FOLIE
    private void madness(LivingEntity target) {
        if (age % 2 == 0) {
            sw().spawnParticles(ParticleTypes.PORTAL, getX(), getY() + 1.8, getZ(), 6, 0.6, 1.2, 0.6, 0.3);
        }
        if (age % 3 == 0) {
            sw().spawnParticles(dust(EMO_COLORS[3], 1.0f), getX(), getY() + 2.0, getZ(), 3, 0.7, 1.0, 0.7, 0.0);
        }
        if (age % 7 == 0) {
            sw().spawnParticles(ParticleTypes.ELECTRIC_SPARK, getX(), getY() + 2.0, getZ(), 2, 0.8, 1.2, 0.8, 0.2);
        }
        if (age % 280 == 0) playSound(ModSounds.GIGGLE, 1.5f, 0.7f);

        if (teleDelay > 0) {
            teleDelay--;
            getNavigation().stop();
            burst(ParticleTypes.SQUID_INK, 6, 0.6);
            if (teleDelay == 0) doTeleport(target);
            return;
        }
        if (attackTimer <= 0) {
            attackTimer = cd(90);
            teleDelay = 8;
            setAction(ACT_TELE, 10);
            playSound(ModSounds.GLITCH, 2.2f, 1.0f);
        }
    }

    private void doTeleport(LivingEntity target) {
        Vec3d look = target.getRotationVec(1.0f);
        double nx = target.getX() - look.x * 3.0;
        double nz = target.getZ() - look.z * 3.0;
        Vec3d from = getPos();
        burst(ParticleTypes.PORTAL, 60, 1.0);
        if (getWorld().isSpaceEmpty(this, getBoundingBox().offset(nx - getX(), target.getY() - getY(), nz - getZ()))) {
            requestTeleport(nx, target.getY(), nz);
            sw().spawnParticles(ParticleTypes.PORTAL, from.x, from.y + 1, from.z, 60, 0.5, 1, 0.5, 0.2);
            sw().spawnParticles(ParticleTypes.SQUID_INK, from.x, from.y + 1, from.z, 25, 0.5, 1, 0.5, 0.05);
            startRing(3, 5);
            playSound(SoundEvents.ENTITY_ENDERMAN_TELEPORT, 2.0f, 0.5f);
            playSound(ModSounds.LAUGH_LOW, 2.4f, 1.0f);
        }
        target.addStatusEffect(new StatusEffectInstance(StatusEffects.DARKNESS, 60, 0));
        spawnVexes(target);
    }

    // ------------------------------------------------------------------ divers

    @Override
    public boolean damage(DamageSource source, float amount) {
        if (getRageState() == 1 || spawnTicks > 0) return false;   // invulnérable pendant l'apparition et la transformation
        if (spinTicks > 0) amount *= 0.3f;
        if (p1Mode == 6) amount *= 1.5f;                    // étourdi après avoir raté sa charge : il prend plus cher
        boolean hit = super.damage(source, amount);
        if (hit && getWorld() instanceof ServerWorld w) {
            float[] c = getRageState() == 2 ? RAGE_RED : EMO_COLORS[activeEmotion];
            w.spawnParticles(dust(c, 1.2f), getX(), getBodyY(0.7), getZ(), 10, 0.5, 0.8, 0.5, 0.05);
        }
        return hit;
    }

    @Override
    public void onDeath(DamageSource source) {
        super.onDeath(source);
        if (getWorld() instanceof ServerWorld w) {
            playSound(ModSounds.DEATH, 4.0f, 1.0f);
            w.spawnParticles(ParticleTypes.EXPLOSION_EMITTER, getX(), getBodyY(0.5), getZ(), 1, 0, 0, 0, 0);
            for (float[] c : CONFETTI) {
                w.spawnParticles(dust(c, 1.5f), getX(), getBodyY(0.6), getZ(), 40, 1.5, 1.5, 1.5, 0.15);
            }
            w.spawnParticles(ParticleTypes.FIREWORK, getX(), getBodyY(0.6), getZ(), 80, 1.5, 1.5, 1.5, 0.2);
            stopMusic();
            if (getRageState() == 2) say("dialogue.clownmod.death", ModSounds.VOICE_DEATH);
        }
    }

    @Override
    public boolean tryAttack(Entity target) {
        if (spawnTicks > 0 || spinTicks > 0 || windup > 0 || castDelay > 0 || teleDelay > 0 || getRageState() == 1 || rageMode != 0) return false;
        return super.tryAttack(target);
    }

    @Override
    public boolean canImmediatelyDespawn(double distanceSquared) {
        return false;
    }

    @Override
    public void onStartedTrackingBy(ServerPlayerEntity player) {
        super.onStartedTrackingBy(player);
        bossBar.addPlayer(player);
    }

    @Override
    public void onStoppedTrackingBy(ServerPlayerEntity player) {
        super.onStoppedTrackingBy(player);
        bossBar.removePlayer(player);
    }

    @Override
    public void setCustomName(Text name) {
        super.setCustomName(name);
        bossBar.setName(getDisplayName());
    }

    @Override
    public void writeCustomDataToNbt(NbtCompound nbt) {
        super.writeCustomDataToNbt(nbt);
        nbt.putInt("HeadStep", this.dataTracker.get(HEAD_STEP));
        nbt.putInt("RageState", getRageState());
        nbt.putBoolean("Spawned", spawned);
    }

    @Override
    public void readCustomDataFromNbt(NbtCompound nbt) {
        super.readCustomDataFromNbt(nbt);
        if (nbt.contains("HeadStep")) {
            this.dataTracker.set(HEAD_STEP, nbt.getInt("HeadStep"));
        }
        this.spawned = nbt.getBoolean("Spawned") || nbt.contains("HeadStep");
        if (nbt.contains("RageState")) {
            int s = nbt.getInt("RageState");
            this.dataTracker.set(RAGE_STATE, s == 1 ? 2 : s);
        }
        this.phase2 = getHealth() < getMaxHealth() * 0.5f;
        if (getRageState() == 2) {
            this.activeEmotion = 1;
            this.bossBar.setColor(BossBar.Color.RED);
            this.bossBar.setStyle(BossBar.Style.NOTCHED_20);
            this.bossBar.setName(Text.translatable("entity.clownmod.clown_boss_rage"));
        } else {
            this.activeEmotion = getEmotion();
            this.bossBar.setColor(BAR_COLORS[activeEmotion]);
            if (hasCustomName()) bossBar.setName(getDisplayName());
        }
    }

    // ---- sons
    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        playSound(ModSounds.SQUEAK, 0.3f, 0.9f + random.nextFloat() * 0.5f);
        playSound(GOLEM_STEP, 0.4f, getRageState() == 2 ? 0.45f : 0.6f);
    }

    @Override
    protected SoundEvent getAmbientSound() {
        if (random.nextInt(4) != 0) return null;           // 3 fois sur 4 : silence (il parlait beaucoup trop)
        if (getRageState() == 2) return ModSounds.GROWL;
        return switch (getEmotion()) {
            case 0 -> ModSounds.GIGGLE;
            case 1 -> ModSounds.GROWL;
            case 2 -> ModSounds.SOB;
            default -> ModSounds.WHISPER;
        };
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return (getRageState() == 2 || getEmotion() == 1) ? ModSounds.GROWL : ModSounds.HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ModSounds.DEATH;
    }
}
