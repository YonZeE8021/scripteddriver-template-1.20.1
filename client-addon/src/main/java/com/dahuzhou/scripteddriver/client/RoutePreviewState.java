package com.dahuzhou.scripteddriver.client;

import net.minecraft.util.math.Vec3d;

import java.util.List;

public final class RoutePreviewState {
	private static boolean previewActive;
	private static boolean previewLoop;
	private static List<Vec3d> points = List.of();

	private RoutePreviewState() {
	}

	public static void applyServerPreview(boolean active, List<Vec3d> pts, boolean loop) {
		previewActive = active;
		previewLoop = active && loop;
		points = active ? List.copyOf(pts) : List.of();
	}

	public static List<Vec3d> getPointsIfPreviewActive() {
		return previewActive ? points : List.of();
	}

	public static boolean isPreviewLoopClosed() {
		return previewLoop;
	}
}
