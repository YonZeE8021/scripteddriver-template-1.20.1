package com.dahuzhou.scripteddriver.client;

import com.mojang.authlib.GameProfile;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 服务端下发的完整 {@link GameProfile}（含 textures），按实体网络 id 缓存。
 */
public final class RideSkinPassengerSkinCache {
	private static final Map<Integer, GameProfile> BY_NETWORK_ID = new ConcurrentHashMap<>();

	private RideSkinPassengerSkinCache() {
	}

	public static void put(int networkEntityId, GameProfile profile) {
		BY_NETWORK_ID.put(networkEntityId, profile);
	}

	public static GameProfile get(int networkEntityId) {
		return BY_NETWORK_ID.get(networkEntityId);
	}

	public static void remove(int networkEntityId) {
		BY_NETWORK_ID.remove(networkEntityId);
	}

	public static void clear() {
		BY_NETWORK_ID.clear();
	}
}
