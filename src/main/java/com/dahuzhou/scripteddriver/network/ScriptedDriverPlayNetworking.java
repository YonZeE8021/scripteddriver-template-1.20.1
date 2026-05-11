package com.dahuzhou.scripteddriver.network;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

public final class ScriptedDriverPlayNetworking {
	private ScriptedDriverPlayNetworking() {
	}

	public static boolean canReceive(ServerPlayerEntity player, Identifier channel) {
		return ServerPlayNetworking.canSend(player, channel);
	}
}
