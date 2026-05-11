package com.dahuzhou.scripteddriver.client;

import com.dahuzhou.scripteddriver.entity.ModEntities;
import com.dahuzhou.scripteddriver.entity.RideSkinPassengerEntity;
import com.dahuzhou.scripteddriver.network.BoatDriverPackets;
import com.dahuzhou.scripteddriver.network.RoutePreviewPackets;
import com.dahuzhou.scripteddriver.network.RideSkinPassengerPackets;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class ScriptedDriverClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		EntityRendererRegistry.register(ModEntities.RIDE_SKIN_PASSENGER, RideSkinPassengerRenderer::new);
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) ->
				client.execute(() -> {
					RoutePreviewState.applyServerPreview(false, List.of(), false);
					RideSkinPassengerSkinCache.clear();
				}));
		ClientEntityEvents.ENTITY_UNLOAD.register((entity, world) -> {
			if (entity instanceof RideSkinPassengerEntity) {
				RideSkinPassengerSkinCache.remove(entity.getId());
			}
		});
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			if (client.world != null) {
				ClientBoatScriptedTracker.flushPendingBoatInterpSync(client.world);
			}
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
		ClientPlayNetworking.registerGlobalReceiver(RideSkinPassengerPackets.RIDE_SKIN_PROFILE_S2C, (client, handler, buf, responseSender) -> {
			int entityId = buf.readVarInt();
			UUID uuid = buf.readUuid();
			String name = buf.readString();
			boolean hasTex = buf.readBoolean();
			String texValue = null;
			String texSig = null;
			if (hasTex) {
				texValue = buf.readString();
				if (buf.readBoolean()) {
					texSig = buf.readString();
				}
			}
			String capName = name;
			UUID capUuid = uuid;
			boolean capHasTex = hasTex;
			String capTexValue = texValue;
			String capTexSig = texSig;
			int capEntityId = entityId;
			client.execute(() -> {
				GameProfile gp = new GameProfile(capUuid, capName);
				if (capHasTex && capTexValue != null) {
					if (capTexSig != null) {
						gp.getProperties().put("textures", new Property("textures", capTexValue, capTexSig));
					} else {
						gp.getProperties().put("textures", new Property("textures", capTexValue));
					}
				}
				RideSkinPassengerSkinCache.put(capEntityId, gp);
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
