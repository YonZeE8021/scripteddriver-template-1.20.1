package com.dahuzhou.scripteddriver.command;

import com.dahuzhou.scripteddriver.ScriptedDriver;
import com.dahuzhou.scripteddriver.ScriptedDriverRuntime;
import com.dahuzhou.scripteddriver.compat.NiftyCartsCompat;
import com.dahuzhou.scripteddriver.driver.DriverManager;
import com.dahuzhou.scripteddriver.driver.DriverSession;
import com.dahuzhou.scripteddriver.driver.DriverSessionRegistry;
import com.dahuzhou.scripteddriver.driver.DriverSessionRegistry.NearestDriverLookup;
import com.dahuzhou.scripteddriver.entity.ScriptedDriverGroupHelper;
import com.dahuzhou.scripteddriver.fakeplayer.ScriptedDriverFakePlayer;
import com.dahuzhou.scripteddriver.network.RoutePreviewPackets;
import com.dahuzhou.scripteddriver.network.RoutePreviewWatchers;
import com.dahuzhou.scripteddriver.network.ScriptedDriverPlayNetworking;
import com.dahuzhou.scripteddriver.world.RouteState;
import com.dahuzhou.scripteddriver.world.RouteState.NearestWaypointResult;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.command.argument.IdentifierArgumentType;
import net.minecraft.command.argument.UuidArgumentType;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.registry.Registries;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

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
	private static final SimpleCommandExceptionType NOT_RIDEABLE = new SimpleCommandExceptionType(
			Text.literal("无法在该载具上挂载假玩家（实体不可被乘坐、拒绝乘客或已满座等）"));
	private static final SimpleCommandExceptionType FAKE_PLAYER_CONNECT_FAILED = new SimpleCommandExceptionType(
			Text.literal("假玩家接入失败（常见于其它模组在玩家加入时抛错）。完整堆栈已写入服务端日志，请搜索 scripteddriver 或 Exception"));
	private static final SimpleCommandExceptionType NIFTY_WOOD_APPLY_FAILED = new SimpleCommandExceptionType(
			Text.literal("车厢木种无法应用（Nifty 版本或 API 不匹配）。详情请查服务端日志"));
	private static final SimpleCommandExceptionType INDEX_OUT_OF_RANGE = new SimpleCommandExceptionType(
			Text.literal("路径点序号超出范围（须为有效正整数）"));
	private static final SimpleCommandExceptionType ROUTE_NAME_EXISTS = new SimpleCommandExceptionType(
			Text.literal("目标线路名已存在"));
	private static final SimpleCommandExceptionType NOTHING_TO_POP = new SimpleCommandExceptionType(
			Text.literal("该线路没有可删除的路径点"));
	private static final SimpleCommandExceptionType SAME_ROUTE_NAME = new SimpleCommandExceptionType(
			Text.literal("新旧线路名不能相同"));
	private static final SimpleCommandExceptionType NIFTY_UNAVAILABLE = new SimpleCommandExceptionType(
			Text.literal("需要安装 Nifty Carts（niftycarts），且版本须与本模组兼容"));
	private static final SimpleCommandExceptionType NOT_NIFTY_DRAWN_CART = new SimpleCommandExceptionType(
			Text.literal("该实体类型不是 Nifty Carts 可牵引车厢（须为 wagon、animal_cart、supply_cart 等对应实体）"));
	private static final SimpleCommandExceptionType INVALID_NIFTY_WOOD = new SimpleCommandExceptionType(
			Text.literal("无效的木种（如 oak、dark_oak、birch）"));
	private static final SimpleCommandExceptionType NIFTY_ATTACH_FAILED = new SimpleCommandExceptionType(
			Text.literal("车厢无法挂接到牵引实体（请确认马已驯服且可装鞍，或检查 Nifty pullEntities 配置）"));
	private static final SimpleCommandExceptionType UNKNOWN_DRIVER = new SimpleCommandExceptionType(
			Text.literal("无效的司机编号（未找到对应实体组）"));
	private static final SimpleCommandExceptionType DRIVER_ALREADY_RUNNING = new SimpleCommandExceptionType(
			Text.literal("该司机已在运行中"));
	private static final SimpleCommandExceptionType DRIVER_NOT_RUNNING = new SimpleCommandExceptionType(
			Text.literal("该司机当前未在运行"));
	private static final SimpleCommandExceptionType DRIVER_PULLER_MISSING = new SimpleCommandExceptionType(
			Text.literal("牵引实体已不存在或已死亡"));
	private static final SimpleCommandExceptionType DRIVER_WRONG_WORLD = new SimpleCommandExceptionType(
			Text.literal("该司机组注册在另一维度，请在对应世界执行命令"));
	/** 与 {@link #routeInfo} 单次展示的最大点数 */
	private static final int ROUTE_INFO_MAX_POINTS = 15;
	/** Nifty 车厢生成在路径朝向的反方向偏移（方块）。 */
	private static final double NIFTY_CART_SPAWN_BACK_BLOCKS = 2.5;
	/**
	 * 假玩家 {@link GameProfile} 名须 ≤16 字符（{@code PlayerListS2CPacket} 协议限制）；勿用 MOD_ID + "_skin"（会超长）。
	 */
	private static final String FAKE_PASSENGER_PROFILE_NAME = "Driver";

	private ScriptedDriverCommands() {
	}

	private static GameProfile buildFakePassengerProfile(UUID skinSourceUuid, MinecraftServer server) {
		GameProfile lookup = new GameProfile(skinSourceUuid, "_");
		try {
			server.getSessionService().fillProfileProperties(lookup, false);
		} catch (RuntimeException e) {
			ScriptedDriver.LOGGER.warn("fillProfileProperties failed for skin source UUID {}, spawning fake player without copied textures",
					skinSourceUuid, e);
		}
		GameProfile result = new GameProfile(UUID.randomUUID(), FAKE_PASSENGER_PROFILE_NAME);
		for (Property p : lookup.getProperties().get("textures")) {
			result.getProperties().put("textures", p);
		}
		return result;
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
										.executes(ctx -> routeView(ctx.getSource(), StringArgumentType.getString(ctx, "name")))))
						.then(literal("nearest")
								.then(argument("name", StringArgumentType.string())
										.executes(ctx -> routeNearest(ctx.getSource(), StringArgumentType.getString(ctx, "name")))))
						.then(literal("pop")
								.then(argument("name", StringArgumentType.string())
										.executes(ctx -> routePop(ctx.getSource(), StringArgumentType.getString(ctx, "name")))))
						.then(literal("delpoint")
								.then(argument("name", StringArgumentType.string())
										.then(argument("index", IntegerArgumentType.integer(1))
												.executes(ctx -> routeDelpoint(ctx.getSource(),
														StringArgumentType.getString(ctx, "name"),
														IntegerArgumentType.getInteger(ctx, "index"))))))
						.then(literal("insert")
								.then(argument("name", StringArgumentType.string())
										.then(argument("index", IntegerArgumentType.integer(1))
												.executes(ctx -> routeInsert(ctx.getSource(),
														StringArgumentType.getString(ctx, "name"),
														IntegerArgumentType.getInteger(ctx, "index"))))))
						.then(literal("move")
								.then(argument("name", StringArgumentType.string())
										.then(argument("index", IntegerArgumentType.integer(1))
												.executes(ctx -> routeMove(ctx.getSource(),
														StringArgumentType.getString(ctx, "name"),
														IntegerArgumentType.getInteger(ctx, "index"))))))
						.then(literal("copy")
								.then(argument("from", StringArgumentType.string())
										.then(argument("to", StringArgumentType.string())
												.executes(ctx -> routeCopy(ctx.getSource(),
														StringArgumentType.getString(ctx, "from"),
														StringArgumentType.getString(ctx, "to"))))))
						.then(literal("rename")
								.then(argument("old", StringArgumentType.string())
										.then(argument("new", StringArgumentType.string())
												.executes(ctx -> routeRename(ctx.getSource(),
														StringArgumentType.getString(ctx, "old"),
														StringArgumentType.getString(ctx, "new"))))))
						.then(literal("reverse")
								.then(argument("name", StringArgumentType.string())
										.executes(ctx -> routeReverse(ctx.getSource(), StringArgumentType.getString(ctx, "name")))))
						.then(literal("info")
								.then(argument("name", StringArgumentType.string())
										.executes(ctx -> routeInfo(ctx.getSource(), StringArgumentType.getString(ctx, "name"))))))
				.then(literal("speed")
						.then(literal("set")
								.then(argument("blocksPerSecond", DoubleArgumentType.doubleArg(0.01, 128.0))
										.executes(ctx -> speedSetGlobal(ctx.getSource(),
												DoubleArgumentType.getDouble(ctx, "blocksPerSecond"))))
								.then(argument("route", StringArgumentType.string())
										.then(argument("blocksPerSecond", DoubleArgumentType.doubleArg(0.01, 128.0))
												.executes(ctx -> speedSetRoute(ctx.getSource(),
														StringArgumentType.getString(ctx, "route"),
														DoubleArgumentType.getDouble(ctx, "blocksPerSecond"))))))
						.then(literal("clear")
								.then(argument("route", StringArgumentType.string())
										.executes(ctx -> speedClearRoute(ctx.getSource(),
												StringArgumentType.getString(ctx, "route"))))))
				.then(literal("spawn")
						.then(argument("route", StringArgumentType.string())
								.executes(ctx -> spawn(ctx.getSource(),
										StringArgumentType.getString(ctx, "route"),
										DEFAULT_ENTITY,
										null,
										null,
										null))
								.then(argument("entity", IdentifierArgumentType.identifier())
										.executes(ctx -> spawn(ctx.getSource(),
												StringArgumentType.getString(ctx, "route"),
												IdentifierArgumentType.getIdentifier(ctx, "entity"),
												null,
												null,
												null))
										.then(argument("playerUUID", UuidArgumentType.uuid())
												.executes(ctx -> spawn(ctx.getSource(),
														StringArgumentType.getString(ctx, "route"),
														IdentifierArgumentType.getIdentifier(ctx, "entity"),
														UuidArgumentType.getUuid(ctx, "playerUUID"),
														null,
														null))
												.then(argument("cart", IdentifierArgumentType.identifier())
														.executes(ctx -> spawn(ctx.getSource(),
																StringArgumentType.getString(ctx, "route"),
																IdentifierArgumentType.getIdentifier(ctx, "entity"),
																UuidArgumentType.getUuid(ctx, "playerUUID"),
																IdentifierArgumentType.getIdentifier(ctx, "cart"),
																null))
														.then(argument("wood", StringArgumentType.word())
																.executes(ctx -> spawn(ctx.getSource(),
																		StringArgumentType.getString(ctx, "route"),
																		IdentifierArgumentType.getIdentifier(ctx, "entity"),
																		UuidArgumentType.getUuid(ctx, "playerUUID"),
																		IdentifierArgumentType.getIdentifier(ctx, "cart"),
																		StringArgumentType.getString(ctx, "wood"))))))
										.then(argument("cart", IdentifierArgumentType.identifier())
												.executes(ctx -> spawn(ctx.getSource(),
														StringArgumentType.getString(ctx, "route"),
														IdentifierArgumentType.getIdentifier(ctx, "entity"),
														null,
														IdentifierArgumentType.getIdentifier(ctx, "cart"),
														null))
												.then(argument("wood", StringArgumentType.word())
														.executes(ctx -> spawn(ctx.getSource(),
																StringArgumentType.getString(ctx, "route"),
																IdentifierArgumentType.getIdentifier(ctx, "entity"),
																null,
																IdentifierArgumentType.getIdentifier(ctx, "cart"),
																StringArgumentType.getString(ctx, "wood"))))))))
				.then(literal("start")
						.then(argument("driverId", IntegerArgumentType.integer(0, 9999))
								.executes(ctx -> driverStart(ctx.getSource(),
										IntegerArgumentType.getInteger(ctx, "driverId")))))
				.then(literal("stop")
						.then(argument("driverId", IntegerArgumentType.integer(0, 9999))
								.executes(ctx -> driverStop(ctx.getSource(),
										IntegerArgumentType.getInteger(ctx, "driverId")))))
				.then(literal("remove")
						.then(argument("driverId", IntegerArgumentType.integer(0, 9999))
								.executes(ctx -> driverRemove(ctx.getSource(),
										IntegerArgumentType.getInteger(ctx, "driverId")))))
				.then(literal("nearestdriver")
						.executes(ctx -> driverNearest(ctx.getSource()))));
	}

	private static RouteState routes(ServerCommandSource source) {
		ServerWorld world = source.getWorld();
		return RouteState.get(world);
	}

	private static void notifyRoutePreviewIfNeeded(ServerCommandSource source, String routeName) {
		MinecraftServer server = source.getServer();
		if (server != null) {
			RoutePreviewWatchers.onRouteDataChanged(server, routeName);
		}
	}

	private static int routeAdd(ServerCommandSource source, String name) throws CommandSyntaxException {
		Vec3d pos = source.getPosition();
		RouteState state = routes(source);
		state.addPoint(name, pos);
		notifyRoutePreviewIfNeeded(source, name);
		source.sendFeedback(() -> Text.literal("已向线路 \"" + name + "\" 追加路径点 (" + formatVec(pos) + ")"), true);
		return 1;
	}

	private static int routeClear(ServerCommandSource source, String name) throws CommandSyntaxException {
		RouteState state = routes(source);
		if (!state.routeExists(name)) {
			throw UNKNOWN_ROUTE.create();
		}
		state.clearRoute(name);
		notifyRoutePreviewIfNeeded(source, name);
		source.sendFeedback(() -> Text.literal("已清空线路 \"" + name + "\" 的路径点"), true);
		return 1;
	}

	private static int routeDelete(ServerCommandSource source, String name) throws CommandSyntaxException {
		RouteState state = routes(source);
		if (!state.routeExists(name)) {
			throw UNKNOWN_ROUTE.create();
		}
		state.deleteRoute(name);
		notifyRoutePreviewIfNeeded(source, name);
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
					+ (state.getNoGravity(n) ? " [无重力]" : "")
					+ "；速度 " + state.getSpeedBlocksPerSecondForRoute(n) + " 格/秒"
					+ (state.hasRouteSpeedOverride(n) ? " [专属]" : "");
			source.sendFeedback(() -> Text.literal(line), false);
		}
		return names.size();
	}

	private static int routeLoop(ServerCommandSource source, String name, boolean loop) {
		RouteState state = routes(source);
		state.setLoop(name, loop);
		notifyRoutePreviewIfNeeded(source, name);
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

	private static int routePop(ServerCommandSource source, String name) throws CommandSyntaxException {
		RouteState state = routes(source);
		if (!state.routeExists(name)) {
			throw UNKNOWN_ROUTE.create();
		}
		if (state.getPointCount(name) == 0) {
			throw NOTHING_TO_POP.create();
		}
		state.removeLastPoint(name);
		notifyRoutePreviewIfNeeded(source, name);
		source.sendFeedback(() -> Text.literal("已删除线路 \"" + name + "\" 的最后一个路径点"), true);
		return 1;
	}

	private static int routeDelpoint(ServerCommandSource source, String name, int index) throws CommandSyntaxException {
		RouteState state = routes(source);
		if (!state.routeExists(name)) {
			throw UNKNOWN_ROUTE.create();
		}
		if (!state.isValidPointIndex1Based(name, index)) {
			throw INDEX_OUT_OF_RANGE.create();
		}
		state.removePointAt1Based(name, index);
		notifyRoutePreviewIfNeeded(source, name);
		source.sendFeedback(() -> Text.literal("已删除线路 \"" + name + "\" 的第 " + index + " 个路径点"), true);
		return 1;
	}

	private static int routeInsert(ServerCommandSource source, String name, int index) throws CommandSyntaxException {
		RouteState state = routes(source);
		if (!state.isValidInsertIndex1Based(name, index)) {
			throw INDEX_OUT_OF_RANGE.create();
		}
		Vec3d pos = source.getPosition();
		state.insertPointAt1Based(name, index, pos);
		notifyRoutePreviewIfNeeded(source, name);
		source.sendFeedback(() -> Text.literal("已在线路 \"" + name + "\" 的第 " + index + " 位插入路径点 ("
				+ formatVec(pos) + ")"), true);
		return 1;
	}

	private static int routeMove(ServerCommandSource source, String name, int index) throws CommandSyntaxException {
		RouteState state = routes(source);
		if (!state.routeExists(name)) {
			throw UNKNOWN_ROUTE.create();
		}
		if (!state.isValidPointIndex1Based(name, index)) {
			throw INDEX_OUT_OF_RANGE.create();
		}
		Vec3d pos = source.getPosition();
		state.setPointAt1Based(name, index, pos);
		notifyRoutePreviewIfNeeded(source, name);
		source.sendFeedback(() -> Text.literal("已将线路 \"" + name + "\" 的第 " + index + " 个点移到 ("
				+ formatVec(pos) + ")"), true);
		return 1;
	}

	private static int routeCopy(ServerCommandSource source, String from, String to) throws CommandSyntaxException {
		RouteState state = routes(source);
		if (!state.routeExists(from)) {
			throw UNKNOWN_ROUTE.create();
		}
		state.copyRoute(from, to);
		notifyRoutePreviewIfNeeded(source, to);
		source.sendFeedback(() -> Text.literal("已复制线路 \"" + from + "\" → \"" + to + "\"（点列、循环、无重力、速度）"), true);
		return 1;
	}

	private static int routeRename(ServerCommandSource source, String oldName, String newName)
			throws CommandSyntaxException {
		if (oldName.equals(newName)) {
			throw SAME_ROUTE_NAME.create();
		}
		RouteState state = routes(source);
		if (!state.routeExists(oldName)) {
			throw UNKNOWN_ROUTE.create();
		}
		if (state.routeExists(newName)) {
			throw ROUTE_NAME_EXISTS.create();
		}
		state.renameRoute(oldName, newName);
		MinecraftServer server = source.getServer();
		if (server != null) {
			RoutePreviewWatchers.onRouteRenamed(server, oldName, newName);
		}
		source.sendFeedback(() -> Text.literal("已将线路 \"" + oldName + "\" 重命名为 \"" + newName + "\""), true);
		return 1;
	}

	private static int routeReverse(ServerCommandSource source, String name) throws CommandSyntaxException {
		RouteState state = routes(source);
		if (!state.routeExists(name)) {
			throw UNKNOWN_ROUTE.create();
		}
		if (state.getPointCount(name) == 0) {
			throw EMPTY_ROUTE.create();
		}
		state.reversePoints(name);
		notifyRoutePreviewIfNeeded(source, name);
		source.sendFeedback(() -> Text.literal("已倒序线路 \"" + name + "\" 的路径点"), true);
		return 1;
	}

	private static int routeInfo(ServerCommandSource source, String name) throws CommandSyntaxException {
		RouteState state = routes(source);
		if (!state.routeExists(name)) {
			throw UNKNOWN_ROUTE.create();
		}
		int n = state.getPointCount(name);
		source.sendFeedback(() -> Text.literal("线路 \"" + name + "\"：" + n + " 点；循环=" + state.getLoop(name)
				+ "；无重力=" + state.getNoGravity(name)
				+ "；速度=" + state.getSpeedBlocksPerSecondForRoute(name) + " 方块/秒"
				+ (state.hasRouteSpeedOverride(name) ? "（专属）" : "（全局默认）")), false);
		if (n == 0) {
			return 0;
		}
		List<Vec3d> pts = state.getPoints(name);
		int show = Math.min(n, ROUTE_INFO_MAX_POINTS);
		for (int i = 0; i < show; i++) {
			int idx = i + 1;
			Vec3d p = pts.get(i);
			String line = "  #" + idx + " " + formatVec(p);
			source.sendFeedback(() -> Text.literal(line), false);
		}
		if (n > ROUTE_INFO_MAX_POINTS) {
			source.sendFeedback(() -> Text.literal(
					"（共 " + n + " 点，仅显示前 " + ROUTE_INFO_MAX_POINTS + " 个）"), false);
		}
		return n;
	}

	private static int routeNearest(ServerCommandSource source, String name) throws CommandSyntaxException {
		RouteState state = routes(source);
		if (!state.routeExists(name)) {
			throw UNKNOWN_ROUTE.create();
		}
		Vec3d pos = source.getPosition();
		NearestWaypointResult hit = state.findNearestWaypoint(name, pos).orElse(null);
		if (hit == null) {
			throw EMPTY_ROUTE.create();
		}
		String msg = String.format("线路 \"%s\"：离你最近的是第 %d 个点（共 %d 个），直线距离约 %.2f 方块，坐标 %s",
				name,
				hit.index1Based(),
				state.getPointCount(name),
				hit.distanceBlocks(),
				formatVec(hit.point()));
		source.sendFeedback(() -> Text.literal(msg), false);
		return hit.index1Based();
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
			if (!ScriptedDriverPlayNetworking.canReceive(player, RoutePreviewPackets.ROUTE_PREVIEW_S2C)) {
				source.sendError(Text.literal("世界内线路预览需要在本机安装 ScriptedDriver 模组（与服务端同版本，含客户端入口）。"));
				return 0;
			}
			boolean nowOn = RoutePreviewWatchers.toggle(player, name, state);
			if (nowOn) {
				source.sendFeedback(() -> Text.literal("已开启线路 \"" + name
						+ "\" 的持续预览（绿线；起点青、终点橙、中间红；再次执行可关闭；编辑会即时刷新）"), true);
			} else {
				source.sendFeedback(() -> Text.literal("已关闭线路 \"" + name + "\" 的预览"), true);
			}
		} else {
			source.sendFeedback(() -> Text.literal("线路 \"" + name + "\" 共 " + pts.size()
					+ " 点；预览仅对玩家执行者生效，请在游戏中由玩家运行该命令"), false);
		}
		return pts.size();
	}

	private static int speedSetGlobal(ServerCommandSource source, double blocksPerSecond) {
		RouteState state = routes(source);
		state.setDefaultSpeedBlocksPerSecond(blocksPerSecond);
		source.sendFeedback(() -> Text.literal("默认速度已设为 " + blocksPerSecond + " 方块/秒"), true);
		return 1;
	}

	private static int speedSetRoute(ServerCommandSource source, String routeName, double blocksPerSecond)
			throws CommandSyntaxException {
		RouteState state = routes(source);
		if (!state.routeExists(routeName)) {
			throw UNKNOWN_ROUTE.create();
		}
		state.setRouteSpeedOverride(routeName, blocksPerSecond);
		double def = state.getDefaultSpeedBlocksPerSecond();
		source.sendFeedback(() -> Text.literal("线路 \"" + routeName + "\" 专属速度已设为 " + blocksPerSecond
				+ " 方块/秒（全局默认 " + def + " 方块/秒）"), true);
		return 1;
	}

	private static int speedClearRoute(ServerCommandSource source, String routeName) throws CommandSyntaxException {
		RouteState state = routes(source);
		if (!state.routeExists(routeName)) {
			throw UNKNOWN_ROUTE.create();
		}
		if (!state.hasRouteSpeedOverride(routeName)) {
			source.sendFeedback(() -> Text.literal("线路 \"" + routeName + "\" 未设置专属速度，已跟随全局默认 "
					+ state.getDefaultSpeedBlocksPerSecond() + " 方块/秒"), false);
			return 0;
		}
		state.clearRouteSpeedOverride(routeName);
		source.sendFeedback(() -> Text.literal("已清除线路 \"" + routeName + "\" 的专属速度，将使用全局默认 "
				+ state.getDefaultSpeedBlocksPerSecond() + " 方块/秒"), true);
		return 1;
	}

	private static int spawn(ServerCommandSource source, String routeName, Identifier entityId,
			@Nullable UUID skinPlayerUuid, @Nullable Identifier cartId, @Nullable String woodIdRaw)
			throws CommandSyntaxException {
		if (cartId != null) {
			if (!NiftyCartsCompat.isAvailable()) {
				throw NIFTY_UNAVAILABLE.create();
			}
		}
		@Nullable
		String woodId = woodIdRaw == null ? null : woodIdRaw.toLowerCase(Locale.ROOT);
		if (woodId != null && !NiftyCartsCompat.isValidWoodId(woodId)) {
			throw INVALID_NIFTY_WOOD.create();
		}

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
		EntityType<?> cartType = cartId == null ? null : Registries.ENTITY_TYPE.get(cartId);
		if (cartId != null && cartType == null) {
			throw UNKNOWN_ENTITY.create();
		}

		ServerWorld world = source.getWorld();
		boolean noGravityRoute = state.getNoGravity(routeName);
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

		Entity entity = type.create(world);
		if (entity == null) {
			throw SPAWN_FAILED.create();
		}
		entity.refreshPositionAndAngles(p0.x, p0.y + 0.01, p0.z, yaw, pitch);
		entity.setNoGravity(noGravityRoute);
		entity.setInvulnerable(true);
		entity.setVelocity(Vec3d.ZERO);
		if (!world.spawnEntity(entity)) {
			throw SPAWN_FAILED.create();
		}
		@Nullable
		ScriptedDriverFakePlayer fakePlayer = null;
		if (skinPlayerUuid != null) {
			MinecraftServer server = world.getServer();
			if (server == null) {
				entity.discard();
				throw SPAWN_FAILED.create();
			}
			try {
				GameProfile passengerProfile = buildFakePassengerProfile(skinPlayerUuid, server);
				fakePlayer = ScriptedDriverFakePlayer.joinWorldAndMount(world, entity, passengerProfile);
				if (fakePlayer == null) {
					entity.discard();
					throw NOT_RIDEABLE.create();
				}
			} catch (CommandSyntaxException e) {
				throw e;
			} catch (Throwable t) {
				if (!entity.isRemoved()) {
					entity.discard();
				}
				ScriptedDriver.LOGGER.error("spawn: fake player setup failed (route={}, pullerType={}, skinSourceUuid={})",
						routeName, entityId, skinPlayerUuid, t);
				throw FAKE_PLAYER_CONNECT_FAILED.create();
			}
		}
		// 不用 setAiDisabled：会使 canMoveVoluntarily 为 false，原版 tickMovement 会削弱/打乱脚本速度。
		// 清空行为树与寻路即可去掉乱走、乱转头，且不影响 Velocity / travel。
		if (entity instanceof MobEntity mob) {
			mob.clearGoalsAndTasks();
			mob.setTarget(null);
			mob.getNavigation().stop();
		}

		@Nullable
		Entity cartEntity = null;
		if (cartType != null) {
			cartEntity = cartType.create(world);
			if (cartEntity == null) {
				entity.discard();
				throw SPAWN_FAILED.create();
			}
			if (!NiftyCartsCompat.isAbstractDrawnCart(cartEntity)) {
				cartEntity.discard();
				entity.discard();
				throw NOT_NIFTY_DRAWN_CART.create();
			}
			Vec3d back = Vec3d.fromPolar(0.0f, yaw).multiply(-NIFTY_CART_SPAWN_BACK_BLOCKS);
			Vec3d cartPos = p0.add(back);
			cartEntity.refreshPositionAndAngles(cartPos.x, cartPos.y + 0.01, cartPos.z, yaw, 0.0f);
			cartEntity.setNoGravity(noGravityRoute);
			cartEntity.setInvulnerable(true);
			cartEntity.setVelocity(Vec3d.ZERO);
			if (!world.spawnEntity(cartEntity)) {
				cartEntity.discard();
				entity.discard();
				throw SPAWN_FAILED.create();
			}
			if (woodId != null) {
				try {
					NiftyCartsCompat.applyWoodType(cartEntity, woodId);
				} catch (Exception e) {
					ScriptedDriver.LOGGER.error("spawn: Nifty applyWoodType failed (route={}, woodId={})", routeName, woodId, e);
					cartEntity.discard();
					entity.discard();
					throw NIFTY_WOOD_APPLY_FAILED.create();
				}
			}
			NiftyCartsCompat.preparePullerIfNeeded(entity);
			try {
				NiftyCartsCompat.ensurePulling(cartEntity, entity);
			} catch (Exception e) {
				ScriptedDriver.LOGGER.error("spawn: Nifty ensurePulling failed (route={})", routeName, e);
				cartEntity.discard();
				entity.discard();
				throw NIFTY_ATTACH_FAILED.create();
			}
			if (NiftyCartsCompat.getPulling(cartEntity) != entity) {
				cartEntity.discard();
				entity.discard();
				throw NIFTY_ATTACH_FAILED.create();
			}
		}

		double speed = state.getSpeedBlocksPerSecondForRoute(routeName);
		float pullerStepBefore = entity.getStepHeight();
		DriverSession newSession = DriverSessionRegistry.get().registerNewSession(
				world,
				entity.getUuid(),
				cartEntity != null ? cartEntity.getUuid() : null,
				fakePlayer != null ? fakePlayer.getUuid() : null,
				routeName,
				speed,
				pullerStepBefore);
		ScriptedDriverGroupHelper.attachGroup(entity, cartEntity, fakePlayer, ScriptedDriverRuntime.getSessionToken());

		final String driverId = newSession.driverId();
		final String cartSuffix = cartEntity == null ? ""
				: "，车厢 " + cartId + (woodId != null ? "（木种 " + woodId + "）" : "（默认 oak）")
						+ " 已与牵引实体挂钩（车厢未锁定，可乘坐；脱钩后脚本会尝试拉回）";
		source.sendFeedback(() -> Text.literal("已生成 " + entityId + "，线路 \"" + routeName + "\"，司机编号 "
				+ driverId + "（速度 " + speed + " 方块/秒）。使用 /scripteddriver start " + driverId + " 开始行驶"
				+ (skinPlayerUuid != null ? "；已挂载假玩家" : "")
				+ cartSuffix), true);
		return 1;
	}

	private static int driverStart(ServerCommandSource source, int driverIdNum) throws CommandSyntaxException {
		String id = String.format("%04d", driverIdNum);
		DriverSession session = DriverSessionRegistry.get().getByDriverId(id);
		if (session == null) {
			throw UNKNOWN_DRIVER.create();
		}
		ServerWorld world = source.getWorld();
		if (!session.worldKey().equals(world.getRegistryKey())) {
			throw DRIVER_WRONG_WORLD.create();
		}
		Entity puller = world.getEntity(session.pullerUuid());
		if (puller == null || !puller.isAlive()) {
			throw DRIVER_PULLER_MISSING.create();
		}
		if (DriverManager.get().isDriven(puller)) {
			throw DRIVER_ALREADY_RUNNING.create();
		}
		if (!DriverManager.get().startDrivingFromSession(world, session)) {
			throw DRIVER_PULLER_MISSING.create();
		}
		session.clearProximityStopWatcherUuid();
		DriverManager.get().applySteering(puller);
		source.sendFeedback(() -> Text.literal("司机 " + id + " 已开始沿线路 \"" + session.routeName() + "\" 行驶"), true);
		return 1;
	}

	private static int driverStop(ServerCommandSource source, int driverIdNum) throws CommandSyntaxException {
		String id = String.format("%04d", driverIdNum);
		DriverSession session = DriverSessionRegistry.get().getByDriverId(id);
		if (session == null) {
			throw UNKNOWN_DRIVER.create();
		}
		ServerWorld world = source.getWorld();
		if (!session.worldKey().equals(world.getRegistryKey())) {
			throw DRIVER_WRONG_WORLD.create();
		}
		if (!DriverManager.get().pauseDrivingFromSession(world, session)) {
			throw DRIVER_NOT_RUNNING.create();
		}
		source.sendFeedback(() -> Text.literal("司机 " + id + " 已暂停；可再次使用 /scripteddriver start " + id + " 继续"), true);
		return 1;
	}

	private static int driverNearest(ServerCommandSource source) {
		ServerWorld world = source.getWorld();
		Vec3d pos = source.getPosition();
		DriverSessionRegistry reg = DriverSessionRegistry.get();
		if (!reg.hasAnySessionInWorld(world.getRegistryKey())) {
			source.sendFeedback(() -> Text.literal("当前维度没有已登记的脚本司机组"), false);
			return 0;
		}
		NearestDriverLookup hit = reg.findNearestLoadedGroup(world, pos);
		if (hit == null) {
			source.sendFeedback(() -> Text.literal(
					"当前维度有司机组，但附近没有已加载的实体；请靠近牵引体、车厢或假人后再执行本命令"), false);
			return 0;
		}
		DriverSession s = hit.session();
		String msg = String.format("离你最近的司机编号为 %s（线路 \"%s\"），到组内最近已加载实体约 %.2f 方块",
				s.driverId(),
				s.routeName(),
				hit.distanceBlocks());
		source.sendFeedback(() -> Text.literal(msg), false);
		return 1;
	}

	private static int driverRemove(ServerCommandSource source, int driverIdNum) throws CommandSyntaxException {
		String id = String.format("%04d", driverIdNum);
		DriverSession session = DriverSessionRegistry.get().getByDriverId(id);
		if (session == null) {
			throw UNKNOWN_DRIVER.create();
		}
		ServerWorld world = source.getWorld();
		if (!session.worldKey().equals(world.getRegistryKey())) {
			throw DRIVER_WRONG_WORLD.create();
		}
		DriverSessionRegistry.get().discardGroupEntities(world, session);
		source.sendFeedback(() -> Text.literal("已删除司机 " + id + " 对应的实体组"), true);
		return 1;
	}

	private static String formatVec(Vec3d v) {
		return String.format("%.2f, %.2f, %.2f", v.x, v.y, v.z);
	}
}
