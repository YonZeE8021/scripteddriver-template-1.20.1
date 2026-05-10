package com.dahuzhou.scripteddriver.driver;

import com.dahuzhou.scripteddriver.mixin.BoatEntityAccessor;
import com.dahuzhou.scripteddriver.network.BoatDriverSyncSender;
import com.dahuzhou.scripteddriver.path.SmoothRoutePath;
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
	/** 沿弧长的最小前瞻距离（方块），略随速度增加。 */
	private static final double PATH_LOOKAHEAD_MIN_BLOCKS = 1.85;
	private static final double PATH_LOOKAHEAD_SPEED_SCALE = 0.38;
	/** 非闭合路径终点附近判定弧长（方块）。 */
	private static final double PATH_END_EPS = 0.22;
	/** 闭合路径过接缝：旧进度接近全长且投影回到起点附近时，将进度接到新一圈。 */
	private static final double LOOP_SEAM_ARC_BLOCKS = 1.85;
	/** 船每 tick 最大偏航角（度），近似 /tp facing 的连续版，避免船体猛甩。 */
	private static final float BOAT_MAX_YAW_DELTA_PER_TICK = 7.0f;
	/** While scripted, allow stepping up full blocks (similar to horses). */
	private static final float SCRIPTED_STEP_HEIGHT = 1.0f;
	private static final DriverManager INSTANCE = new DriverManager();

	private final Map<UUID, ActiveDriver> active = new ConcurrentHashMap<>();
	private final Map<String, CachedSmoothPath> smoothPathCache = new ConcurrentHashMap<>();

	private record CachedSmoothPath(int fingerprint, boolean loop, SmoothRoutePath path) {
	}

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
		float prevStep = entity.getStepHeight();
		entity.setStepHeight(SCRIPTED_STEP_HEIGHT);
		active.put(entity.getUuid(), new ActiveDriver(
				entity.getUuid(),
				routeName,
				world.getRegistryKey(),
				speedBlocksPerSecond,
				0.0,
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

	private static SmoothRoutePath smoothPathFor(String routeName, List<Vec3d> points, boolean loop,
			Map<String, CachedSmoothPath> cache) {
		int fp = SmoothRoutePath.fingerprint(points, loop);
		CachedSmoothPath cur = cache.get(routeName);
		if (cur != null && cur.fingerprint == fp && cur.loop == loop) {
			return cur.path();
		}
		SmoothRoutePath built = SmoothRoutePath.build(points, loop);
		cache.put(routeName, new CachedSmoothPath(fp, loop, built));
		return built;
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
		if (points.isEmpty()) {
			entity.setVelocity(Vec3d.ZERO);
			endDriving(world, entity.getUuid());
			return;
		}
		boolean loop = routes.getLoop(driver.routeName());
		boolean noGravityRoute = routes.getNoGravity(driver.routeName());
		double speedPerTick = driver.speedBlocksPerSecond() / 20.0;
		Vec3d pos = entity.getPos();

		SmoothRoutePath path = smoothPathFor(driver.routeName(), points, loop, smoothPathCache);
		if (path.isEmpty()) {
			entity.setVelocity(Vec3d.ZERO);
			endDriving(world, entity.getUuid());
			return;
		}

		double totalLen = path.totalLength();
		double sProj = path.closestS(pos, driver.pathArcLength());
		double pathS = advanceMonotonicPathS(driver.pathArcLength(), sProj, path);
		driver.setPathArcLength(pathS);

		if (!loop && pathS >= totalLen - PATH_END_EPS) {
			entity.setVelocity(Vec3d.ZERO);
			endDriving(world, entity.getUuid());
			return;
		}

		double lookAlong = PATH_LOOKAHEAD_MIN_BLOCKS + speedPerTick * 20.0 * PATH_LOOKAHEAD_SPEED_SCALE;
		double sLook = loop ? path.normalizeArcLength(pathS + lookAlong) : Math.min(pathS + lookAlong, totalLen);
		Vec3d lookPos = path.positionAtS(sLook);
		Vec3d toLook = lookPos.subtract(pos);
		applyVelocityAndYaw(entity, toLook, speedPerTick, noGravityRoute, lookPos, path, pathS);
	}

	private static double advanceMonotonicPathS(double pathS, double sProj, SmoothRoutePath path) {
		if (!path.loop()) {
			return Math.max(pathS, sProj);
		}
		double L = path.totalLength();
		if (L < 1e-6) {
			return 0.0;
		}
		if (pathS > L - LOOP_SEAM_ARC_BLOCKS && sProj < LOOP_SEAM_ARC_BLOCKS) {
			return sProj;
		}
		double next = Math.max(pathS, sProj);
		return path.normalizeArcLength(next);
	}

	private static void applyVelocityAndYaw(Entity entity, Vec3d toLook, double speedPerTick, boolean noGravityRoute,
			Vec3d lookAtWorld, SmoothRoutePath path, double pathS) {
		Vec3d motion;
		if (noGravityRoute) {
			double len = toLook.length();
			if (len < 1e-8) {
				entity.setVelocity(Vec3d.ZERO);
				return;
			}
			motion = toLook.multiply(speedPerTick / len);
			entity.setVelocity(motion);
		} else {
			Vec3d horiz = new Vec3d(toLook.x, 0.0, toLook.z);
			double hLen = horiz.length();
			if (hLen < 1e-8) {
				Vec3d tan = path.horizontalTangentAtS(path.normalizeArcLength(pathS));
				horiz = new Vec3d(tan.x, 0.0, tan.z);
				hLen = horiz.length();
			}
			if (hLen < 1e-8) {
				Vec3d v = entity.getVelocity();
				entity.setVelocity(0.0, v.y, 0.0);
				applyFacingFromLookTarget(entity, lookAtWorld, motionFallbackHorizontal(entity), noGravityRoute);
				return;
			}
			Vec3d hMotion = horiz.multiply(speedPerTick / hLen);
			Vec3d v = entity.getVelocity();
			motion = new Vec3d(hMotion.x, v.y, hMotion.z);
			entity.setVelocity(motion);
		}
		applyFacingFromLookTarget(entity, lookAtWorld, motion, noGravityRoute);
	}

	private static Vec3d motionFallbackHorizontal(Entity entity) {
		Vec3d m = entity.getVelocity();
		return new Vec3d(m.x, 0.0, m.z);
	}

	private static void applyFacingFromLookTarget(Entity entity, Vec3d lookAtWorld, Vec3d motion,
			boolean noGravityRoute) {
		double lx = lookAtWorld.x - entity.getX();
		double lz = lookAtWorld.z - entity.getZ();
		double hLookLen = Math.sqrt(lx * lx + lz * lz);
		float targetYaw = entity.getYaw();
		if (hLookLen > 1e-6) {
			targetYaw = MathHelper.wrapDegrees((float) (MathHelper.atan2(-lx, lz) * (180.0 / Math.PI)));
		} else {
			double hx = motion.x;
			double hz = motion.z;
			double planarLen = Math.sqrt(hx * hx + hz * hz);
			if (planarLen > 1e-6) {
				targetYaw = MathHelper.wrapDegrees((float) (MathHelper.atan2(-hx, hz) * (180.0 / Math.PI)));
			}
		}
		if (entity instanceof BoatEntity boat) {
			applySmoothedBoatFacing(boat, targetYaw);
			return;
		}
		entity.setYaw(targetYaw);
		entity.prevYaw = targetYaw;
		if (entity instanceof LivingEntity living) {
			float wyaw = MathHelper.wrapDegrees(targetYaw);
			living.setBodyYaw(wyaw);
			living.prevBodyYaw = wyaw;
			living.headYaw = wyaw;
			living.prevHeadYaw = wyaw;
		}
		float pitch;
		if (noGravityRoute) {
			double planarSpeed = Math.sqrt(motion.x * motion.x + motion.z * motion.z);
			double climb = Math.abs(motion.y);
			double mag = Math.sqrt(planarSpeed * planarSpeed + climb * climb);
			pitch = (float) MathHelper.clamp(
					Math.asin(MathHelper.clamp(motion.y / Math.max(mag, 1e-6), -1.0, 1.0)) * (180.0 / Math.PI),
					-89.0f,
					89.0f);
		} else {
			pitch = 0.0f;
		}
		entity.setPitch(pitch);
		entity.prevPitch = pitch;
	}

	private static void applySmoothedBoatFacing(BoatEntity boat, float targetYawDeg) {
		float current = boat.getYaw();
		float delta = MathHelper.wrapDegrees(targetYawDeg - current);
		float step = MathHelper.clamp(delta, -BOAT_MAX_YAW_DELTA_PER_TICK, BOAT_MAX_YAW_DELTA_PER_TICK);
		float newYaw = MathHelper.wrapDegrees(current + step);
		boat.setYaw(newYaw);
		boat.prevYaw = newYaw;
		BoatEntityAccessor access = (BoatEntityAccessor) (Object) boat;
		access.scripteddriver_setBoatYaw(newYaw);
		access.scripteddriver_setBoatPitch(0.0f);
		boat.setPitch(0.0f);
		boat.prevPitch = 0.0f;
	}
}
