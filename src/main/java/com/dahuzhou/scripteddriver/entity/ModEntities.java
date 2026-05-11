package com.dahuzhou.scripteddriver.entity;

import com.dahuzhou.scripteddriver.ScriptedDriver;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityTypeBuilder;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;

public final class ModEntities {
	public static final EntityType<RideSkinPassengerEntity> RIDE_SKIN_PASSENGER = Registry.register(
			Registries.ENTITY_TYPE,
			new Identifier(ScriptedDriver.MOD_ID, "ride_skin_passenger"),
			FabricEntityTypeBuilder.create(SpawnGroup.MISC, RideSkinPassengerEntity::new)
					.dimensions(EntityDimensions.fixed(0.6f, 1.8f))
					.trackRangeBlocks(64)
					.trackedUpdateRate(1)
					.forceTrackedVelocityUpdates(true)
					.build());

	private ModEntities() {
	}

	public static void register() {
		FabricDefaultAttributeRegistry.register(RIDE_SKIN_PASSENGER, RideSkinPassengerEntity.createAttributes());
	}
}
