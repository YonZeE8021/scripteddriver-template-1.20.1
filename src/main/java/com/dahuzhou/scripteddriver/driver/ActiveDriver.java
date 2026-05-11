package com.dahuzhou.scripteddriver.driver;

import net.minecraft.registry.RegistryKey;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

public final class ActiveDriver {
	private final UUID entityUuid;
	private final String routeName;
	private final RegistryKey<World> worldKey;
	private final float stepHeightBeforeDrive;
	/** Nifty Carts：与此牵引实体锁定的车厢 UUID（可选）。 */
	@Nullable
	private final UUID niftyAttachedCartUuid;
	private double speedBlocksPerSecond;
	/** 沿平滑路径的弧长进度（米），用于投影与前瞻。 */
	private double pathArcLength;
	/** 船：服务端平滑后的偏航（度），首帧前为 NaN。 */
	private float boatSmoothedYaw;

	public ActiveDriver(UUID entityUuid, String routeName, RegistryKey<World> worldKey,
			double speedBlocksPerSecond, double pathArcLength, float boatSmoothedYawInitial,
			float stepHeightBeforeDrive, @Nullable UUID niftyAttachedCartUuid) {
		this.entityUuid = entityUuid;
		this.routeName = routeName;
		this.worldKey = worldKey;
		this.speedBlocksPerSecond = speedBlocksPerSecond;
		this.pathArcLength = pathArcLength;
		this.boatSmoothedYaw = boatSmoothedYawInitial;
		this.stepHeightBeforeDrive = stepHeightBeforeDrive;
		this.niftyAttachedCartUuid = niftyAttachedCartUuid;
	}

	public float stepHeightBeforeDrive() {
		return stepHeightBeforeDrive;
	}

	public UUID entityUuid() {
		return entityUuid;
	}

	@Nullable
	public UUID niftyAttachedCartUuid() {
		return niftyAttachedCartUuid;
	}

	public String routeName() {
		return routeName;
	}

	public RegistryKey<World> worldKey() {
		return worldKey;
	}

	public double speedBlocksPerSecond() {
		return speedBlocksPerSecond;
	}

	public void setSpeedBlocksPerSecond(double speedBlocksPerSecond) {
		this.speedBlocksPerSecond = speedBlocksPerSecond;
	}

	public double pathArcLength() {
		return pathArcLength;
	}

	public void setPathArcLength(double pathArcLength) {
		this.pathArcLength = pathArcLength;
	}

	public float boatSmoothedYaw() {
		return boatSmoothedYaw;
	}

	public void setBoatSmoothedYaw(float boatSmoothedYaw) {
		this.boatSmoothedYaw = boatSmoothedYaw;
	}
}
