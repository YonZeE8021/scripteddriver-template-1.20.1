package com.dahuzhou.scripteddriver;

import com.dahuzhou.scripteddriver.command.ScriptedDriverCommands;
import com.dahuzhou.scripteddriver.driver.DriverManager;
import com.dahuzhou.scripteddriver.entity.ModEntities;
import com.dahuzhou.scripteddriver.network.BoatDriverSyncSender;
import com.dahuzhou.scripteddriver.network.RoutePreviewWatchers;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.entity.Entity;
import net.minecraft.entity.vehicle.BoatEntity;
import net.minecraft.server.world.ServerWorld;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ScriptedDriver implements ModInitializer {
	public static final String MOD_ID = "scripteddriver";

	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		ModEntities.register();
		DriverManager.get().register();
		ScriptedDriverCommands.register();
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
				RoutePreviewWatchers.removePlayer(handler.getPlayer().getUuid()));
		ServerEntityEvents.ENTITY_LOAD.register(ScriptedDriver::onEntityLoadResyncBoat);
		LOGGER.info("ScriptedDriver loaded");
	}

	private static void onEntityLoadResyncBoat(Entity entity, ServerWorld world) {
		if (entity instanceof BoatEntity && DriverManager.get().isDriven(entity)) {
			BoatDriverSyncSender.broadcast(world, entity.getUuid(), true);
		}
	}
}
