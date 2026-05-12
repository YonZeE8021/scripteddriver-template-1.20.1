package com.dahuzhou.scripteddriver.compat;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.entity.Entity;
import net.minecraft.entity.passive.AbstractHorseEntity;
import net.minecraft.sound.SoundCategory;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Method;
import java.util.Locale;
import java.util.Set;

/**
 * 运行时对接 Nifty Carts（可选模组）；通过反射避免编译期依赖与映射绑定。
 */
public final class NiftyCartsCompat {
	private static final String MOD_ID = "niftycarts";
	private static final String CLS_DRAWN = "net.jmb19905.niftycarts.entity.AbstractDrawnEntity";
	private static final String CLS_WOOD = "net.jmb19905.niftycarts.NiftyCartsWoodType";

	private static final Set<String> WOOD_IDS = Set.of(
			"oak", "spruce", "dark_oak", "birch", "jungle", "acacia",
			"mangrove", "cherry", "bamboo", "warped", "crimson");

	private static boolean reflectReady;
	@Nullable
	private static Class<?> classAbstractDrawn;
	@Nullable
	private static Method methodSetPulling;
	@Nullable
	private static Method methodGetPulling;
	@Nullable
	private static Method methodSetLocked;
	@Nullable
	private static Method methodSetWoodType;
	@Nullable
	private static Method methodWoodGetFromId;

	static {
		initReflection();
	}

	private NiftyCartsCompat() {
	}

	private static void initReflection() {
		if (!FabricLoader.getInstance().isModLoaded(MOD_ID)) {
			return;
		}
		try {
			classAbstractDrawn = Class.forName(CLS_DRAWN);
			Class<?> woodEnum = Class.forName(CLS_WOOD);
			methodSetPulling = classAbstractDrawn.getMethod("setPulling", Entity.class);
			methodGetPulling = classAbstractDrawn.getMethod("getPulling");
			methodSetLocked = classAbstractDrawn.getMethod("setLocked", boolean.class);
			methodSetWoodType = classAbstractDrawn.getMethod("setWoodType", woodEnum);
			methodWoodGetFromId = woodEnum.getMethod("getFromId", String.class);
			reflectReady = true;
		} catch (ReflectiveOperationException e) {
			reflectReady = false;
			classAbstractDrawn = null;
			methodSetPulling = null;
			methodGetPulling = null;
			methodSetLocked = null;
			methodSetWoodType = null;
			methodWoodGetFromId = null;
		}
	}

	public static boolean isModPresent() {
		return FabricLoader.getInstance().isModLoaded(MOD_ID);
	}

	/** 模组已加载且反射方法就绪。 */
	public static boolean isAvailable() {
		return reflectReady;
	}

	public static boolean isAbstractDrawnCart(@Nullable Entity entity) {
		return entity != null && classAbstractDrawn != null && classAbstractDrawn.isInstance(entity);
	}

	public static boolean isValidWoodId(String woodId) {
		return WOOD_IDS.contains(woodId.toLowerCase(Locale.ROOT));
	}

	public static void applyWoodType(Entity cart, String woodId) throws ReflectiveOperationException {
		if (!reflectReady || methodSetWoodType == null || methodWoodGetFromId == null) {
			throw new IllegalStateException("Nifty Carts API unavailable");
		}
		Object wood = methodWoodGetFromId.invoke(null, woodId.toLowerCase(Locale.ROOT));
		if (wood == null) {
			throw new IllegalStateException("NiftyCartsWoodType.getFromId returned null for: " + woodId);
		}
		methodSetWoodType.invoke(cart, wood);
	}

	/**
	 * 满足 {@code AbstractDrawnEntity#canPull} 对马的常见限制：已驯服且装备马鞍。
	 */
	public static void prepareHorseForPulling(AbstractHorseEntity horse) {
		horse.setBaby(false);
		horse.setTame(true);
		horse.saddle((SoundCategory) null);
	}

	public static void preparePullerIfNeeded(Entity puller) {
		if (puller instanceof AbstractHorseEntity horse) {
			prepareHorseForPulling(horse);
		}
	}

	@Nullable
	public static Entity getPulling(Entity cart) {
		if (!reflectReady || methodGetPulling == null || !isAbstractDrawnCart(cart)) {
			return null;
		}
		try {
			return (Entity) methodGetPulling.invoke(cart);
		} catch (ReflectiveOperationException e) {
			return null;
		}
	}

	public static void ensurePulling(Entity cart, Entity puller) throws ReflectiveOperationException {
		if (!reflectReady || methodSetPulling == null || methodSetLocked == null) {
			throw new IllegalStateException("Nifty Carts API unavailable");
		}
		Entity cur = getPulling(cart);
		if (cur == puller) {
			return;
		}
		methodSetLocked.invoke(cart, false);
		methodSetPulling.invoke(cart, new Object[] { null });
		methodSetPulling.invoke(cart, puller);
		// 不再 setLocked(true)：Nifty 锁定时 interact/interactAt 直接 FAIL，车厢无法乘坐。
	}
}
