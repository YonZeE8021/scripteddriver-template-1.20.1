package com.dahuzhou.scripteddriver.client;

import com.dahuzhou.scripteddriver.network.BoatDriverPackets;
import com.dahuzhou.scripteddriver.network.RoutePreviewPackets;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.Vec3d;

import java.util.UUID;
import java.util.ArrayList;
import java.util.List;

public class ScriptedDriverClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		// 每渲染帧在画实体前追赶网络 yaw，避免仅 20Hz 游戏刻插值带来的颗粒感
		WorldRenderEvents.BEFORE_ENTITIES.register(worldRenderContext -> {
			ClientWorld world = MinecraftClient.getInstance().world;
			if (world != null) {
				ClientBoatYawSmoother.smoothStep(world);
			}
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) ->
				client.execute(() -> {
					RoutePreviewState.applyServerPreview(false, List.of(), false);
					ClientBoatYawSmoother.clearAll();
				}));
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			if (client.world != null) {
				ClientBoatScriptedTracker.flushPendingBoatInterpSync(client.world);
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(BoatDriverPackets.BOAT_YAW_S2C, (client, handler, buf, responseSender) -> {
			UUID uuid = buf.readUuid();
			float yaw = buf.readFloat();
			client.execute(() -> ClientBoatYawSmoother.onNetworkBoatYaw(uuid, yaw));
		});
		ClientPlayNetworking.registerGlobalReceiver(BoatDriverPackets.BOAT_SCRIPTED_S2C, (client, handler, buf, responseSender) -> {
			UUID uuid = buf.readUuid();
			boolean scripted = buf.readBoolean();
			client.execute(() -> {
				ClientBoatScriptedTracker.setScripted(uuid, scripted);
				if (scripted) {
					if (client.world == null
							|| !ClientBoatScriptedTracker.trySyncBoatInterpFields(client.world, uuid)) {
						ClientBoatScriptedTracker.markPendingBoatInterpSync(uuid);
					}
				}
			});
		});
		ClientPlayNetworking.registerGlobalReceiver(RoutePreviewPackets.ROUTE_PREVIEW_S2C, (client, handler, buf, responseSender) -> {
			boolean active = buf.readBoolean();
			boolean loop = false;
			List<Vec3d> list = List.of();
			if (active) {
				loop = buf.readBoolean();
				int n = buf.readVarInt();
				list = new ArrayList<>(n);
				for (int i = 0; i < n; i++) {
					list.add(new Vec3d(buf.readDouble(), buf.readDouble(), buf.readDouble()));
				}
			}
			List<Vec3d> captured = list;
			boolean capActive = active;
			boolean capLoop = loop;
			client.execute(() -> RoutePreviewState.applyServerPreview(capActive, captured, capLoop));
		});
		RoutePreviewRenderer.register();
	}
}
