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

	public static void send(ServerPlayerEntity player, List<Vec3d> points) {
		PacketByteBuf buf = PacketByteBufs.create();
		buf.writeVarInt(points.size());
		for (Vec3d p : points) {
			buf.writeDouble(p.x);
			buf.writeDouble(p.y);
			buf.writeDouble(p.z);
		}
		ServerPlayNetworking.send(player, RoutePreviewPackets.ROUTE_PREVIEW_S2C, buf);
	}
}
