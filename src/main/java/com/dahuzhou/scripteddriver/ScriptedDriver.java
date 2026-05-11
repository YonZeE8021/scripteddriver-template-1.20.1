package com.dahuzhou.scripteddriver;

import com.dahuzhou.scripteddriver.command.ScriptedDriverCommands;
import com.dahuzhou.scripteddriver.driver.DriverManager;
import com.dahuzhou.scripteddriver.driver.DriverSessionRegistry;
import com.dahuzhou.scripteddriver.entity.ScriptedDriverGroupHolder;
import com.dahuzhou.scripteddriver.fakeplayer.ScriptedDriverFakePlayer;
import com.dahuzhou.scripteddriver.network.BoatDriverSyncSender;
import com.dahuzhou.scripteddriver.network.RoutePreviewWatchers;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.entity.Entity;
import net.minecraft.entity.vehicle.BoatEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;

import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ScriptedDriver implements ModInitializer {
	public static final String MOD_ID = "scripteddriver";

	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		DriverManager.get().register();
		ScriptedDriverCommands.register();
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
				RoutePreviewWatchers.removePlayer(handler.getPlayer().getUuid()));
		ServerLifecycleEvents.SERVER_STARTED.register(ScriptedDriver::onServerStarted);
		ServerEntityEvents.ENTITY_LOAD.register(ScriptedDriver::onEntityLoad);
		LOGGER.info("ScriptedDriver loaded");
	}

	private static void onServerStarted(MinecraftServer server) {
		ScriptedDriverRuntime.refreshSessionToken();
		List<ServerPlayerEntity> copy = new ArrayList<>(server.getPlayerManager().getPlayerList());
		for (ServerPlayerEntity p : copy) {
			if (p instanceof ScriptedDriverFakePlayer) {
				server.getPlayerManager().remove(p);
			}
		}
	}

	private static void onEntityLoad(Entity entity, ServerWorld world) {
		ScriptedDriverGroupHolder holder = (ScriptedDriverGroupHolder) entity;
		if (holder.scripteddriver_isManagedDriverGroupMember()) {
			long stored = holder.scripteddriver_getStoredRuntimeToken();
			if (stored != ScriptedDriverRuntime.getSessionToken()) {
				MinecraftServer server = world.getServer();
				if (server != null) {
					server.execute(() -> DriverSessionRegistry.discardGroupByUuids(
							world,
							holder.scripteddriver_getGroupPullerUuid(),
							holder.scripteddriver_getGroupCartUuid(),
							holder.scripteddriver_getGroupFakeUuid()));
				}
			}
		}
		if (entity instanceof BoatEntity && DriverManager.get().isDriven(entity)) {
			BoatDriverSyncSender.broadcast(world, entity.getUuid(), true);
		}
	}
}
