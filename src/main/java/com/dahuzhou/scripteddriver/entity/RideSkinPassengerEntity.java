package com.dahuzhou.scripteddriver.entity;

import com.dahuzhou.scripteddriver.ScriptedDriver;
import com.dahuzhou.scripteddriver.network.RideSkinPassengerSyncSender;
import com.mojang.authlib.GameProfile;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;
import java.util.UUID;

/**
 * 仅作载具乘客：客户端用玩家模型渲染；无 AI、无名称标签。
 */
public final class RideSkinPassengerEntity extends MobEntity {
	/** 相对原版坐骑竖直偏移（负值更低）。 */
	private static final double RIDING_HEIGHT_OFFSET = -0.35;

	private static final TrackedData<Optional<UUID>> SKIN_UUID = DataTracker.registerData(
			RideSkinPassengerEntity.class, TrackedDataHandlerRegistry.OPTIONAL_UUID);

	public RideSkinPassengerEntity(EntityType<? extends RideSkinPassengerEntity> type, World world) {
		super(type, world);
		setInvulnerable(true);
		setSilent(true);
		setCustomNameVisible(false);
		setPersistent();
	}

	public static DefaultAttributeContainer.Builder createAttributes() {
		return MobEntity.createMobAttributes()
				.add(EntityAttributes.GENERIC_MAX_HEALTH, 20.0)
				.add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.0);
	}

	@Override
	protected void initDataTracker() {
		super.initDataTracker();
		dataTracker.startTracking(SKIN_UUID, Optional.empty());
	}

	@Override
	protected void initGoals() {
	}

	@Override
	public double getHeightOffset() {
		return RIDING_HEIGHT_OFFSET;
	}

	@Override
	public boolean canBeHitByProjectile() {
		return false;
	}

	@Override
	public boolean damage(DamageSource source, float amount) {
		return false;
	}

	@Override
	public void tick() {
		super.tick();
		Entity v = getVehicle();
		if (v != null && v.isAlive()) {
			float y = MathHelper.wrapDegrees(v.getYaw());
			setYaw(y);
			setBodyYaw(y);
			setHeadYaw(y);
			prevYaw = y;
			prevBodyYaw = y;
			prevHeadYaw = y;
		}
		if (!getWorld().isClient && age % 20 == 0) {
			if (v == null || !v.isAlive()) {
				discard();
			}
		}
	}

	public void setSkinUuid(UUID uuid) {
		dataTracker.set(SKIN_UUID, Optional.of(uuid));
	}

	public GameProfile getGameProfile() {
		return dataTracker.get(SKIN_UUID)
				.map(id -> new GameProfile(id, ScriptedDriver.MOD_ID + "_skin"))
				.orElseGet(() -> new GameProfile(new UUID(0L, 0L), ScriptedDriver.MOD_ID + "_skin"));
	}

	@Nullable
	public UUID getSkinUuidOrNull() {
		return dataTracker.get(SKIN_UUID).orElse(null);
	}

	@Override
	public void writeCustomDataToNbt(NbtCompound nbt) {
		super.writeCustomDataToNbt(nbt);
		dataTracker.get(SKIN_UUID).ifPresent(uuid -> nbt.putUuid("SkinUuid", uuid));
	}

	@Override
	public void readCustomDataFromNbt(NbtCompound nbt) {
		super.readCustomDataFromNbt(nbt);
		if (nbt.containsUuid("SkinUuid")) {
			dataTracker.set(SKIN_UUID, Optional.of(nbt.getUuid("SkinUuid")));
		}
	}

	/**
	 * 在已存在于世界的载具上生成并挂载到 0 号乘客位。
	 */
	public static boolean spawnAndMountFirstSeat(ServerWorld world, Entity vehicle, UUID skinUuid) {
		MinecraftServer server = world.getServer();
		GameProfile sessionProfile = new GameProfile(skinUuid, ScriptedDriver.MOD_ID + "_skin");
		if (server != null) {
			server.getSessionService().fillProfileProperties(sessionProfile, false);
		}
		RideSkinPassengerEntity dummy = new RideSkinPassengerEntity(ModEntities.RIDE_SKIN_PASSENGER, world);
		dummy.setSkinUuid(skinUuid);
		dummy.refreshPositionAndAngles(vehicle.getX(), vehicle.getY(), vehicle.getZ(), vehicle.getYaw(), 0.0f);
		dummy.setAiDisabled(true);
		dummy.setNoGravity(true);
		dummy.setVelocity(net.minecraft.util.math.Vec3d.ZERO);
		dummy.clearGoalsAndTasks();
		dummy.setTarget(null);
		dummy.getNavigation().stop();
		if (!world.spawnEntity(dummy)) {
			return false;
		}
		if (!dummy.startRiding(vehicle, false)) {
			dummy.discard();
			return false;
		}
		RideSkinPassengerSyncSender.broadcastProfile(world, dummy.getId(), sessionProfile);
		return true;
	}
}
