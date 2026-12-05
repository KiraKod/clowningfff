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
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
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
            ACT_TRANSFORM = 6, ACT_SWING = 7, ACT_WAVE = 8, ACT_DASH = 9, ACT_SCREAM = 10;
    public static final int SPIN_TIME = 36;
    private static final int TRANSFORM_TIME = 120;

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
    private static final int[] JOY_TUNE = {0, 4, 7, 12, 7, 4, 9, 5, 0, 4, 7, 11};
    private static final int[] SAD_TUNE = {0, 3, 7, 3, 10, 7, 8, 3};
    private static final int[] ANGER_TUNE = {-12, -12, -9, -12, -7, -12, -9, -5};
    private static final int[] RAGE_TUNE = {-12, -6, -12, -5, -12, -6, -1, -12};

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
    private double waveX, waveY, waveZ, waveDx, waveDz;
    private int waveTicks = 0;

    // --- état client (animation) ---
    public float headAngle;
    public float prevHeadAngle;
    public int settleAge = 100;
    public int actionAge = 100;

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
        return windup == 0 && castDelay == 0 && teleDelay == 0 && !slamming;
    }

    private List<LivingEntity> around(double r) {
        return getWorld().getEntitiesByClass(LivingEntity.class, getBoundingBox().expand(r),
                e -> e != this && e.isAlive() && !e.isSpectator()
                        && !(e instanceof VexEntity) && !(e instanceof ClownBossEntity)
                        && e.squaredDistanceTo(this) <= r * r);
    }

    private void say(String key, boolean withName) {
        MutableText line = Text.translatable(key).formatted(Formatting.DARK_RED, Formatting.ITALIC);
        MutableText full = Text.translatable("entity.clownmod.clown_boss").formatted(Formatting.RED)
                .append(Text.literal(": ").formatted(Formatting.GRAY)).append(line);
        for (ServerPlayerEntity p : sw().getPlayers()) {
            if (p.squaredDistanceTo(this) < 64.0 * 64.0) {
                p.sendMessage(withName ? full : line, false);
                p.sendMessage(line, true);
            }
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

    // ------------------------------------------------------------------ musique (phases 1-2)

    private void musicTick() {
        switch (activeEmotion) {
            case 0 -> {
                if (age % 5 == 0) playSound(ModSounds.MUSIC_BOX, 1.2f, pitchOf(JOY_TUNE[(age / 5) % JOY_TUNE.length]));
            }
            case 1 -> {
                if (age % 10 == 0) {
                    playSound(NOTE_BASEDRUM, 1.6f, pitchOf(-6));
                    playSound(NOTE_BASS, 1.3f, pitchOf(ANGER_TUNE[(age / 10) % ANGER_TUNE.length]));
                }
                if (age % 20 == 5) playSound(ModSounds.MUSIC_BOX, 0.8f, 0.5f);
            }
            case 2 -> {
                if (age % 14 == 0) playSound(ModSounds.MUSIC_BOX, 1.1f, pitchOf(SAD_TUNE[(age / 14) % SAD_TUNE.length] - 5));
            }
            default -> {
                if (age % 3 == 0) {
                    float semi = random.nextInt(25) - 12 + (random.nextFloat() - 0.5f) * 0.8f;
                    playSound(ModSounds.MUSIC_BOX, 0.9f, pitchOf(semi));
                }
                if (age % 90 == 0) playSound(ModSounds.WHISPER, 0.9f, 1.0f);
            }
        }
        if (phase2 && age % 20 == 0) playSound(HEARTBEAT, 1.4f, 0.9f);
    }

    // ------------------------------------------------------------------ boucle principale

    @Override
    protected void mobTick() {
        super.mobTick();
        bossBar.setPercent(getHealth() / getMaxHealth());
        tickAction();
        tickRing();
        tickWave();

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
            if (spinTicks % 2 == 0) {
                playSound(ModSounds.MUSIC_BOX, 1.0f, pitchOf(-12 + (SPIN_TIME - spinTicks) * 0.6f));
            }
            if (spinTicks == 0) onSpinEnd();
            return;
        }

        LivingEntity target = getTarget();
        if (target == null || !target.isAlive()) {
            slamming = false;
            windup = castDelay = teleDelay = 0;
            return;
        }

        musicTick();

        switchTimer--;
        if (switchTimer <= 0 && idle()) {
            startSpin();
            return;
        }
        if (attackTimer > 0) attackTimer--;

        switch (activeEmotion) {
            case 0 -> joy(target);
            case 1 -> anger(target);
            case 2 -> sadness(target);
            default -> madness(target);
        }
    }

    private void enterPhase2() {
        phase2 = true;
        startRing(4, 14);
        playSound(SoundEvents.ENTITY_RAVAGER_ROAR, 3.0f, 0.5f);
        playSound(ModSounds.GROWL, 3.0f, 0.55f);
        burst(ParticleTypes.LARGE_SMOKE, 60, 1.5);
        addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, 1000000, 0, false, false));
    }

    // ================================================================== PHASE 3 : TRANSFORMATION

    private void startTransform() {
        this.rageTicks = 0;
        this.spinTicks = 0;
        this.slamming = false;
        this.windup = this.castDelay = this.teleDelay = 0;
        this.ringT = 0;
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

        // il parle
        switch (rageTicks) {
            case 10 -> { say("dialogue.clownmod.rage.1", true); playSound(ModSounds.LAUGH_LOW, 3.0f, 0.7f); }
            case 38 -> { say("dialogue.clownmod.rage.2", false); playSound(ModSounds.SOB, 3.0f, 0.6f); }
            case 66 -> { say("dialogue.clownmod.rage.3", false); playSound(ModSounds.WHISPER, 3.0f, 0.7f); playSound(ModSounds.GLITCH, 2.0f, 0.6f); startRing(3, 8); }
            case 94 -> { say("dialogue.clownmod.rage.4", false); playSound(ModSounds.ROAR, 3.5f, 0.7f); startRing(4, 10); }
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

    private void rageTick(LivingEntity target) {
        // couronne de flammes, fumée, braises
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
        if (age % 14 == 0) playSound(HEARTBEAT, 1.8f, 0.7f);
        if (age % 6 == 0) playSound(ModSounds.MUSIC_BOX, 0.9f, pitchOf(RAGE_TUNE[(age / 6) % RAGE_TUNE.length]));
        if (age % 110 == 0) playSound(ModSounds.ROAR, 2.2f, 0.9f);

        if (target == null || !target.isAlive()) {
            rageMode = 0;
            return;
        }
        if (rageTimer > 0) rageTimer--;

        switch (rageMode) {
            case 0 -> {
                if (attackTimer > 0) attackTimer--;
                else chooseRageAttack(target);
            }
            case 1 -> { // balayage de faux
                getNavigation().stop();
                getLookControl().lookAt(target, 60f, 60f);
                sw().spawnParticles(ParticleTypes.SOUL_FIRE_FLAME, getX(), getY() + 1.5, getZ(), 2, 0.8, 0.5, 0.8, 0.02);
                if (rageTimer == 0) {
                    doSweep();
                    rageMode = 0;
                    attackTimer = cd(35);
                }
            }
            case 2 -> { // onde de faux
                getNavigation().stop();
                getLookControl().lookAt(target, 60f, 60f);
                sw().spawnParticles(ParticleTypes.SOUL_FIRE_FLAME, getX(), getY() + 3.0, getZ(), 3, 0.5, 0.5, 0.5, 0.05);
                if (rageTimer == 0) {
                    launchWave(target);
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
                    playSound(ModSounds.ROAR, 2.5f, 1.3f);
                }
            }
            case 4 -> { // charge
                Vec3d d = target.getPos().subtract(getPos());
                Vec3d h = new Vec3d(d.x, 0, d.z).normalize().multiply(1.15);
                setVelocity(h.x, getVelocity().y, h.z);
                velocityModified = true;
                getLookControl().lookAt(target, 60f, 60f);
                sw().spawnParticles(ParticleTypes.SOUL_FIRE_FLAME, getX(), getY() + 0.3, getZ(), 4, 0.4, 0.2, 0.4, 0.02);
                sw().spawnParticles(ParticleTypes.SWEEP_ATTACK, getX(), getY() + 1.2, getZ(), 1, 0, 0, 0, 0);
                if (squaredDistanceTo(target) < 9 || rageTimer == 0) {
                    rageMode = 1;
                    rageTimer = 14;
                    setAction(ACT_SWING, 18);
                    getNavigation().stop();
                }
            }
            default -> { // hurlement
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
        }
    }

    private void chooseRageAttack(LivingEntity target) {
        double dist = Math.sqrt(squaredDistanceTo(target));
        rageCount++;
        getLookControl().lookAt(target, 60f, 60f);
        if (rageCount % 5 == 0) {
            rageMode = 5;
            rageTimer = 30;
            setAction(ACT_SCREAM, 30);
            playSound(ModSounds.ROAR, 3.5f, 0.8f);
        } else if (dist < 6.5) {
            rageMode = 1;
            rageTimer = 14;
            setAction(ACT_SWING, 18);
            playSound(ModSounds.GROWL, 2.0f, 0.7f);
        } else if (random.nextBoolean() || dist > 18) {
            rageMode = 2;
            rageTimer = 12;
            setAction(ACT_WAVE, 16);
            playSound(ModSounds.GROWL, 2.0f, 0.8f);
        } else {
            rageMode = 3;
            rageTimer = 10;
            setAction(ACT_DASH, 10);
            playSound(GHAST_WARN, 2.0f, 0.6f);
        }
    }

    /** Balayage horizontal : large cône devant lui. */
    private void doSweep() {
        Vec3d f = getRotationVec(1.0f);
        Vec3d fwd = new Vec3d(f.x, 0, f.z).normalize();
        for (LivingEntity e : around(6.8)) {
            Vec3d to = new Vec3d(e.getX() - getX(), 0, e.getZ() - getZ());
            if (to.length() < 0.001 || to.normalize().dotProduct(fwd) > -0.35) {
                e.damage(getDamageSources().mobAttack(this), 14.0f);
                e.takeKnockback(1.8, getX() - e.getX(), getZ() - e.getZ());
            }
        }
        for (int deg = -110; deg <= 110; deg += 14) {
            Vec3d d = fwd.rotateY((float) Math.toRadians(deg));
            for (double r : new double[] { 2.5, 4.0, 5.5 }) {
                sw().spawnParticles(ParticleTypes.SWEEP_ATTACK, getX() + d.x * r, getY() + 1.3, getZ() + d.z * r, 1, 0, 0, 0, 0);
            }
            sw().spawnParticles(ParticleTypes.SOUL_FIRE_FLAME, getX() + d.x * 5.5, getY() + 1.3, getZ() + d.z * 5.5, 2, 0.1, 0.2, 0.1, 0.02);
        }
        playSound(ModSounds.SCYTHE_SWING, 2.8f, 0.9f);
        playSound(ModSounds.GROWL, 2.0f, 0.6f);
    }

    /** Onde de faux : croissant qui avance en ligne droite. */
    private void launchWave(LivingEntity target) {
        Vec3d d = target.getPos().subtract(getPos());
        Vec3d h = new Vec3d(d.x, 0, d.z).normalize();
        waveX = getX() + h.x * 1.5;
        waveY = getY() + 0.2;
        waveZ = getZ() + h.z * 1.5;
        waveDx = h.x;
        waveDz = h.z;
        waveTicks = 16;
        playSound(ModSounds.SCYTHE_SWING, 3.0f, 0.7f);
        playSound(ModSounds.ROAR, 2.0f, 1.2f);
    }

    private void tickWave() {
        if (waveTicks <= 0) return;
        waveTicks--;
        waveX += waveDx * 1.3;
        waveZ += waveDz * 1.3;
        double px = -waveDz, pz = waveDx;
        for (int k = -3; k <= 3; k++) {
            double off = k * 0.8;
            double cx = waveX + px * off - waveDx * Math.abs(k) * 0.15;
            double cz = waveZ + pz * off - waveDz * Math.abs(k) * 0.15;
            sw().spawnParticles(ParticleTypes.SOUL_FIRE_FLAME, cx, waveY + 0.4, cz, 1, 0.05, 0.1, 0.05, 0.0);
            if (k % 2 == 0) sw().spawnParticles(ParticleTypes.SWEEP_ATTACK, cx, waveY + 1.0, cz, 1, 0, 0, 0, 0);
        }
        List<LivingEntity> hit = getWorld().getEntitiesByClass(LivingEntity.class,
                new Box(waveX - 2.2, waveY - 1, waveZ - 2.2, waveX + 2.2, waveY + 2.5, waveZ + 2.2),
                e -> e != this && e.isAlive() && !e.isSpectator()
                        && !(e instanceof VexEntity) && !(e instanceof ClownBossEntity));
        for (LivingEntity e : hit) {
            e.damage(getDamageSources().mobAttack(this), 12.0f);
            e.takeKnockback(1.2, -waveDx, -waveDz);
        }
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
        switch (activeEmotion) {
            case 0 -> playSound(ModSounds.LAUGH, 2.8f, 1.0f);
            case 1 -> playSound(ModSounds.GROWL, 2.8f, 0.9f);
            case 2 -> playSound(ModSounds.SOB, 2.8f, 1.0f);
            default -> playSound(ModSounds.GIGGLE, 2.8f, 0.9f);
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
        if (age % 100 == 0) playSound(ModSounds.GIGGLE, 1.6f, 1.1f);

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
        if (age % 110 == 0) playSound(ModSounds.GROWL, 1.8f, 0.8f);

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
        if (age % 120 == 0) playSound(ModSounds.SOB, 1.8f, 0.9f);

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
        if (age % 100 == 0) playSound(ModSounds.GIGGLE, 1.8f, 0.7f);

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
        if (getRageState() == 1) return false;              // invulnérable pendant sa transformation
        if (spinTicks > 0) amount *= 0.3f;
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
            if (getRageState() == 2) say("dialogue.clownmod.death", true);
        }
    }

    @Override
    public boolean tryAttack(Entity target) {
        if (spinTicks > 0 || windup > 0 || castDelay > 0 || teleDelay > 0 || getRageState() == 1 || rageMode != 0) return false;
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
    }

    @Override
    public void readCustomDataFromNbt(NbtCompound nbt) {
        super.readCustomDataFromNbt(nbt);
        if (nbt.contains("HeadStep")) {
            this.dataTracker.set(HEAD_STEP, nbt.getInt("HeadStep"));
        }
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
        playSound(ModSounds.SQUEAK, 0.7f, 0.9f + random.nextFloat() * 0.5f);
        playSound(GOLEM_STEP, 0.8f, getRageState() == 2 ? 0.45f : 0.6f);
    }

    @Override
    protected SoundEvent getAmbientSound() {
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
