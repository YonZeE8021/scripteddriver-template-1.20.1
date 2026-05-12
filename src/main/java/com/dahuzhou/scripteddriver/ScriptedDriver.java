package com.dahuzhou.scripteddriver;

import com.dahuzhou.scripteddriver.command.ScriptedDriverCommands;
import com.dahuzhou.scripteddriver.driver.DriverManager;
import com.dahuzhou.scripteddriver.driver.DriverSession;
import com.dahuzhou.scripteddriver.driver.DriverSessionRegistry;
import com.dahuzhou.scripteddriver.entity.ScriptedDriverGroupHolder;
import com.dahuzhou.scripteddriver.fakeplayer.ScriptedDriverFakePlayer;
import com.dahuzhou.scripteddriver.network.BoatDriverSyncSender;
import com.dahuzhou.scripteddriver.network.RoutePreviewWatchers;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.vehicle.BoatEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.world.World;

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
		UseEntityCallback.EVENT.register(ScriptedDriver::onUseScriptedDriverFakePlayer);
		AttackEntityCallback.EVENT.register(ScriptedDriver::onAttackScriptedDriverFakePlayer);
		LOGGER.info("ScriptedDriver loaded");
	}

	private static ActionResult onUseScriptedDriverFakePlayer(PlayerEntity player, World world,
			Hand hand, Entity entity, EntityHitResult hitResult) {
		if (world.isClient() || !(world instanceof ServerWorld sw) || hand != Hand.MAIN_HAND) {
			return ActionResult.PASS;
		}
		return tryStartDriverViaFakePlayer(player, sw, entity);
	}

	private static ActionResult onAttackScriptedDriverFakePlayer(PlayerEntity player, World world,
			Hand hand, Entity entity, EntityHitResult hitResult) {
		if (world.isClient() || !(world instanceof ServerWorld sw) || hand != Hand.MAIN_HAND) {
			return ActionResult.PASS;
		}
		return tryStartDriverViaFakePlayer(player, sw, entity);
	}

	/**
	 * Starts scripted motion when a real player uses or attacks a {@link ScriptedDriverFakePlayer} for this session.
	 */
	private static ActionResult tryStartDriverViaFakePlayer(PlayerEntity player, ServerWorld sw, Entity entity) {
		if (!(entity instanceof ScriptedDriverFakePlayer)) {
			return ActionResult.PASS;
		}
		if (!(player instanceof ServerPlayerEntity sp) || player instanceof ScriptedDriverFakePlayer) {
			return ActionResult.PASS;
		}
		DriverSession session = DriverSessionRegistry.get().getByFakePlayerUuid(entity.getUuid());
		if (session == null) {
			return ActionResult.PASS;
		}
		if (!session.worldKey().equals(sw.getRegistryKey())) {
			return ActionResult.PASS;
		}
		Entity puller = sw.getEntity(session.pullerUuid());
		if (puller == null || !puller.isAlive() || DriverManager.get().isDriven(puller)) {
			return ActionResult.PASS;
		}
		if (!DriverManager.get().startDrivingFromSession(sw, session)) {
			return ActionResult.PASS;
		}
		DriverManager.get().applySteering(puller);
		session.setProximityStopWatcherUuid(sp.getUuid());
		return ActionResult.SUCCESS;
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
