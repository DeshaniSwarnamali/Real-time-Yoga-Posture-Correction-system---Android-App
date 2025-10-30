package com.example.task_16.pose;

// Purpose - Provides mathematical tools for calculating 3D/2D body joint angles using pose landmarks from MediaPipe.

import com.google.mediapipe.tasks.components.containers.Landmark;
import com.google.mediapipe.tasks.components.containers.NormalizedLandmark;
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarkerResult;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

public class PlankAngleUtils {
    // Landmark indices : Constants for left/right shoulders, elbows, hips, knees, etc.
    public static final int L_SHOULDER = 11, R_SHOULDER = 12;
    public static final int L_ELBOW = 13,   R_ELBOW = 14;
    public static final int L_WRIST = 15,   R_WRIST = 16;
    public static final int L_HIP = 23,     R_HIP = 24;
    public static final int L_KNEE = 25,    R_KNEE = 26;
    public static final int L_ANKLE = 27,   R_ANKLE = 28;
    public static final int L_HEEL = 29,    R_HEEL = 30;
    public static final int L_FOOT_INDEX = 31, R_FOOT_INDEX = 32;

    // Holds (x, y, z) coordinates of a landmark.
    public static class Triple {
        public float ax, ay, az;
        public Triple(float x, float y, float z) { ax=x; ay=y; az=z; }
    }

    // Fetch 3D or normalized 2D coordinates for a landmark.
    public static Triple getWorld(List<Landmark> world, int idx) {
        Landmark lm = world.get(idx);
        return new Triple(lm.x(), lm.y(), lm.z());
    }

    public static Triple get2D(List<NormalizedLandmark> lm, int idx) {
        NormalizedLandmark n = lm.get(idx);
        return new Triple(n.x(), n.y(), n.z());
    }

    // Computes the angle between three points (A–B–C).
    public static float angleDeg(Triple A, Triple B, Triple C) {
        float bax = A.ax - B.ax, bay = A.ay - B.ay, baz = A.az - B.az;
        float bcx = C.ax - B.ax, bcy = C.ay - B.ay, bcz = C.az - B.az;
        double dot = bax*bcx + bay*bcy + baz*bcz;
        double nb = Math.sqrt(bax*bax + bay*bay + baz*baz) * Math.sqrt(bcx*bcx + bcy*bcy + bcz*bcz);
        if (nb < 1e-6) return 0f;
        double cos = Math.max(-1.0, Math.min(1.0, dot/nb));
        return (float)(Math.toDegrees(Math.acos(cos)));
    }

    // Moving average filter to stabilize angle readings.
    public static class Smoother {
        private final Deque<Float> q = new ArrayDeque<>();
        private final int window;
        private float sum = 0;
        public Smoother(int window) { this.window = window; }
        public float add(float v) {
            q.addLast(v); sum += v;
            if (q.size() > window) sum -= q.removeFirst();
            return sum / q.size();
        }
    }

    // Data class holding computed angles (elbow, hip, heel).
    public static class Angles {
        public float elbowDeg, hipDeg, heelDeg;
        public boolean valid;
    }

    private static float vis(NormalizedLandmark n) { return n.visibility().orElse(0f); }

    // Smooths them using Smoother
    public static Angles computeAngles(PoseLandmarkerResult res,
                                       Smoother elbowSm, Smoother hipSm, Smoother heelSm,
                                       float visibilityThresh) {
        Angles out = new Angles();
        out.valid = false;
        if (res.landmarks().isEmpty()) return out;

        List<NormalizedLandmark> lm = res.landmarks().get(0);
        List<Landmark> world = res.worldLandmarks().isEmpty() ? null : res.worldLandmarks().get(0);

        // Selects visible side (left/right).
        boolean useLeft = avgVis(lm, L_ELBOW, L_SHOULDER, L_WRIST, L_HIP, L_KNEE, L_ANKLE, L_FOOT_INDEX) >=
                avgVis(lm, R_ELBOW, R_SHOULDER, R_WRIST, R_HIP, R_KNEE, R_ANKLE, R_FOOT_INDEX);

        int SHO = useLeft ? L_SHOULDER : R_SHOULDER;
        int ELB = useLeft ? L_ELBOW    : R_ELBOW;
        int WRI = useLeft ? L_WRIST    : R_WRIST;
        int HIP = useLeft ? L_HIP      : R_HIP;
        int KNE = useLeft ? L_KNEE     : R_KNEE;
        int ANK = useLeft ? L_ANKLE    : R_ANKLE;
        int FTX = useLeft ? L_FOOT_INDEX : R_FOOT_INDEX;

        // Computes 3D joint angles for elbow, hip, and heel.
        float minVis = minVis(lm, SHO, ELB, WRI, HIP, KNE, ANK, FTX);
        if (minVis < visibilityThresh) return out;

        Triple SHO3 = world != null ? getWorld(world, SHO) : get2D(lm, SHO);
        Triple ELB3 = world != null ? getWorld(world, ELB) : get2D(lm, ELB);
        Triple WRI3 = world != null ? getWorld(world, WRI) : get2D(lm, WRI);
        Triple HIP3 = world != null ? getWorld(world, HIP) : get2D(lm, HIP);
        Triple KNE3 = world != null ? getWorld(world, KNE) : get2D(lm, KNE);
        Triple ANK3 = world != null ? getWorld(world, ANK) : get2D(lm, ANK);
        Triple FTX3 = world != null ? getWorld(world, FTX) : get2D(lm, FTX);

        float elbow = angleDeg(SHO3, ELB3, WRI3);
        float hip   = angleDeg(SHO3, HIP3, KNE3);
        float heel  = angleDeg(KNE3, ANK3, FTX3);

        out.elbowDeg = elbowSm.add(elbow);
        out.hipDeg   = hipSm.add(hip);
        out.heelDeg  = heelSm.add(heel);
        out.valid = true;
        // Returns a validated Angles object. |
        return out;
    }

    private static float avgVis(List<NormalizedLandmark> lm, int... idxs) {
        float s = 0f;
        for (int i : idxs) s += vis(lm.get(i));
        return s / idxs.length;
    }

    private static float minVis(List<NormalizedLandmark> lm, int... idxs) {
        float m = 1f;
        for (int i : idxs) m = Math.min(m, vis(lm.get(i)));
        return m;
    }
}

// Summary

//✅ Selects the more visible body side
//✅ Calculates angles of interest
//✅ Applies smoothing to avoid jitter
//✅ Handles low visibility gracefully