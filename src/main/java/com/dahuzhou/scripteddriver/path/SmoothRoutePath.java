package com.dahuzhou.scripteddriver.path;

import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Catmull-Rom 密化折线 + 累计弧长，用于平滑路径跟随与前瞻采样。
 */
public final class SmoothRoutePath {
	/** 全局缓存路径（所有实体共用）— 保持适中密度以平衡性能。 */
	private static final int STEPS_PER_SEGMENT = 14;

	private final List<Vec3d> samples;
	private final double[] cumLen;
	private final double totalLength;
	private final boolean loop;

	private SmoothRoutePath(List<Vec3d> samples, double[] cumLen, double totalLength, boolean loop) {
		this.samples = samples;
		this.cumLen = cumLen;
		this.totalLength = totalLength;
		this.loop = loop;
	}

	public static SmoothRoutePath build(List<Vec3d> control, boolean loop) {
		return build(control, loop, STEPS_PER_SEGMENT);
	}

	public static SmoothRoutePath build(List<Vec3d> control, boolean loop, int stepsPerSegment) {
		if (control.size() < 2) {
			return new SmoothRoutePath(List.of(), new double[0], 0.0, loop);
		}
		int steps = Math.max(2, stepsPerSegment);
		List<Vec3d> dense = new ArrayList<>();
		int segCount = loop ? control.size() : control.size() - 1;
		for (int seg = 0; seg < segCount; seg++) {
			Vec3d p0 = crP0(control, seg, loop);
			Vec3d p1 = crP1(control, seg, loop);
			Vec3d p2 = crP2(control, seg, loop);
			Vec3d p3 = crP3(control, seg, loop);
			for (int k = 0; k < steps; k++) {
				if (seg > 0 && k == 0) {
					continue;
				}
				double t = k / (double) steps;
				dense.add(catmullRom(p0, p1, p2, p3, t));
			}
		}
		if (!loop) {
			Vec3d last = control.get(control.size() - 1);
			Vec3d prev = dense.isEmpty() ? control.get(control.size() - 2) : dense.get(dense.size() - 1);
			if (prev.squaredDistanceTo(last) > 1e-10) {
				dense.add(last);
			}
		} else if (dense.size() >= 2) {
			Vec3d p0 = dense.get(0);
			dense.add(new Vec3d(p0.x, p0.y, p0.z));
		}
		if (dense.size() < 2) {
			return new SmoothRoutePath(List.of(), new double[0], 0.0, loop);
		}
		double[] cum = new double[dense.size()];
		cum[0] = 0.0;
		for (int i = 1; i < dense.size(); i++) {
			cum[i] = cum[i - 1] + dense.get(i).distanceTo(dense.get(i - 1));
		}
		double total = cum[dense.size() - 1];
		return new SmoothRoutePath(List.copyOf(dense), cum, total, loop);
	}

	/**
	 * 船专用：在粗控制点附近取前向窗口，高细分后得到前瞻点（不写回全局路径缓存）。
	 *
	 * @param forwardControlSegments 大致向前覆盖的控制段数量（计划约 6）
	 */
	public static Vec3d boatLookaheadWorldPosition(List<Vec3d> control, boolean loop, Vec3d entityPos,
			double lookAlongBlocks, int forwardControlSegments, int boatStepsPerSegment) {
		if (control.size() < 2 || lookAlongBlocks <= 0.0) {
			return entityPos;
		}
		List<Vec3d> window = extractForwardControlWindow(control, loop, entityPos, forwardControlSegments);
		if (window.size() < 2) {
			return entityPos;
		}
		SmoothRoutePath local = build(window, false, boatStepsPerSegment);
		if (local.isEmpty()) {
			return entityPos;
		}
		double s = local.closestS(entityPos, 0.0);
		double sLook = Math.min(s + lookAlongBlocks, local.totalLength());
		return local.positionAtS(sLook);
	}

	private static List<Vec3d> extractForwardControlWindow(List<Vec3d> cp, boolean loop, Vec3d pos,
			int forwardSegs) {
		int n = cp.size();
		int segCount = loop ? n : n - 1;
		int bestSeg = 0;
		double bestD2 = Double.POSITIVE_INFINITY;
		for (int s = 0; s < segCount; s++) {
			Vec3d a = cp.get(s);
			Vec3d b = loop ? cp.get((s + 1) % n) : cp.get(s + 1);
			double t = closestPointOnSegmentT(pos, a, b);
			Vec3d q = lerp(a, b, t);
			double d2 = pos.squaredDistanceTo(q);
			if (d2 < bestD2) {
				bestD2 = d2;
				bestSeg = s;
			}
		}
		List<Vec3d> out = new ArrayList<>();
		if (!loop) {
			int start = Math.max(0, bestSeg - 1);
			int end = Math.min(n - 1, bestSeg + forwardSegs + 2);
			for (int i = start; i <= end; i++) {
				out.add(cp.get(i));
			}
		} else {
			int idx = (bestSeg - 1 + n) % n;
			int count = Math.min(n, forwardSegs + 4);
			for (int k = 0; k < count; k++) {
				out.add(cp.get(idx));
				idx = (idx + 1) % n;
			}
		}
		return out;
	}

	private static Vec3d crP0(List<Vec3d> c, int seg, boolean loop) {
		if (loop) {
			int n = c.size();
			return c.get((seg - 1 + n) % n);
		}
		return seg == 0 ? c.get(0) : c.get(seg - 1);
	}

	private static Vec3d crP1(List<Vec3d> c, int seg, boolean loop) {
		return loop ? c.get(seg % c.size()) : c.get(seg);
	}

	private static Vec3d crP2(List<Vec3d> c, int seg, boolean loop) {
		if (loop) {
			return c.get((seg + 1) % c.size());
		}
		return c.get(seg + 1);
	}

	private static Vec3d crP3(List<Vec3d> c, int seg, boolean loop) {
		if (loop) {
			return c.get((seg + 2) % c.size());
		}
		int n = c.size();
		return seg + 2 < n ? c.get(seg + 2) : c.get(n - 1);
	}

	private static Vec3d catmullRom(Vec3d p0, Vec3d p1, Vec3d p2, Vec3d p3, double t) {
		double t2 = t * t;
		double t3 = t2 * t;
		double x = 0.5 * ((2 * p1.x) + (-p0.x + p2.x) * t
				+ (2 * p0.x - 5 * p1.x + 4 * p2.x - p3.x) * t2
				+ (-p0.x + 3 * p1.x - 3 * p2.x + p3.x) * t3);
		double y = 0.5 * ((2 * p1.y) + (-p0.y + p2.y) * t
				+ (2 * p0.y - 5 * p1.y + 4 * p2.y - p3.y) * t2
				+ (-p0.y + 3 * p1.y - 3 * p2.y + p3.y) * t3);
		double z = 0.5 * ((2 * p1.z) + (-p0.z + p2.z) * t
				+ (2 * p0.z - 5 * p1.z + 4 * p2.z - p3.z) * t2
				+ (-p0.z + 3 * p1.z - 3 * p2.z + p3.z) * t3);
		return new Vec3d(x, y, z);
	}

	public boolean isEmpty() {
		return samples.size() < 2 || totalLength < 1e-6;
	}

	/** 密化折线顶点（与行驶采样一致），用于客户端预览等。 */
	public List<Vec3d> samplesView() {
		return Collections.unmodifiableList(samples);
	}

	public double totalLength() {
		return totalLength;
	}

	public boolean loop() {
		return loop;
	}

	/** 将任意弧长归一化到有效区间（闭合路径为模长）。 */
	public double normalizeArcLength(double s) {
		if (isEmpty()) {
			return 0.0;
		}
		return wrapS(s);
	}

	public Vec3d positionAtS(double s) {
		if (isEmpty()) {
			return Vec3d.ZERO;
		}
		s = wrapS(s);
		if (s <= 0.0) {
			return samples.get(0);
		}
		if (s >= totalLength) {
			return samples.get(samples.size() - 1);
		}
		int i = lowerBound(cumLen, s);
		if (i <= 0) {
			return samples.get(0);
		}
		double s0 = cumLen[i - 1];
		double s1 = cumLen[i];
		double t = s1 > s0 ? (s - s0) / (s1 - s0) : 0.0;
		return lerp(samples.get(i - 1), samples.get(i), t);
	}

	/** 水平切线方向（归一化），用于非船实体等。 */
	public Vec3d horizontalTangentAtS(double s) {
		double eps = Math.min(0.15, totalLength * 0.02);
		Vec3d a = positionAtS(s - eps);
		Vec3d b = positionAtS(s + eps);
		Vec3d d = b.subtract(a);
		Vec3d h = new Vec3d(d.x, 0.0, d.z);
		double len = h.length();
		if (len < 1e-8) {
			return new Vec3d(0.0, 0.0, 1.0);
		}
		return h.multiply(1.0 / len);
	}

	/**
	 * 在路径折线上找离 {@code pos} 最近的弧长位置；{@code hintS} 用于闭合路径过接缝时偏好与当前进度接近的分支。
	 */
	public double closestS(Vec3d pos, double hintS) {
		if (isEmpty()) {
			return 0.0;
		}
		double bestD2 = Double.POSITIVE_INFINITY;
		double bestS = 0.0;
		double bestHintDist = Double.POSITIVE_INFINITY;
		int m = samples.size();
		for (int i = 0; i < m - 1; i++) {
			int j = i + 1;
			Vec3d a = samples.get(i);
			Vec3d b = samples.get(j);
			double segStart = cumLen[i];
			double segLen = cumLen[j] - cumLen[i];
			if (segLen < 1e-10) {
				continue;
			}
			double t = closestPointOnSegmentT(pos, a, b);
			Vec3d q = lerp(a, b, t);
			double d2 = pos.squaredDistanceTo(q);
			double sCand = segStart + t * segLen;
			sCand = wrapS(sCand);
			double hintDist = circularDistance(sCand, wrapS(hintS));
			if (d2 < bestD2 - 1e-9 || (Math.abs(d2 - bestD2) < 1e-9 && hintDist < bestHintDist)) {
				bestD2 = d2;
				bestS = sCand;
				bestHintDist = hintDist;
			}
		}
		return bestS;
	}

	private double circularDistance(double sA, double sB) {
		if (!loop) {
			return Math.abs(sA - sB);
		}
		double d = Math.abs(sA - sB);
		return Math.min(d, totalLength - d);
	}

	private double wrapS(double s) {
		if (!loop) {
			return MathHelper.clamp(s, 0.0, totalLength);
		}
		double m = s % totalLength;
		if (m < 0.0) {
			m += totalLength;
		}
		return m;
	}

	private static int lowerBound(double[] arr, double key) {
		int lo = 0;
		int hi = arr.length;
		while (lo < hi) {
			int mid = (lo + hi) >>> 1;
			if (arr[mid] < key) {
				lo = mid + 1;
			} else {
				hi = mid;
			}
		}
		return lo;
	}

	private static Vec3d lerp(Vec3d a, Vec3d b, double t) {
		return new Vec3d(
				MathHelper.lerp(t, a.x, b.x),
				MathHelper.lerp(t, a.y, b.y),
				MathHelper.lerp(t, a.z, b.z));
	}

	private static double closestPointOnSegmentT(Vec3d p, Vec3d a, Vec3d b) {
		double abx = b.x - a.x;
		double aby = b.y - a.y;
		double abz = b.z - a.z;
		double apx = p.x - a.x;
		double apy = p.y - a.y;
		double apz = p.z - a.z;
		double ab2 = abx * abx + aby * aby + abz * abz;
		if (ab2 < 1e-12) {
			return 0.0;
		}
		double t = (apx * abx + apy * aby + apz * abz) / ab2;
		return MathHelper.clamp(t, 0.0, 1.0);
	}

	public static int fingerprint(List<Vec3d> pts, boolean loop) {
		int h = pts.size() * 31 + (loop ? 1 : 0);
		for (Vec3d v : pts) {
			h = 31 * h + Double.hashCode(v.x);
			h = 31 * h + Double.hashCode(v.y);
			h = 31 * h + Double.hashCode(v.z);
		}
		return h;
	}
}
