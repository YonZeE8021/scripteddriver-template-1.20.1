package com.dahuzhou.scripteddriver.network;

import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.Vec3d;

import java.util.List;

public final class RoutePreviewSender {
	private RoutePreviewSender() {
	}

	/**
	 * @param loopWhenActive when {@code active}, whether the route is closed (last→first segment in preview)
	 */
	public static void sendPreview(ServerPlayerEntity player, boolean active, List<Vec3d> points, boolean loopWhenActive) {
		if (!ScriptedDriverPlayNetworking.canReceive(player, RoutePreviewPackets.ROUTE_PREVIEW_S2C)) {
			return;
		}
		PacketByteBuf buf = PacketByteBufs.create();
		buf.writeBoolean(active);
		if (active) {
			buf.writeBoolean(loopWhenActive);
			buf.writeVarInt(points.size());
			for (Vec3d p : points) {
				buf.writeDouble(p.x);
				buf.writeDouble(p.y);
				buf.writeDouble(p.z);
			}
		}
		ServerPlayNetworking.send(player, RoutePreviewPackets.ROUTE_PREVIEW_S2C, buf);
	}
}
