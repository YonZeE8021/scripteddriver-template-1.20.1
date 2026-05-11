package com.dahuzhou.scripteddriver.network;

import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;

import java.util.Collection;

public final class RideSkinPassengerSyncSender {
	private RideSkinPassengerSyncSender() {
	}

	/**
	 * 将 Mojang 填好的 profile（含 textures 属性）发给本维度所有玩家，供客户端皮肤缓存使用。
	 */
	public static void broadcastProfile(ServerWorld world, int entityNetworkId, GameProfile filledProfile) {
		Collection<Property> tex = filledProfile.getProperties().get("textures");
		Property prop = tex == null || tex.isEmpty() ? null : tex.iterator().next();
		for (ServerPlayerEntity player : world.getPlayers()) {
			PacketByteBuf buf = PacketByteBufs.create();
			buf.writeVarInt(entityNetworkId);
			buf.writeUuid(filledProfile.getId());
			buf.writeString(filledProfile.getName());
			if (prop == null) {
				buf.writeBoolean(false);
			} else {
				buf.writeBoolean(true);
				buf.writeString(prop.getValue());
				String sig = prop.getSignature();
				if (sig != null && !sig.isEmpty()) {
					buf.writeBoolean(true);
					buf.writeString(sig);
				} else {
					buf.writeBoolean(false);
				}
			}
			ServerPlayNetworking.send(player, RideSkinPassengerPackets.RIDE_SKIN_PROFILE_S2C, buf);
		}
	}
}
