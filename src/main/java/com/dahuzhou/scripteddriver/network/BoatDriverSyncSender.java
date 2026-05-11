package com.dahuzhou.scripteddriver.network;

import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;

import java.util.UUID;

public final class BoatDriverSyncSender {
	private BoatDriverSyncSender() {
	}

	public static void broadcast(ServerWorld world, UUID boatUuid, boolean scripted) {
		for (ServerPlayerEntity player : world.getPlayers()) {
			PacketByteBuf buf = PacketByteBufs.create();
			buf.writeUuid(boatUuid);
			buf.writeBoolean(scripted);
			ServerPlayNetworking.send(player, BoatDriverPackets.BOAT_SCRIPTED_S2C, buf);
		}
	}

	public static void broadcastBoatYaw(ServerWorld world, UUID boatUuid, float yawDegrees) {
		for (ServerPlayerEntity player : world.getPlayers()) {
			PacketByteBuf buf = PacketByteBufs.create();
			buf.writeUuid(boatUuid);
			buf.writeFloat(yawDegrees);
			ServerPlayNetworking.send(player, BoatDriverPackets.BOAT_YAW_S2C, buf);
		}
	}
}
