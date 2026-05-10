package com.dahuzhou.scripteddriver.driver;

import com.dahuzhou.scripteddriver.network.BoatDriverSyncSender;
import com.dahuzhou.scripteddriver.mixin.BoatEntityAccessor;
import com.dahuzhou.scripteddriver.world.RouteState;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.vehicle.BoatEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class DriverManager {
	private static final double WAYPOINT_EPSILON = 0.22;
	/** With gravity, require both horizontal closeness and roughly same height (after stepping). */
	private static final double WAYPOINT_VERTICAL_EPSILON = 1.25;
	/** While scripted, allow stepping up full blocks (similar to horses). */
	private static final float SCRIPTED_STEP_HEIGHT = 1.0f;
	private static final DriverManager INSTANCE = new DriverManager();

	private final Map<UUID, ActiveDriver> active = new ConcurrentHashMap<>();

	private DriverManager() {
	}

	public static DriverManager get() {
		return INSTANCE;
	}

	public void register() {
		ServerTickEvents.END_WORLD_TICK.register(this::applySteeringToBoatsAfterEntities);
	}

	/**
	 * Boats let passengers / vanilla logic overwrite velocity and yaw during {@link BoatEntity#tick}.
	 * Applying scripted motion after all entities in the world have ticked keeps movement and heading stable,
	 * including when a player is riding.
	 */
	private void applySteeringToBoatsAfterEntities(ServerWorld world) {
		for (ActiveDriver driver : active.values()) {
			if (!driver.worldKey().equals(world.getRegistryKey())) {
				continue;
			}
			Entity entity = world.getEntity(driver.entityUuid());
			if (entity instanceof BoatEntity boat && boat.isAlive()) {
				applySteering(boat);
			}
		}
	}

	public boolean isDriven(Entity entity) {
		return entity != null && active.containsKey(entity.getUuid());
	}

	public void start(ServerWorld world, Entity entity, String routeName, double speedBlocksPerSecond) {
		RouteState rs = RouteState.get(world);
		int n = rs.getPointCount(routeName);
		int startWaypoint = n >= 2 ? 1 : 0;
		float prevStep = entity.getStepHeight();
		entity.setStepHeight(SCRIPTED_STEP_HEIGHT);
		active.put(entity.getUuid(), new ActiveDriver(
				entity.getUuid(),
				routeName,
				world.getRegistryKey(),
				speedBlocksPerSecond,
				startWaypoint,
				prevStep));
		BoatDriverSyncSender.broadcast(world, entity.getUuid(), true);
	}

	public void remove(ServerWorld world, UUID entityUuid) {
		endDriving(world, entityUuid);
	}

	private void endDriving(ServerWorld world, UUID uuid) {
		ActiveDriver driver = active.remove(uuid);
		if (driver != null) {
			Entity entity = world.getEntity(uuid);
			if (entity != null) {
				entity.setStepHeight(driver.stepHeightBeforeDrive());
			}
			BoatDriverSyncSender.broadcast(world, uuid, false);
		}
	}

	public void applySteering(Entity entity) {
		if (!(entity.getWorld() instanceof ServerWorld world)) {
			return;
		}
		ActiveDriver driver = active.get(entity.getUuid());
		if (driver == null || !driver.worldKey().equals(world.getRegistryKey())) {
			return;
		}
		RouteState routes = RouteState.get(world);
		List<Vec3d> points = new ArrayList<>(routes.getPoints(driver.routeName()));
		int n = points.size();
		if (n == 0) {
			entity.setVelocity(Vec3d.ZERO);
			endDriving(world, entity.getUuid());
			return;
		}
		boolean loop = routes.getLoop(driver.routeName());
		boolean noGravityRoute = routes.getNoGravity(driver.routeName());
		double speedPerTick = driver.speedBlocksPerSecond() / 20.0;
		Vec3d pos = entity.getPos();

		while (true) {
			int ti = driver.waypointIndex();
			if (ti >= n) {
				if (loop) {
					driver.setWaypointIndex(0);
					continue;
				}
				entity.setVelocity(Vec3d.ZERO);
				endDriving(world, entity.getUuid());
				return;
			}

			Vec3d target = points.get(ti);
			boolean reached;
			if (noGravityRoute) {
				reached = pos.distanceTo(target) <= WAYPOINT_EPSILON;
			} else {
				double dx = target.x - pos.x;
				double dz = target.z - pos.z;
				double hDist = Math.sqrt(dx * dx + dz * dz);
				double vDist = Math.abs(target.y - pos.y);
				reached = hDist <= WAYPOINT_EPSILON && vDist <= WAYPOINT_VERTICAL_EPSILON;
			}
			if (reached) {
				int next = nextWaypointIndex(ti, n, loop);
				if (next == ti) {
					entity.setVelocity(Vec3d.ZERO);
					endDriving(world, entity.getUuid());
					return;
				}
				driver.setWaypointIndex(next);
				continue;
			}

			Vec3d toTarget = target.subtract(pos);
			applyVelocityAndYaw(entity, toTarget, speedPerTick, noGravityRoute);
			return;
		}
	}

	private static void applyVelocityAndYaw(Entity entity, Vec3d direction, double speedPerTick, boolean noGravityRoute) {
		Vec3d motion;
		if (noGravityRoute) {
			double len = direction.length();
			if (len < 1e-8) {
				entity.setVelocity(Vec3d.ZERO);
				return;
			}
			motion = direction.multiply(speedPerTick / len);
			entity.setVelocity(motion);
		} else {
			Vec3d horiz = new Vec3d(direction.x, 0.0, direction.z);
			double hLen = horiz.length();
			if (hLen < 1e-8) {
				Vec3d v = entity.getVelocity();
				entity.setVelocity(0.0, v.y, 0.0);
				return;
			}
			Vec3d hMotion = horiz.multiply(speedPerTick / hLen);
			Vec3d v = entity.getVelocity();
			motion = new Vec3d(hMotion.x, v.y, hMotion.z);
			entity.setVelocity(motion);
		}
		double hx = motion.x;
		double hz = motion.z;
		double planarLen = Math.sqrt(hx * hx + hz * hz);
		if (planarLen > 1e-6) {
			float yaw = MathHelper.wrapDegrees((float) (MathHelper.atan2(-hx, hz) * (180.0 / Math.PI)));
			entity.setYaw(yaw);
			entity.prevYaw = yaw;
			if (entity instanceof LivingEntity living) {
				float wyaw = MathHelper.wrapDegrees(yaw);
				living.setBodyYaw(wyaw);
				living.prevBodyYaw = wyaw;
				living.headYaw = wyaw;
				living.prevHeadYaw = wyaw;
			}
		}
		float pitch;
		if (entity instanceof BoatEntity) {
			pitch = 0.0f;
		} else if (noGravityRoute) {
			pitch = (float) MathHelper.clamp(
					Math.asin(MathHelper.clamp(motion.y / Math.max(speedPerTick, 1e-6), -1.0, 1.0)) * (180.0 / Math.PI),
					-89.0f,
					89.0f);
		} else {
			pitch = 0.0f;
		}
		entity.setPitch(pitch);
		entity.prevPitch = pitch;
		if (entity instanceof BoatEntity boat) {
			BoatEntityAccessor access = (BoatEntityAccessor) (Object) boat;
			access.scripteddriver_setBoatYaw(entity.getYaw());
			access.scripteddriver_setBoatPitch(entity.getPitch());
		}
	}

	private static int nextWaypointIndex(int i, int n, boolean loop) {
		if (n == 0) {
			return 0;
		}
		int j = i + 1;
		if (j >= n) {
			return loop ? 0 : i;
		}
		return j;
	}
}
