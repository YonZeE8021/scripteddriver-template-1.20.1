package com.dahuzhou.scripteddriver.world;

import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.PersistentState;
import net.minecraft.world.PersistentStateManager;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public class RouteState extends PersistentState {
	public static final String STATE_KEY = "scripteddriver_routes";

	private final Map<String, List<Vec3d>> routes = new HashMap<>();
	private final Map<String, Boolean> routeLoops = new HashMap<>();
	private final Map<String, Boolean> routeNoGravity = new HashMap<>();
	/** Per-route speed override (blocks/s); absent key means use {@link #defaultSpeedBlocksPerSecond}. */
	private final Map<String, Double> routeSpeedOverrides = new HashMap<>();
	private double defaultSpeedBlocksPerSecond = 4.0;

	public RouteState() {
	}

	public static RouteState getOverworldState(ServerWorld overworld) {
		if (!overworld.getRegistryKey().equals(World.OVERWORLD)) {
			throw new IllegalArgumentException("RouteState must be loaded from the overworld");
		}
		PersistentStateManager manager = overworld.getPersistentStateManager();
		return manager.getOrCreate(RouteState::fromNbt, RouteState::new, STATE_KEY);
	}

	public static RouteState get(ServerWorld anyWorld) {
		ServerWorld overworld = anyWorld.getServer().getWorld(World.OVERWORLD);
		return getOverworldState(overworld);
	}

	private static RouteState fromNbt(NbtCompound nbt) {
		RouteState state = new RouteState();
		if (nbt.contains("defaultSpeed")) {
			state.defaultSpeedBlocksPerSecond = nbt.getDouble("defaultSpeed");
		}
		NbtCompound routesTag = nbt.getCompound("routes");
		for (String name : routesTag.getKeys()) {
			NbtCompound routeTag = routesTag.getCompound(name);
			NbtList pointsList = routeTag.getList("points", NbtElement.COMPOUND_TYPE);
			List<Vec3d> points = new ArrayList<>();
			for (int i = 0; i < pointsList.size(); i++) {
				NbtCompound p = pointsList.getCompound(i);
				points.add(new Vec3d(p.getDouble("x"), p.getDouble("y"), p.getDouble("z")));
			}
			state.routes.put(name, points);
			if (routeTag.contains("loop")) {
				state.routeLoops.put(name, routeTag.getBoolean("loop"));
			}
			if (routeTag.contains("noGravity")) {
				state.routeNoGravity.put(name, routeTag.getBoolean("noGravity"));
			}
			if (routeTag.contains("speed")) {
				state.routeSpeedOverrides.put(name, routeTag.getDouble("speed"));
			}
		}
		return state;
	}

	@Override
	public NbtCompound writeNbt(NbtCompound nbt) {
		nbt.putDouble("defaultSpeed", defaultSpeedBlocksPerSecond);
		NbtCompound routesTag = new NbtCompound();
		for (Map.Entry<String, List<Vec3d>> e : routes.entrySet()) {
			String name = e.getKey();
			NbtCompound routeTag = new NbtCompound();
			NbtList pointsList = new NbtList();
			for (Vec3d v : e.getValue()) {
				NbtCompound p = new NbtCompound();
				p.putDouble("x", v.x);
				p.putDouble("y", v.y);
				p.putDouble("z", v.z);
				pointsList.add(p);
			}
			routeTag.put("points", pointsList);
			routeTag.putBoolean("loop", routeLoops.getOrDefault(name, false));
			routeTag.putBoolean("noGravity", routeNoGravity.getOrDefault(name, false));
			Double speedOverride = routeSpeedOverrides.get(name);
			if (speedOverride != null) {
				routeTag.putDouble("speed", speedOverride);
			}
			routesTag.put(name, routeTag);
		}
		nbt.put("routes", routesTag);
		return nbt;
	}

	public double getDefaultSpeedBlocksPerSecond() {
		return defaultSpeedBlocksPerSecond;
	}

	public void setDefaultSpeedBlocksPerSecond(double blocksPerSecond) {
		this.defaultSpeedBlocksPerSecond = blocksPerSecond;
		markDirty();
	}

	/** Effective speed for {@code spawn} / display: per-route override or global default. */
	public double getSpeedBlocksPerSecondForRoute(String routeName) {
		Double o = routeSpeedOverrides.get(routeName);
		return o != null ? o : defaultSpeedBlocksPerSecond;
	}

	public void setRouteSpeedOverride(String routeName, double blocksPerSecond) {
		routeSpeedOverrides.put(routeName, blocksPerSecond);
		markDirty();
	}

	public void clearRouteSpeedOverride(String routeName) {
		if (routeSpeedOverrides.remove(routeName) != null) {
			markDirty();
		}
	}

	public boolean hasRouteSpeedOverride(String routeName) {
		return routeSpeedOverrides.containsKey(routeName);
	}

	public List<Vec3d> getPoints(String routeName) {
		List<Vec3d> pts = routes.get(routeName);
		return pts == null ? List.of() : Collections.unmodifiableList(pts);
	}

	public boolean routeExists(String routeName) {
		return routes.containsKey(routeName);
	}

	public void addPoint(String routeName, Vec3d point) {
		routes.computeIfAbsent(routeName, k -> new ArrayList<>()).add(point);
		markDirty();
	}

	public void clearRoute(String routeName) {
		List<Vec3d> pts = routes.get(routeName);
		if (pts != null) {
			pts.clear();
			markDirty();
		}
	}

	public void deleteRoute(String routeName) {
		boolean changed = routes.remove(routeName) != null;
		changed |= routeLoops.remove(routeName) != null;
		changed |= routeNoGravity.remove(routeName) != null;
		changed |= routeSpeedOverrides.remove(routeName) != null;
		if (changed) {
			markDirty();
		}
	}

	public void setLoop(String routeName, boolean loop) {
		routes.computeIfAbsent(routeName, k -> new ArrayList<>());
		routeLoops.put(routeName, loop);
		markDirty();
	}

	public boolean getLoop(String routeName) {
		return routeLoops.getOrDefault(routeName, false);
	}

	/** When false (default), entities use gravity and only horizontal steering; when true, full 3D motion and {@code setNoGravity(true)} on spawn. */
	public void setNoGravity(String routeName, boolean noGravity) {
		routes.computeIfAbsent(routeName, k -> new ArrayList<>());
		routeNoGravity.put(routeName, noGravity);
		markDirty();
	}

	public boolean getNoGravity(String routeName) {
		return routeNoGravity.getOrDefault(routeName, false);
	}

	public Set<String> listRouteNames() {
		return Collections.unmodifiableSet(routes.keySet());
	}

	public int getPointCount(String routeName) {
		List<Vec3d> pts = routes.get(routeName);
		return pts == null ? 0 : pts.size();
	}

	/**
	 * Closest waypoint in Euclidean distance to {@code pos}.
	 *
	 * @return empty if route missing or has no points; otherwise 1-based index, that point, and distance in blocks
	 */
	public Optional<NearestWaypointResult> findNearestWaypoint(String routeName, Vec3d pos) {
		List<Vec3d> pts = routes.get(routeName);
		if (pts == null || pts.isEmpty()) {
			return Optional.empty();
		}
		int bestI = 0;
		double bestD2 = pts.get(0).squaredDistanceTo(pos);
		for (int i = 1; i < pts.size(); i++) {
			double d2 = pts.get(i).squaredDistanceTo(pos);
			if (d2 < bestD2) {
				bestD2 = d2;
				bestI = i;
			}
		}
		Vec3d p = pts.get(bestI);
		return Optional.of(new NearestWaypointResult(bestI + 1, p, Math.sqrt(bestD2)));
	}

	public record NearestWaypointResult(int index1Based, Vec3d point, double distanceBlocks) {
	}

	public void removeLastPoint(String routeName) {
		List<Vec3d> pts = routes.get(routeName);
		if (pts == null || pts.isEmpty()) {
			return;
		}
		pts.remove(pts.size() - 1);
		markDirty();
	}

	/** @param index1Based 1..n */
	public void removePointAt1Based(String routeName, int index1Based) {
		List<Vec3d> pts = routes.get(routeName);
		if (pts == null) {
			return;
		}
		int i = index1Based - 1;
		if (i < 0 || i >= pts.size()) {
			return;
		}
		pts.remove(i);
		markDirty();
	}

	/**
	 * Insert {@code point} so it becomes the {@code index1Based}-th waypoint (1..n+1).
	 */
	public void insertPointAt1Based(String routeName, int index1Based, Vec3d point) {
		List<Vec3d> pts = routes.computeIfAbsent(routeName, k -> new ArrayList<>());
		int n = pts.size();
		if (index1Based < 1 || index1Based > n + 1) {
			return;
		}
		pts.add(index1Based - 1, point);
		markDirty();
	}

	/** @param index1Based 1..n */
	public void setPointAt1Based(String routeName, int index1Based, Vec3d point) {
		List<Vec3d> pts = routes.get(routeName);
		if (pts == null) {
			return;
		}
		int i = index1Based - 1;
		if (i < 0 || i >= pts.size()) {
			return;
		}
		pts.set(i, point);
		markDirty();
	}

	/** Overwrites {@code toRoute}: points, loop, no-gravity, and optional speed override copied from {@code fromRoute}. */
	public void copyRoute(String fromRoute, String toRoute) {
		List<Vec3d> src = routes.get(fromRoute);
		if (src == null) {
			return;
		}
		routes.put(toRoute, new ArrayList<>(src));
		routeLoops.put(toRoute, routeLoops.getOrDefault(fromRoute, false));
		routeNoGravity.put(toRoute, routeNoGravity.getOrDefault(fromRoute, false));
		Double spd = routeSpeedOverrides.get(fromRoute);
		if (spd != null) {
			routeSpeedOverrides.put(toRoute, spd);
		} else {
			routeSpeedOverrides.remove(toRoute);
		}
		markDirty();
	}

	/**
	 * Renames a route. Caller must ensure {@code newName} does not already exist and {@code oldName} exists.
	 */
	public void renameRoute(String oldName, String newName) {
		List<Vec3d> pts = routes.remove(oldName);
		if (pts == null) {
			return;
		}
		routes.put(newName, pts);
		if (routeLoops.containsKey(oldName)) {
			routeLoops.put(newName, routeLoops.remove(oldName));
		} else {
			routeLoops.remove(newName);
		}
		if (routeNoGravity.containsKey(oldName)) {
			routeNoGravity.put(newName, routeNoGravity.remove(oldName));
		} else {
			routeNoGravity.remove(newName);
		}
		if (routeSpeedOverrides.containsKey(oldName)) {
			routeSpeedOverrides.put(newName, routeSpeedOverrides.remove(oldName));
		} else {
			routeSpeedOverrides.remove(newName);
		}
		markDirty();
	}

	public void reversePoints(String routeName) {
		List<Vec3d> pts = routes.get(routeName);
		if (pts == null || pts.isEmpty()) {
			return;
		}
		Collections.reverse(pts);
		markDirty();
	}

	/** Whether {@code index1Based} is valid for delete/move on this route (1..n). */
	public boolean isValidPointIndex1Based(String routeName, int index1Based) {
		int n = getPointCount(routeName);
		return index1Based >= 1 && index1Based <= n;
	}

	/** Valid insert index: 1..n+1 (n = current size). */
	public boolean isValidInsertIndex1Based(String routeName, int index1Based) {
		int n = getPointCount(routeName);
		return index1Based >= 1 && index1Based <= n + 1;
	}
}
