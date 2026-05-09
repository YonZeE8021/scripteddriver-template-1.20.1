package com.dahuzhou.scripteddriver.driver;

import com.dahuzhou.scripteddriver.world.RouteState;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.Entity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Vec3d;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class DriverManager {
	private static final double WAYPOINT_EPSILON = 0.25;
	private static final DriverManager INSTANCE = new DriverManager();

	private final Map<UUID, ActiveDriver> active = new ConcurrentHashMap<>();

	private DriverManager() {
	}

	public static DriverManager get() {
		return INSTANCE;
	}

	public void register() {
		ServerTickEvents.END_WORLD_TICK.register(this::tickWorld);
	}

	public void start(ServerWorld world, UUID entityUuid, String routeName, double speedBlocksPerSecond) {
		active.put(entityUuid, new ActiveDriver(entityUuid, routeName, 0, speedBlocksPerSecond, world.getRegistryKey()));
	}

	public void remove(UUID entityUuid) {
		active.remove(entityUuid);
	}

	private void tickWorld(ServerWorld world) {
		RouteState routes = RouteState.get(world);
		Iterator<Map.Entry<UUID, ActiveDriver>> it = active.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<UUID, ActiveDriver> entry = it.next();
			ActiveDriver driver = entry.getValue();
			if (!driver.worldKey().equals(world.getRegistryKey())) {
				continue;
			}
			Entity entity = world.getEntity(driver.entityUuid());
			if (entity == null || !entity.isAlive()) {
				it.remove();
				continue;
			}
			java.util.List<Vec3d> points = routes.getPoints(driver.routeName());
			if (points.isEmpty()) {
				entity.setVelocity(Vec3d.ZERO);
				it.remove();
				continue;
			}
			int idx = driver.waypointIndex();
			if (idx >= points.size()) {
				if (routes.getLoop(driver.routeName())) {
					idx = 0;
					entry.setValue(new ActiveDriver(driver.entityUuid(), driver.routeName(), 0, driver.speedBlocksPerSecond(), driver.worldKey()));
				} else {
					entity.setVelocity(Vec3d.ZERO);
					it.remove();
					continue;
				}
			}
			Vec3d target = points.get(idx);
			Vec3d pos = entity.getPos();
			Vec3d toTarget = target.subtract(pos);
			double dist = toTarget.length();
			if (dist <= WAYPOINT_EPSILON) {
				int next = idx + 1;
				if (next >= points.size()) {
					if (routes.getLoop(driver.routeName())) {
						next = 0;
					} else {
						entity.setVelocity(Vec3d.ZERO);
						it.remove();
						continue;
					}
				}
				entry.setValue(new ActiveDriver(driver.entityUuid(), driver.routeName(), next, driver.speedBlocksPerSecond(), driver.worldKey()));
				continue;
			}
			double speedPerTick = driver.speedBlocksPerSecond() / 20.0;
			Vec3d motion = toTarget.normalize().multiply(speedPerTick);
			entity.setVelocity(motion);
		}
	}
}
