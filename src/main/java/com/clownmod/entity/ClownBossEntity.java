package com.clownmod.entity;

import java.util.List;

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
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/**
 * Le Clown aux Quatre Visages.
 *
 * 0 = JOIE     : bonds + onde de choc de confettis
 * 1 = COLÈRE   : éventail de boules de feu + accès de vitesse
 * 2 = TRISTESSE: aura de larmes (lenteur) + vague de pleurs
 * 3 = FOLIE    : téléportation dans le dos + obscurité + invocation de vex
 */
public class ClownBossEntity extends HostileEntity {

    /** Nombre de quarts de tour effectués. Émotion = step % 4. Synchronisé avec le client. */
    private static final TrackedData<Integer> HEAD_STEP =
            DataTracker.registerData(ClownBossEntity.class, TrackedDataHandlerRegistry.INTEGER);

    public static final int SPIN_TIME = 36;

    private static final BossBar.Color[] BAR_COLORS = {
            BossBar.Color.YELLOW, BossBar.Color.RED, BossBar.Color.BLUE, BossBar.Color.PURPLE
    };

    private final ServerBossBar bossBar =
            new ServerBossBar(getDisplayName(), BossBar.Color.YELLOW, BossBar.Style.NOTCHED_10);

    // --- état serveur ---
    private int activeEmotion = 0;
    private int spinTicks = 0;
    private int switchTimer = 240;
    private int attackTimer = 60;
    private int slamStart = 0;
    private boolean slamming = false;

    // --- état client (animation) ---
    public float headAngle;
    public float prevHeadAngle;

    public ClownBossEntity(EntityType<? extends ClownBossEntity> type, World world) {
        super(type, world);
        this.experiencePoints = 100;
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

    /** Vrai tant que la tête est en train de tourner (côté client). */
    public boolean isHeadTurning() {
        return Math.abs(this.dataTracker.get(HEAD_STEP) * 90f - this.headAngle) > 2f;
    }

    @Override
    public void tick() {
        super.tick();
        if (this.getWorld().isClient) {
            updateHeadAngle();
        }
    }

    private void updateHeadAngle() {
        float target = this.dataTracker.get(HEAD_STEP) * 90f;
        this.prevHeadAngle = this.headAngle;
        if (this.age < 3) {
            this.headAngle = this.prevHeadAngle = target;
            return;
        }
        float delta = target - this.headAngle;
        float move = Math.max(delta * 0.12f, Math.min(delta, 3.0f));
        this.headAngle += move;
        if (Math.abs(target - this.headAngle) < 0.1f) this.headAngle = target;
    }

    // ------------------------------------------------------------------ IA / attaques

    private ServerWorld sw() {
        return (ServerWorld) this.getWorld();
    }

    private int cd(int base) {
        return this.getHealth() < this.getMaxHealth() / 2f ? (int) (base * 0.65f) : base;
    }

    private void burst(ParticleEffect p, int n, double spread) {
        sw().spawnParticles(p, getX(), getBodyY(0.6), getZ(), n, spread, spread, spread, 0.05);
    }

    private List<LivingEntity> around(double r) {
        return getWorld().getEntitiesByClass(LivingEntity.class, getBoundingBox().expand(r),
                e -> e != this && e.isAlive() && !e.isSpectator()
                        && !(e instanceof VexEntity) && !(e instanceof ClownBossEntity)
                        && e.squaredDistanceTo(this) <= r * r);
    }

    @Override
    protected void mobTick() {
        super.mobTick();
        bossBar.setPercent(getHealth() / getMaxHealth());

        // ---- rotation de la tête : le boss est occupé et à moitié protégé
        if (spinTicks > 0) {
            spinTicks--;
            getNavigation().stop();
            sw().spawnParticles(ParticleTypes.POOF, getX(), getBodyY(1.0), getZ(), 3, 0.6, 0.3, 0.6, 0.02);
            if (spinTicks == 0) onSpinEnd();
            return;
        }

        LivingEntity target = getTarget();
        if (target == null || !target.isAlive()) {
            slamming = false;
            return;
        }

        if (--switchTimer <= 0) {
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

    private void startSpin() {
        int k = 1 + this.random.nextInt(3); // 1..3 quarts => toujours une autre tête, + 1 tour complet
        this.dataTracker.set(HEAD_STEP, this.dataTracker.get(HEAD_STEP) + 4 + k);
        this.spinTicks = SPIN_TIME;
        this.slamming = false;
        this.switchTimer = getHealth() < getMaxHealth() / 2f ? 220 : 320;
        this.playSound(SoundEvents.ENTITY_ILLUSIONER_MIRROR_MOVE, 2.0f, 1.0f);
    }

    private void onSpinEnd() {
        this.activeEmotion = getEmotion();
        this.attackTimer = 25;
        this.bossBar.setColor(BAR_COLORS[activeEmotion]);
        SoundEvent s = switch (activeEmotion) {
            case 0 -> SoundEvents.ENTITY_WITCH_CELEBRATE;
            case 1 -> SoundEvents.ENTITY_RAVAGER_ROAR;
            case 2 -> SoundEvents.ENTITY_GHAST_AMBIENT;
            default -> SoundEvents.ENTITY_VEX_CHARGE;
        };
        this.playSound(s, 2.5f, activeEmotion == 3 ? 0.6f : 1.0f);
        ParticleEffect p = switch (activeEmotion) {
            case 0 -> ParticleTypes.FIREWORK;
            case 1 -> ParticleTypes.ANGRY_VILLAGER;
            case 2 -> ParticleTypes.FALLING_WATER;
            default -> ParticleTypes.WITCH;
        };
        burst(p, 40, 1.0);
    }

    // ---- JOIE : bond + onde de choc
    private void joy(LivingEntity target) {
        if (age % 6 == 0) burst(ParticleTypes.NOTE, 1, 0.8);

        if (slamming) {
            if (isOnGround() && age - slamStart > 6) {
                slamming = false;
                attackTimer = cd(70);
                for (LivingEntity e : around(5.5)) {
                    e.damage(getDamageSources().mobAttack(this), 9.0f);
                    e.takeKnockback(1.3, getX() - e.getX(), getZ() - e.getZ());
                }
                playSound(SoundEvents.ENTITY_IRON_GOLEM_ATTACK, 2.5f, 0.6f);
                burst(ParticleTypes.FIREWORK, 80, 2.0);
                burst(ParticleTypes.EXPLOSION, 3, 1.5);
            } else if (age - slamStart > 60) {
                slamming = false;
            }
        } else if (attackTimer <= 0 && isOnGround() && squaredDistanceTo(target) < 20 * 20) {
            Vec3d d = target.getPos().subtract(getPos());
            double dist = Math.sqrt(d.x * d.x + d.z * d.z);
            Vec3d h = new Vec3d(d.x, 0, d.z).normalize().multiply(MathHelper.clamp(dist * 0.09, 0.3, 1.3));
            setVelocity(h.x, 0.9, h.z);
            velocityModified = true;
            slamming = true;
            slamStart = age;
            playSound(SoundEvents.ENTITY_WITCH_CELEBRATE, 2.0f, 1.3f);
        }
    }

    // ---- COLÈRE : éventail de boules de feu
    private void anger(LivingEntity target) {
        if (age % 4 == 0) burst(ParticleTypes.FLAME, 2, 0.6);
        if (attackTimer <= 0) {
            attackTimer = cd(45);
            Vec3d base = target.getEyePos().subtract(getEyePos()).normalize();
            for (float a : new float[] { -0.3f, 0f, 0.3f }) {
                Vec3d dir = base.rotateY(a);
                SmallFireballEntity f = new SmallFireballEntity(getWorld(), this, dir);
                f.setPosition(getX() + dir.x * 1.6, getBodyY(0.75), getZ() + dir.z * 1.6);
                getWorld().spawnEntity(f);
            }
            playSound(SoundEvents.ENTITY_BLAZE_SHOOT, 2.0f, 0.7f);
            if (random.nextInt(3) == 0) {
                addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, 50, 2));
            }
        }
    }

    // ---- TRISTESSE : aura de larmes + vague de pleurs
    private void sadness(LivingEntity target) {
        sw().spawnParticles(ParticleTypes.FALLING_WATER, getX(), getY() + 3.2, getZ(), 4, 1.0, 0.1, 1.0, 0.0);
        if (age % 20 == 0) {
            for (LivingEntity e : around(12)) {
                if (e instanceof PlayerEntity) {
                    e.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 60, 1));
                    e.addStatusEffect(new StatusEffectInstance(StatusEffects.MINING_FATIGUE, 60, 0));
                }
            }
        }
        if (attackTimer == 20) { // télégraphie : anneau qui se resserre
            for (int deg = 0; deg < 360; deg += 12) {
                double r = Math.toRadians(deg);
                sw().spawnParticles(ParticleTypes.SPLASH, getX() + Math.cos(r) * 7, getY() + 0.2,
                        getZ() + Math.sin(r) * 7, 2, 0.1, 0.1, 0.1, 0.0);
            }
            playSound(SoundEvents.ENTITY_GHAST_SCREAM, 2.0f, 0.8f);
        }
        if (attackTimer <= 0) {
            attackTimer = cd(80);
            for (LivingEntity e : around(7)) {
                e.damage(getDamageSources().mobAttack(this), 7.0f);
                e.addStatusEffect(new StatusEffectInstance(StatusEffects.WEAKNESS, 100, 0));
                e.takeKnockback(0.8, getX() - e.getX(), getZ() - e.getZ());
            }
            burst(ParticleTypes.SPLASH, 120, 3.0);
            playSound(SoundEvents.ENTITY_GENERIC_SPLASH, 3.0f, 0.5f);
        }
    }

    // ---- FOLIE : téléportation + obscurité + vex
    private void madness(LivingEntity target) {
        if (age % 3 == 0) burst(ParticleTypes.WITCH, 2, 0.7);
        if (attackTimer <= 0) {
            attackTimer = cd(90);

            Vec3d look = target.getRotationVec(1.0f);
            double nx = target.getX() - look.x * 3.0;
            double nz = target.getZ() - look.z * 3.0;
            Vec3d from = getPos();
            burst(ParticleTypes.PORTAL, 60, 1.0);
            if (getWorld().isSpaceEmpty(this, getBoundingBox().offset(nx - getX(), target.getY() - getY(), nz - getZ()))) {
                requestTeleport(nx, target.getY(), nz);
                sw().spawnParticles(ParticleTypes.PORTAL, from.x, from.y + 1, from.z, 60, 0.5, 1, 0.5, 0.2);
                playSound(SoundEvents.ENTITY_ENDERMAN_TELEPORT, 2.0f, 0.5f);
            }
            target.addStatusEffect(new StatusEffectInstance(StatusEffects.DARKNESS, 60, 0));

            int vexes = getWorld().getEntitiesByClass(VexEntity.class, getBoundingBox().expand(30), v -> true).size();
            if (vexes < 4) {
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
        }
    }

    // ------------------------------------------------------------------ divers

    @Override
    public boolean damage(DamageSource source, float amount) {
        if (spinTicks > 0) amount *= 0.3f; // pendant la rotation, il est protégé
        return super.damage(source, amount);
    }

    @Override
    public boolean tryAttack(net.minecraft.entity.Entity target) {
        if (spinTicks > 0) return false;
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
    }

    @Override
    public void readCustomDataFromNbt(NbtCompound nbt) {
        super.readCustomDataFromNbt(nbt);
        if (nbt.contains("HeadStep")) {
            this.dataTracker.set(HEAD_STEP, nbt.getInt("HeadStep"));
        }
        this.activeEmotion = getEmotion();
        this.bossBar.setColor(BAR_COLORS[activeEmotion]);
        if (hasCustomName()) bossBar.setName(getDisplayName());
    }

    @Override protected SoundEvent getAmbientSound() { return SoundEvents.ENTITY_ILLUSIONER_AMBIENT; }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return SoundEvents.ENTITY_ILLUSIONER_HURT; }
    @Override protected SoundEvent getDeathSound() { return SoundEvents.ENTITY_ILLUSIONER_DEATH; }
}
