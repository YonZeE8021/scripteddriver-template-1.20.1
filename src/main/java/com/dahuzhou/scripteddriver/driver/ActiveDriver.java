package com.dahuzhou.scripteddriver.driver;

import net.minecraft.registry.RegistryKey;
import net.minecraft.world.World;

import java.util.UUID;

public final class ActiveDriver {
	private final UUID entityUuid;
	private final String routeName;
	private final RegistryKey<World> worldKey;
	private double speedBlocksPerSecond;
	private int waypointIndex;

	public ActiveDriver(UUID entityUuid, String routeName, RegistryKey<World> worldKey,
			double speedBlocksPerSecond, int waypointIndex) {
		this.entityUuid = entityUuid;
		this.routeName = routeName;
		this.worldKey = worldKey;
		this.speedBlocksPerSecond = speedBlocksPerSecond;
		this.waypointIndex = waypointIndex;
	}

	public UUID entityUuid() {
		return entityUuid;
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

	public int waypointIndex() {
		return waypointIndex;
	}

	public void setWaypointIndex(int waypointIndex) {
		this.waypointIndex = waypointIndex;
	}
}
