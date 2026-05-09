package com.dahuzhou.scripteddriver.client;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

import java.util.List;

public final class RoutePreviewRenderer {
	private RoutePreviewRenderer() {
	}

	public static void register() {
		WorldRenderEvents.LAST.register(RoutePreviewRenderer::render);
	}

	private static void render(WorldRenderContext context) {
		List<Vec3d> pts = RoutePreviewState.getRouteIfActive();
		if (pts.size() < 2) {
			return;
		}
		VertexConsumerProvider consumers = context.consumers();
		if (consumers == null) {
			return;
		}
		MatrixStack matrices = context.matrixStack();
		Vec3d cam = context.camera().getPos();
		matrices.push();
		matrices.translate(-cam.x, -cam.y, -cam.z);
		MatrixStack.Entry entry = matrices.peek();
		Matrix4f matrix = entry.getPositionMatrix();
		VertexConsumer lines = consumers.getBuffer(RenderLayer.getLines());
		float r = 0.15f;
		float g = 0.95f;
		float b = 0.22f;
		float a = 1.0f;
		for (int i = 0; i < pts.size() - 1; i++) {
			Vec3d p0 = pts.get(i);
			Vec3d p1 = pts.get(i + 1);
			float x1 = (float) p0.x;
			float y1 = (float) (p0.y + 0.06);
			float z1 = (float) p0.z;
			float x2 = (float) p1.x;
			float y2 = (float) (p1.y + 0.06);
			float z2 = (float) p1.z;
			emitLine(lines, entry, matrix, x1, y1, z1, x2, y2, z2, r, g, b, a);
		}
		matrices.pop();
	}

	private static void emitLine(VertexConsumer consumer, MatrixStack.Entry entry, Matrix4f matrix,
			float x1, float y1, float z1, float x2, float y2, float z2,
			float r, float g, float b, float a) {
		var normalMat = entry.getNormalMatrix();
		consumer.vertex(matrix, x1, y1, z1).color(r, g, b, a).normal(normalMat, 0f, 1f, 0f).next();
		consumer.vertex(matrix, x2, y2, z2).color(r, g, b, a).normal(normalMat, 0f, 1f, 0f).next();
	}
}
