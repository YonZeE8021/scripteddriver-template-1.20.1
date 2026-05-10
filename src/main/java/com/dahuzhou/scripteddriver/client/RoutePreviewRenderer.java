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
	private static final int NODE_CIRCLE_SEGMENTS = 20;
	private static final double NODE_RADIUS = 0.14;
	private static final float LINE_R = 0.15f;
	private static final float LINE_G = 0.95f;
	private static final float LINE_B = 0.22f;
	/** 起点节点 */
	private static final float START_R = 0.20f;
	private static final float START_G = 0.85f;
	private static final float START_B = 1.00f;
	/** 终点节点 */
	private static final float END_R = 1.00f;
	private static final float END_G = 0.52f;
	private static final float END_B = 0.12f;
	/** 中间节点 */
	private static final float MID_R = 0.98f;
	private static final float MID_G = 0.12f;
	private static final float MID_B = 0.10f;
	private static final float ALPHA = 1.0f;

	private RoutePreviewRenderer() {
	}

	public static void register() {
		// 与方块描边、DebugRenderer 共用 getLines() 缓冲，并在 WorldRenderer 正常的 draw(getLines()) 阶段提交。
		// 若使用 LAST，线条会在本轮已 draw(getLines()) 之后才写入，只能走 drawCurrentLayer()，易出现颜色/状态异常。
		WorldRenderEvents.BEFORE_DEBUG_RENDER.register(RoutePreviewRenderer::render);
	}

	private static void render(WorldRenderContext context) {
		List<Vec3d> pts = RoutePreviewState.getPointsIfPreviewActive();
		if (pts.isEmpty()) {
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
		int nPts = pts.size();
		for (int i = 0; i < nPts; i++) {
			Vec3d p = pts.get(i);
			double y = p.y + 0.06;
			float r;
			float g;
			float b;
			if (nPts == 1) {
				r = START_R;
				g = START_G;
				b = START_B;
			} else if (i == 0) {
				r = START_R;
				g = START_G;
				b = START_B;
			} else if (i == nPts - 1) {
				r = END_R;
				g = END_G;
				b = END_B;
			} else {
				r = MID_R;
				g = MID_G;
				b = MID_B;
			}
			emitNodeDot(lines, entry, matrix, p.x, y, p.z, r, g, b);
		}
		if (pts.size() >= 2) {
			for (int i = 0; i < pts.size() - 1; i++) {
				Vec3d p0 = pts.get(i);
				Vec3d p1 = pts.get(i + 1);
				float x1 = (float) p0.x;
				float y1 = (float) (p0.y + 0.06);
				float z1 = (float) p0.z;
				float x2 = (float) p1.x;
				float y2 = (float) (p1.y + 0.06);
				float z2 = (float) p1.z;
				emitLine(lines, entry, matrix, x1, y1, z1, x2, y2, z2, LINE_R, LINE_G, LINE_B, ALPHA);
			}
			if (RoutePreviewState.isPreviewLoopClosed()) {
				Vec3d p0 = pts.get(pts.size() - 1);
				Vec3d p1 = pts.get(0);
				emitLine(lines, entry, matrix,
						(float) p0.x, (float) (p0.y + 0.06), (float) p0.z,
						(float) p1.x, (float) (p1.y + 0.06), (float) p1.z,
						LINE_R, LINE_G, LINE_B, ALPHA);
			}
		}
		matrices.pop();
	}

	private static void emitNodeDot(VertexConsumer consumer, MatrixStack.Entry entry, Matrix4f matrix,
			double cx, double cy, double cz, float cr, float cg, float cb) {
		double rad = NODE_RADIUS;
		int n = NODE_CIRCLE_SEGMENTS;
		for (int i = 0; i < n; i++) {
			double t0 = (Math.PI * 2.0) * i / n;
			double t1 = (Math.PI * 2.0) * (i + 1) / n;
			// 水平圆（XZ）
			emitLine(consumer, entry, matrix,
					(float) (cx + rad * Math.cos(t0)), (float) cy, (float) (cz + rad * Math.sin(t0)),
					(float) (cx + rad * Math.cos(t1)), (float) cy, (float) (cz + rad * Math.sin(t1)),
					cr, cg, cb, ALPHA);
			// 竖直圆（XY，z 固定）
			emitLine(consumer, entry, matrix,
					(float) (cx + rad * Math.cos(t0)), (float) (cy + rad * Math.sin(t0)), (float) cz,
					(float) (cx + rad * Math.cos(t1)), (float) (cy + rad * Math.sin(t1)), (float) cz,
					cr, cg, cb, ALPHA);
			// 竖直圆（YZ，x 固定）
			emitLine(consumer, entry, matrix,
					(float) cx, (float) (cy + rad * Math.sin(t0)), (float) (cz + rad * Math.cos(t0)),
					(float) cx, (float) (cy + rad * Math.sin(t1)), (float) (cz + rad * Math.cos(t1)),
					cr, cg, cb, ALPHA);
		}
	}

	private static void emitLine(VertexConsumer consumer, MatrixStack.Entry entry, Matrix4f matrix,
			float x1, float y1, float z1, float x2, float y2, float z2,
			float r, float g, float b, float a) {
		var normalMat = entry.getNormalMatrix();
		consumer.vertex(matrix, x1, y1, z1).color(r, g, b, a).normal(normalMat, 0f, 1f, 0f).next();
		consumer.vertex(matrix, x2, y2, z2).color(r, g, b, a).normal(normalMat, 0f, 1f, 0f).next();
	}
}
