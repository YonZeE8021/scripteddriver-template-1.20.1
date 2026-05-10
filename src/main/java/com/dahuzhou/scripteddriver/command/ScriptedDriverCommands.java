package com.dahuzhou.scripteddriver.command;

import com.dahuzhou.scripteddriver.driver.DriverManager;
import com.dahuzhou.scripteddriver.network.RoutePreviewSender;
import com.dahuzhou.scripteddriver.world.RouteState;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.command.argument.IdentifierArgumentType;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.registry.Registries;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import static net.minecraft.server.command.CommandManager.argument;
import static net.minecraft.server.command.CommandManager.literal;

public final class ScriptedDriverCommands {
	private static final Identifier DEFAULT_ENTITY = new Identifier("minecraft", "boat");
	private static final SimpleCommandExceptionType UNKNOWN_ROUTE = new SimpleCommandExceptionType(
			Text.literal("未知线路"));
	private static final SimpleCommandExceptionType EMPTY_ROUTE = new SimpleCommandExceptionType(
			Text.literal("该线路没有路径点"));
	private static final SimpleCommandExceptionType UNKNOWN_ENTITY = new SimpleCommandExceptionType(
			Text.literal("未知实体类型"));
	private static final SimpleCommandExceptionType SPAWN_FAILED = new SimpleCommandExceptionType(
			Text.literal("无法生成实体"));

	private ScriptedDriverCommands() {
	}

	public static void register() {
		CommandRegistrationCallback.EVENT.register(ScriptedDriverCommands::registerNodes);
	}

	private static void registerNodes(CommandDispatcher<ServerCommandSource> dispatcher,
			net.minecraft.command.CommandRegistryAccess registryAccess,
			CommandManager.RegistrationEnvironment environment) {
		dispatcher.register(literal("scripteddriver")
				.requires(source -> source.hasPermissionLevel(2))
				.then(literal("route")
						.then(literal("add")
								.then(argument("name", StringArgumentType.string())
										.executes(ctx -> routeAdd(ctx.getSource(), StringArgumentType.getString(ctx, "name")))))
						.then(literal("clear")
								.then(argument("name", StringArgumentType.string())
										.executes(ctx -> routeClear(ctx.getSource(), StringArgumentType.getString(ctx, "name")))))
						.then(literal("delete")
								.then(argument("name", StringArgumentType.string())
										.executes(ctx -> routeDelete(ctx.getSource(), StringArgumentType.getString(ctx, "name")))))
						.then(literal("list")
								.executes(ctx -> routeList(ctx.getSource())))
						.then(literal("loop")
								.then(argument("name", StringArgumentType.string())
										.then(argument("value", BoolArgumentType.bool())
												.executes(ctx -> routeLoop(ctx.getSource(),
														StringArgumentType.getString(ctx, "name"),
														BoolArgumentType.getBool(ctx, "value"))))))
						.then(literal("nogravity")
								.then(argument("name", StringArgumentType.string())
										.then(argument("value", BoolArgumentType.bool())
												.executes(ctx -> routeNoGravity(ctx.getSource(),
														StringArgumentType.getString(ctx, "name"),
														BoolArgumentType.getBool(ctx, "value"))))))
						.then(literal("view")
								.then(argument("name", StringArgumentType.string())
										.executes(ctx -> routeView(ctx.getSource(), StringArgumentType.getString(ctx, "name"))))))
				.then(literal("speed")
						.then(literal("set")
								.then(argument("blocksPerSecond", DoubleArgumentType.doubleArg(0.01, 128.0))
										.executes(ctx -> speedSet(ctx.getSource(),
												DoubleArgumentType.getDouble(ctx, "blocksPerSecond"))))))
				.then(literal("spawn")
						.then(argument("route", StringArgumentType.string())
								.executes(ctx -> spawn(ctx.getSource(),
										StringArgumentType.getString(ctx, "route"),
										DEFAULT_ENTITY))
								.then(argument("entity", IdentifierArgumentType.identifier())
										.executes(ctx -> spawn(ctx.getSource(),
												StringArgumentType.getString(ctx, "route"),
												IdentifierArgumentType.getIdentifier(ctx, "entity")))))));
	}

	private static RouteState routes(ServerCommandSource source) {
		ServerWorld world = source.getWorld();
		return RouteState.get(world);
	}

	private static int routeAdd(ServerCommandSource source, String name) throws CommandSyntaxException {
		Vec3d pos = source.getPosition();
		RouteState state = routes(source);
		state.addPoint(name, pos);
		source.sendFeedback(() -> Text.literal("已向线路 \"" + name + "\" 追加路径点 (" + formatVec(pos) + ")"), true);
		return 1;
	}

	private static int routeClear(ServerCommandSource source, String name) throws CommandSyntaxException {
		RouteState state = routes(source);
		if (!state.routeExists(name)) {
			throw UNKNOWN_ROUTE.create();
		}
		state.clearRoute(name);
		source.sendFeedback(() -> Text.literal("已清空线路 \"" + name + "\" 的路径点"), true);
		return 1;
	}

	private static int routeDelete(ServerCommandSource source, String name) throws CommandSyntaxException {
		RouteState state = routes(source);
		if (!state.routeExists(name)) {
			throw UNKNOWN_ROUTE.create();
		}
		state.deleteRoute(name);
		source.sendFeedback(() -> Text.literal("已删除线路 \"" + name + "\""), true);
		return 1;
	}

	private static int routeList(ServerCommandSource source) {
		RouteState state = routes(source);
		List<String> names = state.listRouteNames().stream().sorted(Comparator.naturalOrder()).toList();
		if (names.isEmpty()) {
			source.sendFeedback(() -> Text.literal("暂无线路"), false);
			return 0;
		}
		source.sendFeedback(() -> Text.literal("线路列表 (" + names.size() + "):"), false);
		for (String n : names) {
			String line = " - " + n + " (" + state.getPointCount(n) + " 点)"
					+ (state.getLoop(n) ? " [循环]" : "")
					+ (state.getNoGravity(n) ? " [无重力]" : "");
			source.sendFeedback(() -> Text.literal(line), false);
		}
		return names.size();
	}

	private static int routeLoop(ServerCommandSource source, String name, boolean loop) {
		RouteState state = routes(source);
		state.setLoop(name, loop);
		source.sendFeedback(() -> Text.literal("线路 \"" + name + "\" 循环：" + loop), true);
		return 1;
	}

	private static int routeNoGravity(ServerCommandSource source, String name, boolean noGravity) {
		RouteState state = routes(source);
		state.setNoGravity(name, noGravity);
		source.sendFeedback(() -> Text.literal("线路 \"" + name + "\" 无重力模式：" + noGravity
				+ "（false 时受重力、仅水平转向，可跨上一格方块）"), true);
		return 1;
	}

	private static int routeView(ServerCommandSource source, String name) throws CommandSyntaxException {
		RouteState state = routes(source);
		if (!state.routeExists(name)) {
			throw UNKNOWN_ROUTE.create();
		}
		List<Vec3d> pts = new ArrayList<>(state.getPoints(name));
		if (pts.isEmpty()) {
			throw EMPTY_ROUTE.create();
		}
		if (source.getEntity() instanceof ServerPlayerEntity player) {
			RoutePreviewSender.send(player, pts);
			source.sendFeedback(() -> Text.literal("已向你的客户端发送线路 \"" + name + "\"（绿色线段预览，约 120 秒内可见）"), true);
		} else {
			source.sendFeedback(() -> Text.literal("线路 \"" + name + "\" 共 " + pts.size()
					+ " 点；绿色预览仅对玩家执行者发送，请在游戏中由玩家运行该命令"), false);
		}
		return pts.size();
	}

	private static int speedSet(ServerCommandSource source, double blocksPerSecond) {
		RouteState state = routes(source);
		state.setDefaultSpeedBlocksPerSecond(blocksPerSecond);
		source.sendFeedback(() -> Text.literal("默认速度已设为 " + blocksPerSecond + " 方块/秒"), true);
		return 1;
	}

	private static int spawn(ServerCommandSource source, String routeName, Identifier entityId)
			throws CommandSyntaxException {
		RouteState state = routes(source);
		if (!state.routeExists(routeName)) {
			throw UNKNOWN_ROUTE.create();
		}
		if (state.getPointCount(routeName) == 0) {
			throw EMPTY_ROUTE.create();
		}
		EntityType<?> type = Registries.ENTITY_TYPE.get(entityId);
		if (type == null) {
			throw UNKNOWN_ENTITY.create();
		}
		ServerWorld world = source.getWorld();
		Entity entity = type.create(world);
		if (entity == null) {
			throw SPAWN_FAILED.create();
		}
		List<Vec3d> pathPoints = state.getPoints(routeName);
		Vec3d p0 = pathPoints.get(0);
		float yaw = source.getRotation().y;
		float pitch = source.getRotation().x;
		if (pathPoints.size() >= 2) {
			Vec3d to = pathPoints.get(1).subtract(p0);
			double hLen = Math.sqrt(to.x * to.x + to.z * to.z);
			if (hLen > 1e-6) {
				yaw = MathHelper.wrapDegrees((float) (MathHelper.atan2(-to.x, to.z) * (180.0 / Math.PI)));
			}
			pitch = 0.0f;
		} else {
			yaw = MathHelper.wrapDegrees(yaw);
		}
		entity.refreshPositionAndAngles(p0.x, p0.y + 0.01, p0.z, yaw, pitch);
		entity.setNoGravity(state.getNoGravity(routeName));
		entity.setInvulnerable(true);
		entity.setVelocity(Vec3d.ZERO);
		if (!world.spawnEntity(entity)) {
			throw SPAWN_FAILED.create();
		}
		// 不用 setAiDisabled：会使 canMoveVoluntarily 为 false，原版 tickMovement 会削弱/打乱脚本速度。
		// 清空行为树与寻路即可去掉乱走、乱转头，且不影响 Velocity / travel。
		if (entity instanceof MobEntity mob) {
			mob.clearGoalsAndTasks();
			mob.setTarget(null);
			mob.getNavigation().stop();
		}
		double speed = state.getDefaultSpeedBlocksPerSecond();
		DriverManager.get().start(world, entity, routeName, speed);
		// 立即对齐速度与 boatYaw，避免首帧到首次 END_WORLD_TICK 之间朝向与插值目标不一致（船尤其明显）
		DriverManager.get().applySteering(entity);
		source.sendFeedback(() -> Text.literal("已生成 " + entityId + " 并沿线路 \"" + routeName + "\" 行驶（速度 "
				+ speed + " 方块/秒）"), true);
		return 1;
	}

	private static String formatVec(Vec3d v) {
		return String.format("%.2f, %.2f, %.2f", v.x, v.y, v.z);
	}
}
