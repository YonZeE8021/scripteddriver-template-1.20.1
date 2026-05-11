package com.dahuzhou.scripteddriver.client;

import com.dahuzhou.scripteddriver.mixin.BoatEntityAccessor;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.vehicle.BoatEntity;

import java.util.ArrayList;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class ClientBoatScriptedTracker {
	private static final Set<UUID> SCRIPTED_BOATS = ConcurrentHashMap.newKeySet();
	/**
	 * 生成后尽快把私有 {@code boatYaw} 与实体 yaw 对齐（原版同步先到 yaw）。
	 */
	private static final Set<UUID> PENDING_BOAT_INTERP_SYNC = ConcurrentHashMap.newKeySet();

	private ClientBoatScriptedTracker() {
	}

	public static boolean isScriptedBoat(UUID uuid) {
		return SCRIPTED_BOATS.contains(uuid);
	}

	public static void setScripted(UUID uuid, boolean scripted) {
		if (scripted) {
			SCRIPTED_BOATS.add(uuid);
		} else {
			SCRIPTED_BOATS.remove(uuid);
			PENDING_BOAT_INTERP_SYNC.remove(uuid);
		}
	}

	public static void markPendingBoatInterpSync(UUID uuid) {
		if (SCRIPTED_BOATS.contains(uuid)) {
			PENDING_BOAT_INTERP_SYNC.add(uuid);
		}
	}

	public static void flushPendingBoatInterpSync(ClientWorld world) {
		if (PENDING_BOAT_INTERP_SYNC.isEmpty()) {
			return;
		}
		for (UUID uuid : new ArrayList<>(PENDING_BOAT_INTERP_SYNC)) {
			if (trySyncBoatInterpFields(world, uuid)) {
				PENDING_BOAT_INTERP_SYNC.remove(uuid);
			}
		}
	}

	/**
	 * @return true if nothing left to wait for (synced, or entity present but not a boat — stop retrying)
	 */
	public static boolean trySyncBoatInterpFields(ClientWorld world, UUID uuid) {
		Entity entity = null;
		for (Entity e : world.getEntities()) {
			if (e.getUuid().equals(uuid)) {
				entity = e;
				break;
			}
		}
		if (entity == null) {
			return false;
		}
		if (!(entity instanceof BoatEntity boat)) {
			return true;
		}
		float yaw = boat.getYaw();
		float pitch = boat.getPitch();
		BoatEntityAccessor access = (BoatEntityAccessor) (Object) boat;
		access.scripteddriver_setBoatYaw(yaw);
		access.scripteddriver_setBoatPitch(pitch);
		boat.prevYaw = yaw;
		boat.prevPitch = pitch;
		return true;
	}
}
