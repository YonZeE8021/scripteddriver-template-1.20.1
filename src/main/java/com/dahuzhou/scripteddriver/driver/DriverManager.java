package com.dahuzhou.scripteddriver.driver;

import com.dahuzhou.scripteddriver.compat.NiftyCartsCompat;
import com.dahuzhou.scripteddriver.mixin.BoatEntityAccessor;
import com.dahuzhou.scripteddriver.network.BoatDriverSyncSender;
import com.dahuzhou.scripteddriver.path.SmoothRoutePath;
import com.dahuzhou.scripteddriver.world.RouteState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.MovementType;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.vehicle.BoatEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.jetbrains.annotations.Nullable;

public final class DriverManager {
	/** 沿弧长的最小前瞻距离（方块），略随速度增加。 */
	private static final double PATH_LOOKAHEAD_MIN_BLOCKS = 1.85;
	private static final double PATH_LOOKAHEAD_SPEED_SCALE = 0.38;
	/** 非闭合路径终点附近判定弧长（方块）。 */
	private static final double PATH_END_EPS = 0.22;
	/** 闭合路径过接缝：旧进度接近全长且投影回到起点附近时，将进度接到新一圈。 */
	private static final double LOOP_SEAM_ARC_BLOCKS = 1.85;

	/** 船：粗控制点前向窗口（段数），局部再细分用于前瞻。 */
	private static final int BOAT_FORWARD_CONTROL_SEGMENTS = 6;
	/** 船：窗口内 Catmull-Rom 每段步数（越高弯道几何越细，仅每船每 tick 临时构建）。 */
	private static final int BOAT_STEPS_PER_SEGMENT = 52;
	/** 船：每 tick 最大偏航变化（度），随速度略增，便于原版客户端插值显得顺滑。 */
	private static final float BOAT_YAW_MAX_STEP_MIN = 5.5f;
	private static final float BOAT_YAW_MAX_STEP_MAX = 13.5f;
	private static final float BOAT_YAW_SPEED_SCALE = 0.42f;

	/**
	 * Slightly above 1.0 so {@link net.minecraft.entity.Entity#adjustMovementForCollisions} step-up
	 * does not lose to float / voxel boundaries at a full block.
	 */
	private static final float SCRIPTED_STEP_HEIGHT = 1.0625f;
	/**
	 * When {@code !isOnGround()} and movement is horizontal-only, vanilla step logic may skip because
	 * {@code bl4} requires {@code isOnGround() || (movement.y < 0 && ...)}; a tiny downward component
	 * restores step-up without visible motion.
	 */
	private static final double SCRIPTED_MOVE_STEP_ASSIST_Y = -5.0E-4;
	/** Same base as {@link net.minecraft.entity.LivingEntity#travel} land branch ({@code d = 0.08}). */
	private static final double VANILLA_TICK_GRAVITY = 0.08;
	/** 右键假人启动后，监视玩家离开牵引体超过该距离（方块）则自动暂停。 */
	private static final double PROXIMITY_STOP_BLOCKS = 10.0;
	private static final double PROXIMITY_STOP_SQ = PROXIMITY_STOP_BLOCKS * PROXIMITY_STOP_BLOCKS;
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
		// Scripted boat: {@link com.dahuzhou.scripteddriver.mixin.BoatEntityMixin} applies {@link #applySteering}
		// in {@code tick} right after INVOKE {@code updateVelocity} (not END_WORLD_TICK, to avoid double path progress).
	}

	public boolean isDriven(Entity entity) {
		return entity != null && active.containsKey(entity.getUuid());
	}

	/**
	 * 脚本牵引实体与 {@link ActiveDriver#niftyAttachedCartUuid()} 绑定的 Nifty 车厢之间不互相推挤，
	 * 避免车厢 tick 中的 soft push 抵消脚本位移。
	 */
	public boolean shouldSuppressMutualPushWithAttachedNiftyCart(Entity a, Entity b) {
		if (a == null || b == null) {
			return false;
		}
		return isScriptedPullerPushingThisCart(a, b) || isScriptedPullerPushingThisCart(b, a);
	}

	private boolean isScriptedPullerPushingThisCart(Entity puller, Entity maybeCart) {
		if (!isDriven(puller) || !NiftyCartsCompat.isAbstractDrawnCart(maybeCart)) {
			return false;
		}
		ActiveDriver driver = active.get(puller.getUuid());
		if (driver == null) {
			return false;
		}
		UUID cartUuid = driver.niftyAttachedCartUuid();
		return cartUuid != null && cartUuid.equals(maybeCart.getUuid());
	}

	public void start(ServerWorld world, Entity entity, String routeName, double speedBlocksPerSecond) {
		start(world, entity, routeName, speedBlocksPerSecond, null);
	}

	public void start(ServerWorld world, Entity entity, String routeName, double speedBlocksPerSecond,
			@Nullable UUID niftyAttachedCartUuid) {
		start(world, entity, routeName, speedBlocksPerSecond, niftyAttachedCartUuid, 0.0, Float.NaN);
	}

	/**
	 * Begins scripted motion with optional restored path progress (e.g. after {@code /scripteddriver stop}).
	 */
	public void start(ServerWorld world, Entity entity, String routeName, double speedBlocksPerSecond,
			@Nullable UUID niftyAttachedCartUuid, double initialPathArcLength, float initialBoatSmoothedYaw) {
		float prevStep = entity.getStepHeight();
		entity.setStepHeight(SCRIPTED_STEP_HEIGHT);
		active.put(entity.getUuid(), new ActiveDriver(
				entity.getUuid(),
				routeName,
				world.getRegistryKey(),
				speedBlocksPerSecond,
				initialPathArcLength,
				initialBoatSmoothedYaw,
				prevStep,
				niftyAttachedCartUuid));
		BoatDriverSyncSender.broadcast(world, entity.getUuid(), true);
	}

	/**
	 * Starts driving from a registered {@link DriverSession}; returns false if entity missing, dead, or already active.
	 */
	public boolean startDrivingFromSession(ServerWorld world, DriverSession session) {
		if (!session.worldKey().equals(world.getRegistryKey())) {
			return false;
		}
		Entity entity = world.getEntity(session.pullerUuid());
		if (entity == null || !entity.isAlive()) {
			return false;
		}
		if (active.containsKey(session.pullerUuid())) {
			return false;
		}
		start(world, entity, session.routeName(), session.speedBlocksPerSecond(), session.cartUuid(),
				session.savedPathArcLength(), session.savedBoatSmoothedYaw());
		return true;
	}

	/**
	 * Stops scripted motion for the session's puller and copies progress into the session for a later {@code start}.
	 */
	public boolean pauseDrivingFromSession(ServerWorld world, DriverSession session) {
		if (!session.worldKey().equals(world.getRegistryKey())) {
			return false;
		}
		ActiveDriver ad = active.get(session.pullerUuid());
		if (ad == null) {
			return false;
		}
		session.copyProgressFrom(ad);
		endDriving(world, session.pullerUuid());
		session.clearProximityStopWatcherUuid();
		return true;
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

	private void discardManagedGroupIfAny(ServerWorld world, UUID pullerUuid) {
		DriverSession session = DriverSessionRegistry.get().getByPullerUuid(pullerUuid);
		if (session != null) {
			DriverSessionRegistry.get().discardGroupEntities(world, session);
		}
	}

	/**
	 * @return true if driving was paused this tick (caller must skip steering).
	 */
	private boolean maybePauseForProximityWatcher(ServerWorld world, Entity puller) {
		DriverSession session = DriverSessionRegistry.get().getByPullerUuid(puller.getUuid());
		if (session == null) {
			return false;
		}
		UUID watchUuid = session.proximityStopWatcherUuid();
		if (watchUuid == null) {
			return false;
		}
		MinecraftServer server = world.getServer();
		if (server == null) {
			return false;
		}
		ServerPlayerEntity watcher = server.getPlayerManager().getPlayer(watchUuid);
		if (watcher == null
				|| !watcher.isAlive()
				|| !watcher.getWorld().getRegistryKey().equals(world.getRegistryKey())
				|| watcher.squaredDistanceTo(puller) > PROXIMITY_STOP_SQ) {
			pauseDrivingFromSession(world, session);
			return true;
		}
		return false;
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
		if (maybePauseForProximityWatcher(world, entity)) {
			return;
		}
		if (entity instanceof LivingEntity living) {
			living.setStepHeight(SCRIPTED_STEP_HEIGHT);
		}
		RouteState routes = RouteState.get(world);
		List<Vec3d> points = new ArrayList<>(routes.getPoints(driver.routeName()));
		if (points.isEmpty()) {
			entity.setVelocity(Vec3d.ZERO);
			UUID pullerUuid = entity.getUuid();
			endDriving(world, pullerUuid);
			discardManagedGroupIfAny(world, pullerUuid);
			return;
		}
		boolean loop = routes.getLoop(driver.routeName());
		boolean noGravityRoute = routes.getNoGravity(driver.routeName());
		double speedPerTick = driver.speedBlocksPerSecond() / 20.0;
		Vec3d pos = entity.getPos();

		SmoothRoutePath path = smoothPathFor(driver.routeName(), points, loop, smoothPathCache);
		if (path.isEmpty()) {
			entity.setVelocity(Vec3d.ZERO);
			UUID pullerUuid = entity.getUuid();
			endDriving(world, pullerUuid);
			discardManagedGroupIfAny(world, pullerUuid);
			return;
		}

		double totalLen = path.totalLength();
		double sProj = path.closestS(pos, driver.pathArcLength());
		double pathS = advanceMonotonicPathS(driver.pathArcLength(), sProj, path);
		driver.setPathArcLength(pathS);

		if (!loop && pathS >= totalLen - PATH_END_EPS) {
			entity.setVelocity(Vec3d.ZERO);
			UUID pullerUuid = entity.getUuid();
			endDriving(world, pullerUuid);
			discardManagedGroupIfAny(world, pullerUuid);
			return;
		}

		double lookAlong = PATH_LOOKAHEAD_MIN_BLOCKS + speedPerTick * 20.0 * PATH_LOOKAHEAD_SPEED_SCALE;
		double sLook = loop ? path.normalizeArcLength(pathS + lookAlong) : Math.min(pathS + lookAlong, totalLen);
		Vec3d lookPos = path.positionAtS(sLook);
		if (entity instanceof BoatEntity) {
			Vec3d boatLook = SmoothRoutePath.boatLookaheadWorldPosition(
					points, loop, pos, lookAlong, BOAT_FORWARD_CONTROL_SEGMENTS, BOAT_STEPS_PER_SEGMENT);
			if (boatLook.squaredDistanceTo(pos) > 1e-8) {
				lookPos = boatLook;
			}
		}
		Vec3d toLook = lookPos.subtract(pos);
		applyVelocityAndYaw(entity, toLook, speedPerTick, noGravityRoute, lookPos, path, pathS, driver);
		repairNiftyCartPull(world, entity, driver);
		integrateScriptedLivingMove(entity, noGravityRoute);
	}

	/**
	 * 假玩家骑乘时 {@link LivingEntity#travelControlled} 在 {@code !isLogicalSideForUpdatingMovement()} 分支
	 * 不调用 {@link LivingEntity#travel}，因此不会执行 {@code applyMovementInput} 内的 {@code move}；
	 * 仅 {@code setVelocity} 不会产生水平位移，这里补一步与陆地移动一致的积分。
	 */
	private static void integrateScriptedLivingMove(Entity entity, boolean noGravityRoute) {
		if (!(entity instanceof LivingEntity living) || entity.getWorld().isClient()) {
			return;
		}
		if (!(living.getControllingPassenger() instanceof PlayerEntity)) {
			return;
		}
		if (living.isLogicalSideForUpdatingMovement()) {
			return;
		}
		Vec3d motion = living.getVelocity();
		if (motion.lengthSquared() < 1e-12) {
			return;
		}
		double mx = motion.x;
		double my = motion.y;
		double mz = motion.z;
		if (!living.isOnGround()
				&& mx * mx + mz * mz > 1e-12
				&& my > SCRIPTED_MOVE_STEP_ASSIST_Y
				&& my <= 0.0) {
			my = SCRIPTED_MOVE_STEP_ASSIST_Y;
		}
		living.move(MovementType.SELF, new Vec3d(mx, my, mz));
		if (!noGravityRoute) {
			applyVanillaLandVelocityAfterMove(living);
		}
	}

	/**
	 * Mirrors {@link net.minecraft.entity.LivingEntity#travel} land branch after {@code move}:
	 * gravity on stored {@code y}, then horizontal slip/friction and vertical {@code 0.98} dampening.
	 */
	private static void applyVanillaLandVelocityAfterMove(LivingEntity living) {
		Vec3d v = living.getVelocity();
		// Same as {@link net.minecraft.entity.Entity#getVelocityAffectingPos()} (protected on Entity).
		BlockPos blockPos = BlockPos.ofFloored(
				living.getX(), living.getBoundingBox().minY - 0.5000001, living.getZ());
		float p = living.getWorld().getBlockState(blockPos).getBlock().getSlipperiness();
		float fxx = living.isOnGround() ? p * 0.91F : 0.91F;
		double q = v.y;
		if (living.hasStatusEffect(StatusEffects.LEVITATION)) {
			q += (0.05 * (living.getStatusEffect(StatusEffects.LEVITATION).getAmplifier() + 1) - v.y) * 0.2;
		} else if (!living.hasNoGravity()) {
			q -= VANILLA_TICK_GRAVITY;
		}
		if (living.hasNoDrag()) {
			living.setVelocity(v.x, q, v.z);
		} else {
			living.setVelocity(v.x * fxx, q * 0.98F, v.z * fxx);
		}
	}

	private static void repairNiftyCartPull(ServerWorld world, Entity puller, ActiveDriver driver) {
		UUID cartUuid = driver.niftyAttachedCartUuid();
		if (cartUuid == null || !NiftyCartsCompat.isAvailable()) {
			return;
		}
		Entity cart = world.getEntity(cartUuid);
		if (cart == null || !cart.isAlive()) {
			return;
		}
		try {
			NiftyCartsCompat.ensurePulling(cart, puller);
		} catch (ReflectiveOperationException ignored) {
		}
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
			Vec3d lookAtWorld, SmoothRoutePath path, double pathS, ActiveDriver driver) {
		Vec3d motion;
		if (noGravityRoute) {
			double len = toLook.length();
			if (len < 1e-8) {
				entity.setVelocity(Vec3d.ZERO);
				applyFacingFromLookTarget(entity, lookAtWorld, Vec3d.ZERO, true, driver);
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
				applyFacingFromLookTarget(entity, lookAtWorld, motionFallbackHorizontal(entity), noGravityRoute, driver);
				return;
			}
			Vec3d hMotion = horiz.multiply(speedPerTick / hLen);
			Vec3d v = entity.getVelocity();
			motion = new Vec3d(hMotion.x, v.y, hMotion.z);
			entity.setVelocity(motion);
		}
		applyFacingFromLookTarget(entity, lookAtWorld, motion, noGravityRoute, driver);
	}

	private static Vec3d motionFallbackHorizontal(Entity entity) {
		Vec3d m = entity.getVelocity();
		return new Vec3d(m.x, 0.0, m.z);
	}

	private static void applyFacingFromLookTarget(Entity entity, Vec3d lookAtWorld, Vec3d motion,
			boolean noGravityRoute, ActiveDriver driver) {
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
			applyBoatFacing(boat, targetYaw, driver);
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

	/**
	 * 每 tick 小步逼近理想朝向，配合原版实体同步插值；不依赖客户端自定义包。
	 */
	private static void applyBoatFacing(BoatEntity boat, float targetYawDeg, ActiveDriver driver) {
		float target = MathHelper.wrapDegrees(targetYawDeg);
		float cur = driver.boatSmoothedYaw();
		if (Float.isNaN(cur)) {
			cur = MathHelper.wrapDegrees(boat.getYaw());
			driver.setBoatSmoothedYaw(cur);
		}
		float delta = MathHelper.wrapDegrees(target - cur);
		float maxStep = boatMaxYawStepDegrees(driver.speedBlocksPerSecond());
		float step = MathHelper.clamp(delta, -maxStep, maxStep);
		float newYaw = MathHelper.wrapDegrees(cur + step);
		driver.setBoatSmoothedYaw(newYaw);
		boat.prevYaw = cur;
		boat.setYaw(newYaw);
		BoatEntityAccessor access = (BoatEntityAccessor) (Object) boat;
		access.scripteddriver_setBoatYaw(newYaw);
		access.scripteddriver_setBoatPitch(0.0f);
		boat.setPitch(0.0f);
		boat.prevPitch = 0.0f;
	}

	private static float boatMaxYawStepDegrees(double speedBlocksPerSecond) {
		float extra = (float) (speedBlocksPerSecond * BOAT_YAW_SPEED_SCALE);
		return MathHelper.clamp(BOAT_YAW_MAX_STEP_MIN + extra, BOAT_YAW_MAX_STEP_MIN, BOAT_YAW_MAX_STEP_MAX);
	}
}
