package com.dahuzhou.scripteddriver.driver;

import net.minecraft.registry.RegistryKey;
import net.minecraft.world.World;

import java.util.UUID;

public record ActiveDriver(
	UUID entityUuid,
	String routeName,
	int waypointIndex,
	double speedBlocksPerSecond,
	RegistryKey<World> worldKey
) {
}
