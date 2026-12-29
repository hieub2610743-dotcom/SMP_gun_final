package com.hellsing.guns.entity;

import com.hellsing.guns.HellsingGunsMod;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityGroup;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.FlyingItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.joml.Vector3f;

import java.util.HashSet;
import java.util.Set;

public class HellsingBulletEntity extends PersistentProjectileEntity implements FlyingItemEntity {
    public static final double MAX_RANGE = 20.0;

    private static final TrackedData<Boolean> IS_JACKAL = DataTracker.registerData(
        HellsingBulletEntity.class,
        TrackedDataHandlerRegistry.BOOLEAN
    );
    private static final DustParticleEffect CRIMSON_SPARK =
        new DustParticleEffect(new Vector3f(0.95f, 0.12f, 0.12f), 0.75f);

    private float bulletDamage = 12.0f;
    private int maxPierces = 0;
    private final Set<Integer> hitEntityIds = new HashSet<>();
    private Vec3d fixedVelocity = Vec3d.ZERO;
    private double maxRange = MAX_RANGE;
    private Vec3d startPos = Vec3d.ZERO;
    private boolean hasStartPos = false;

    public HellsingBulletEntity(EntityType<? extends HellsingBulletEntity> type, World world) {
        super(type, world);
        this.pickupType = PickupPermission.DISALLOWED;
        this.setNoGravity(true);
    }

    public HellsingBulletEntity(World world, LivingEntity owner, float damage, int pierceCount, boolean jackal) {
        super(HellsingGunsMod.HELLSING_BULLET, owner, world);
        this.pickupType = PickupPermission.DISALLOWED;
        this.bulletDamage = damage;
        this.maxPierces = Math.max(0, pierceCount);
        this.setPierceLevel((byte) Math.min(Byte.MAX_VALUE, this.maxPierces));
        this.setNoGravity(true);
        this.dataTracker.set(IS_JACKAL, jackal);
    }

    @Override
    protected void initDataTracker() {
        super.initDataTracker();
        this.dataTracker.startTracking(IS_JACKAL, false);
    }

    public void setStartPos(Vec3d startPos) {
        this.startPos = startPos;
        this.hasStartPos = true;
    }

    @Override
    public boolean hasNoGravity() {
        return true;
    }

    @Override
    protected float getDragInWater() {
        return 1.0f;
    }

    @Override
    public ItemStack getStack() {
        return new ItemStack(this.dataTracker.get(IS_JACKAL) ? Items.NETHERITE_SCRAP : Items.IRON_NUGGET);
    }

    @Override
    protected ItemStack asItemStack() {
        return ItemStack.EMPTY;
    }

    @Override
    public byte getPierceLevel() {
        return (byte) Math.min(Byte.MAX_VALUE, this.maxPierces);
    }

    @Override
    protected boolean canHit(Entity entity) {
        return super.canHit(entity) && !this.hitEntityIds.contains(entity.getId());
    }

    @Override
    public void setVelocity(Vec3d velocity) {
        super.setVelocity(velocity);
        this.fixedVelocity = velocity;
    }

    @Override
    public void tick() {
        if (!this.hasStartPos) {
            this.startPos = this.getPos();
            this.hasStartPos = true;
        }
        Vec3d prevVel = this.fixedVelocity.lengthSquared() > 0 ? this.fixedVelocity : this.getVelocity();
        super.tick();
        if (!this.isRemoved() && !this.inGround && prevVel.lengthSquared() > 0) {
            this.setVelocity(prevVel);
        }
        if (this.isRemoved()) {
            return;
        }
        if (this.getWorld().isClient) {
            if (this.dataTracker.get(IS_JACKAL)) {
                this.getWorld().addParticle(CRIMSON_SPARK, this.getX(), this.getY(), this.getZ(), 0.0, 0.0, 0.0);
            } else {
                this.getWorld().addParticle(ParticleTypes.SMOKE, this.getX(), this.getY(), this.getZ(), 0.0, 0.0, 0.0);
            }
        }
        if (this.maxRange > 0.0 && this.hasStartPos) {
            double maxSq = this.maxRange * this.maxRange;
            if (this.getPos().squaredDistanceTo(this.startPos) > maxSq) {
                if (!this.getWorld().isClient) {
                    this.discard();
                }
                return;
            }
        }
        if (this.age >= 60) {
            this.discard();
        }
    }

    @Override
    protected void onEntityHit(EntityHitResult hitResult) {
        if (this.getWorld().isClient) {
            return;
        }
        if (this.maxRange > 0.0 && this.hasStartPos) {
            double maxSq = this.maxRange * this.maxRange;
            if (hitResult.getPos().squaredDistanceTo(this.startPos) > maxSq) {
                this.discard();
                return;
            }
        }
        Entity target = hitResult.getEntity();
        Entity owner = this.getOwner();
        if (target == owner || this.hitEntityIds.contains(target.getId())) {
            return;
        }
        this.hitEntityIds.add(target.getId());

        float finalDamage = this.bulletDamage;
        if (target instanceof LivingEntity living && living.getGroup() == EntityGroup.UNDEAD) {
            finalDamage *= 1.5f; // Blessed silver bonus vs Undead
        }

        // Allow rapid dual-wield shots to register cleanly without i-frame loss
        target.timeUntilRegen = 0;
        DamageSource source = this.getWorld().getDamageSources().arrow(this, owner);
        boolean damaged = target.damage(source, finalDamage);

        if (damaged && target instanceof LivingEntity living) {
            Vec3d knock = this.getVelocity().multiply(1.0, 0.0, 1.0).normalize();
            double strength = this.dataTracker.get(IS_JACKAL) ? 0.55 : 0.25;
            if (knock.lengthSquared() > 1.0e-5) {
                living.addVelocity(knock.x * strength, 0.12, knock.z * strength);
            }
        }

        if (this.hitEntityIds.size() > this.maxPierces) {
            this.discard();
        }
    }

    @Override
    protected void onBlockHit(BlockHitResult blockHitResult) {
        if (this.getWorld().isClient) {
            Vec3d p = blockHitResult.getPos();
            this.getWorld().addParticle(ParticleTypes.SMOKE, p.x, p.y, p.z, 0.0, 0.04, 0.0);
        }
        this.discard();
    }

    @Override
    public void writeCustomDataToNbt(NbtCompound nbt) {
        super.writeCustomDataToNbt(nbt);
        nbt.putFloat("BulletDamage", this.bulletDamage);
        nbt.putInt("MaxPierces", this.maxPierces);
        nbt.putBoolean("IsJackal", this.dataTracker.get(IS_JACKAL));
        nbt.putDouble("VelX", this.fixedVelocity.x);
        nbt.putDouble("VelY", this.fixedVelocity.y);
        nbt.putDouble("VelZ", this.fixedVelocity.z);
        nbt.putDouble("MaxRange", this.maxRange);
        nbt.putBoolean("HasStartPos", this.hasStartPos);
        if (this.hasStartPos) {
            nbt.putDouble("StartX", this.startPos.x);
            nbt.putDouble("StartY", this.startPos.y);
            nbt.putDouble("StartZ", this.startPos.z);
        }
    }

    @Override
    public void readCustomDataFromNbt(NbtCompound nbt) {
        super.readCustomDataFromNbt(nbt);
        if (nbt.contains("BulletDamage")) {
            this.bulletDamage = nbt.getFloat("BulletDamage");
        }
        if (nbt.contains("MaxPierces")) {
            this.maxPierces = Math.max(0, nbt.getInt("MaxPierces"));
            this.setPierceLevel((byte) Math.min(Byte.MAX_VALUE, this.maxPierces));
        }
        if (nbt.contains("IsJackal")) {
            this.dataTracker.set(IS_JACKAL, nbt.getBoolean("IsJackal"));
        }
        if (nbt.contains("VelX") && nbt.contains("VelY") && nbt.contains("VelZ")) {
            this.fixedVelocity = new Vec3d(
                nbt.getDouble("VelX"),
                nbt.getDouble("VelY"),
                nbt.getDouble("VelZ")
            );
        }
        if (nbt.contains("MaxRange")) {
            this.maxRange = Math.max(0.0, nbt.getDouble("MaxRange"));
        }
        if (nbt.getBoolean("HasStartPos") && nbt.contains("StartX") && nbt.contains("StartY") && nbt.contains("StartZ")) {
            this.startPos = new Vec3d(
                nbt.getDouble("StartX"),
                nbt.getDouble("StartY"),
                nbt.getDouble("StartZ")
            );
            this.hasStartPos = true;
        }
        this.setNoGravity(true);
        if (this.fixedVelocity.lengthSquared() == 0.0 && this.getVelocity().lengthSquared() > 0.0) {
            this.fixedVelocity = this.getVelocity();
        }
    }
}
