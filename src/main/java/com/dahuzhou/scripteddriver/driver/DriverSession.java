package com.dahuzhou.scripteddriver.driver;

import net.minecraft.registry.RegistryKey;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * Registered scripted driver group (not necessarily in {@link DriverManager#active} until {@code start}).
 */
public final class DriverSession {
	private final String driverId;
	private final RegistryKey<World> worldKey;
	private final UUID pullerUuid;
	@Nullable
	private final UUID cartUuid;
	@Nullable
	private final UUID fakePlayerUuid;
	private final String routeName;
	private volatile double speedBlocksPerSecond;
	private volatile double savedPathArcLength;
	private volatile float savedBoatSmoothedYaw;
	private volatile float stepHeightBeforeDrive;
	/** 非空：由右键假人启动时绑定的真玩家；该玩家离开牵引体过远时自动暂停。 */
	@Nullable
	private volatile UUID proximityStopWatcherUuid;

	public DriverSession(String driverId, RegistryKey<World> worldKey, UUID pullerUuid,
			@Nullable UUID cartUuid, @Nullable UUID fakePlayerUuid, String routeName,
			double speedBlocksPerSecond, double initialPathArcLength, float initialBoatSmoothedYaw,
			float stepHeightBeforeDrive) {
		this.driverId = driverId;
		this.worldKey = worldKey;
		this.pullerUuid = pullerUuid;
		this.cartUuid = cartUuid;
		this.fakePlayerUuid = fakePlayerUuid;
		this.routeName = routeName;
		this.speedBlocksPerSecond = speedBlocksPerSecond;
		this.savedPathArcLength = initialPathArcLength;
		this.savedBoatSmoothedYaw = initialBoatSmoothedYaw;
		this.stepHeightBeforeDrive = stepHeightBeforeDrive;
	}

	public String driverId() {
		return driverId;
	}

	public RegistryKey<World> worldKey() {
		return worldKey;
	}

	public UUID pullerUuid() {
		return pullerUuid;
	}

	@Nullable
	public UUID cartUuid() {
		return cartUuid;
	}

	@Nullable
	public UUID fakePlayerUuid() {
		return fakePlayerUuid;
	}

	public String routeName() {
		return routeName;
	}

	public double speedBlocksPerSecond() {
		return speedBlocksPerSecond;
	}

	public void setSpeedBlocksPerSecond(double speedBlocksPerSecond) {
		this.speedBlocksPerSecond = speedBlocksPerSecond;
	}

	public double savedPathArcLength() {
		return savedPathArcLength;
	}

	public float savedBoatSmoothedYaw() {
		return savedBoatSmoothedYaw;
	}

	public float stepHeightBeforeDrive() {
		return stepHeightBeforeDrive;
	}

	public void copyProgressFrom(ActiveDriver driver) {
		this.savedPathArcLength = driver.pathArcLength();
		this.savedBoatSmoothedYaw = driver.boatSmoothedYaw();
		this.stepHeightBeforeDrive = driver.stepHeightBeforeDrive();
	}

	@Nullable
	public UUID proximityStopWatcherUuid() {
		return proximityStopWatcherUuid;
	}

	public void setProximityStopWatcherUuid(@Nullable UUID uuid) {
		this.proximityStopWatcherUuid = uuid;
	}

	public void clearProximityStopWatcherUuid() {
		this.proximityStopWatcherUuid = null;
	}
}
