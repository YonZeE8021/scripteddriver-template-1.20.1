package com.dahuzhou.scripteddriver.client;

import net.minecraft.util.math.Vec3d;

import java.util.List;

public final class RoutePreviewState {
	private static List<Vec3d> points = List.of();
	private static long expireAtMs;

	private RoutePreviewState() {
	}

	public static void setRoute(List<Vec3d> pts) {
		points = List.copyOf(pts);
		expireAtMs = System.currentTimeMillis() + 120_000L;
	}

	public static List<Vec3d> getRouteIfActive() {
		if (points.isEmpty() || System.currentTimeMillis() > expireAtMs) {
			return List.of();
		}
		return points;
	}
}
