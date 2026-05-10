package com.dahuzhou.scripteddriver.network;

import com.dahuzhou.scripteddriver.world.RouteState;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tracks which route each player is previewing; pushes updates when route points change.
 */
public final class RoutePreviewWatchers {
	private static final ConcurrentHashMap<UUID, String> PLAYER_TO_ROUTE = new ConcurrentHashMap<>();

	private RoutePreviewWatchers() {
	}

	public static void removePlayer(UUID playerId) {
		PLAYER_TO_ROUTE.remove(playerId);
	}

	/**
	 * @return true if preview is now on after this call; false if it was turned off
	 */
	public static boolean toggle(ServerPlayerEntity player, String routeName, RouteState state) {
		UUID id = player.getUuid();
		String current = PLAYER_TO_ROUTE.get(id);
		if (routeName.equals(current)) {
			PLAYER_TO_ROUTE.remove(id);
			RoutePreviewSender.sendPreview(player, false, List.of(), false);
			return false;
		}
		List<Vec3d> pts = new ArrayList<>(state.getPoints(routeName));
		PLAYER_TO_ROUTE.put(id, routeName);
		RoutePreviewSender.sendPreview(player, true, pts, state.getLoop(routeName));
		return true;
	}

	public static void onRouteDataChanged(MinecraftServer server, String routeName) {
		RouteState rs = RouteState.get(server.getWorld(World.OVERWORLD));
		if (!rs.routeExists(routeName)) {
			for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
				if (routeName.equals(PLAYER_TO_ROUTE.get(p.getUuid()))) {
					RoutePreviewSender.sendPreview(p, false, List.of(), false);
					PLAYER_TO_ROUTE.remove(p.getUuid());
				}
			}
			return;
		}
		List<Vec3d> pts = new ArrayList<>(rs.getPoints(routeName));
		for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
			if (routeName.equals(PLAYER_TO_ROUTE.get(p.getUuid()))) {
				RoutePreviewSender.sendPreview(p, true, pts, rs.getLoop(routeName));
			}
		}
	}

	/** After {@code oldName} was renamed to {@code newName}; keeps preview open for affected players. */
	public static void onRouteRenamed(MinecraftServer server, String oldName, String newName) {
		RouteState rs = RouteState.get(server.getWorld(World.OVERWORLD));
		for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
			UUID id = p.getUuid();
			if (!oldName.equals(PLAYER_TO_ROUTE.get(id))) {
				continue;
			}
			PLAYER_TO_ROUTE.put(id, newName);
			if (!rs.routeExists(newName)) {
				RoutePreviewSender.sendPreview(p, false, List.of(), false);
				PLAYER_TO_ROUTE.remove(id);
				continue;
			}
			List<Vec3d> pts = new ArrayList<>(rs.getPoints(newName));
			if (pts.isEmpty()) {
				RoutePreviewSender.sendPreview(p, false, List.of(), false);
				PLAYER_TO_ROUTE.remove(id);
				continue;
			}
			RoutePreviewSender.sendPreview(p, true, pts, rs.getLoop(newName));
		}
	}
}
