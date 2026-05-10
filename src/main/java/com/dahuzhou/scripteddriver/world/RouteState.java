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
import java.util.Set;

public class RouteState extends PersistentState {
	public static final String STATE_KEY = "scripteddriver_routes";

	private final Map<String, List<Vec3d>> routes = new HashMap<>();
	private final Map<String, Boolean> routeLoops = new HashMap<>();
	private final Map<String, Boolean> routeNoGravity = new HashMap<>();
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
}
