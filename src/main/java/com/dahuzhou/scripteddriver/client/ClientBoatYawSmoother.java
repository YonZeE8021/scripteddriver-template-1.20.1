package com.dahuzhou.scripteddriver.client;

import com.dahuzhou.scripteddriver.mixin.BoatEntityAccessor;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.MathHelper;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 在客户端按渲染帧平滑船体偏航：网络/逻辑仍以 20Hz 更新实体 yaw，
 * 此处用角速度上限在帧间插值，消除“慢但不顺”的阶梯感。
 */
public final class ClientBoatYawSmoother {
	/** 追赶同步目标的最大角速度（度/秒）。 */
	private static final float MAX_YAW_DEG_PER_SEC = 320f;
	private static final float SNAP_EPS_DEG = 0.12f;

	private static final Map<UUID, Float> NETWORK_TARGET_YAW = new ConcurrentHashMap<>();
	private static final Map<UUID, Float> DISPLAY_YAW = new ConcurrentHashMap<>();
	private static long lastStepNanos = System.nanoTime();

	private ClientBoatYawSmoother() {
	}

	public static void clearAll() {
		NETWORK_TARGET_YAW.clear();
		DISPLAY_YAW.clear();
		lastStepNanos = System.nanoTime();
	}

	public static void removeBoat(UUID uuid) {
		NETWORK_TARGET_YAW.remove(uuid);
		DISPLAY_YAW.remove(uuid);
	}

	/**
	 * 网络或初始化刚写入实体 yaw 后调用，记录要追赶的目标角。
	 */
	public static void onNetworkBoatYaw(UUID uuid, float serverYawDegrees) {
		float wrapped = MathHelper.wrapDegrees(serverYawDegrees);
		NETWORK_TARGET_YAW.put(uuid, wrapped);
		DISPLAY_YAW.putIfAbsent(uuid, wrapped);
	}

	/** 生成后首次对齐 boatYaw 与实体 yaw。 */
	public static void seedDisplayYaw(UUID uuid, float yawDegrees) {
		float w = MathHelper.wrapDegrees(yawDegrees);
		NETWORK_TARGET_YAW.put(uuid, w);
		DISPLAY_YAW.put(uuid, w);
	}

	public static void smoothStep(ClientWorld world) {
		long now = System.nanoTime();
		float dt = (now - lastStepNanos) * 1.0e-9f;
		lastStepNanos = now;
		dt = MathHelper.clamp(dt, 1.0f / 240.0f, 0.1f);
		float maxStep = MAX_YAW_DEG_PER_SEC * dt;

		ClientBoatScriptedTracker.forEachScriptedBoat(world, boat -> {
			UUID id = boat.getUuid();
			Float targetObj = NETWORK_TARGET_YAW.get(id);
			if (targetObj == null) {
				return;
			}
			float target = targetObj;
			float display = DISPLAY_YAW.computeIfAbsent(id, k -> target);
			float delta = MathHelper.wrapDegrees(target - display);
			float newDisplay;
			if (Math.abs(delta) <= SNAP_EPS_DEG) {
				newDisplay = target;
			} else {
				float step = MathHelper.clamp(delta, -maxStep, maxStep);
				newDisplay = MathHelper.wrapDegrees(display + step);
			}
			float prev = display;
			DISPLAY_YAW.put(id, newDisplay);
			boat.prevYaw = prev;
			boat.setYaw(newDisplay);
			boat.prevPitch = boat.getPitch();
			BoatEntityAccessor access = (BoatEntityAccessor) (Object) boat;
			access.scripteddriver_setBoatYaw(newDisplay);
			access.scripteddriver_setBoatPitch(boat.getPitch());
		});
	}
}
