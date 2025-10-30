package com.example.task_16.pose;

// Purpose - Provides geometric and mathematical utilities for computing Double Leg Raise (Uttanapadasana)
// joint angles — specifically hip flexion and knee extension — using MediaPipe pose landmarks.

import com.google.mediapipe.tasks.components.containers.Landmark;
import com.google.mediapipe.tasks.components.containers.NormalizedLandmark;
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarkerResult;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

public class DoubleLegRaiseAngleUtils {

    // === Landmark indices (consistent with MediaPipe pose landmark model) ===
    public static final int L_SHOULDER = 11, R_SHOULDER = 12;
    public static final int L_HIP = 23, R_HIP = 24;
    public static final int L_KNEE = 25, R_KNEE = 26;
    public static final int L_ANKLE = 27, R_ANKLE = 28;

    // Represents a 3D coordinate (x, y, z) of a single landmark.
    public static class Triple {
        public float ax, ay, az;
        public Triple(float x, float y, float z) { ax = x; ay = y; az = z; }
    }

    // Data class holding computed angles and position data.
    public static class Angles {
        public float hipFlexDeg;   // Shoulder–Hip–Knee angle (hip flexion)
        public float kneeDeg;      // Hip–Knee–Ankle angle (knee extension)
        public boolean valid;      // True if detection is reliable
        public float leftHipY, rightHipY;               // Hip Y coordinates
        public float leftShoulderY, rightShoulderY;     // Shoulder Y coordinates
    }

    // === Coordinate extraction helpers ===
    public static Triple get2D(List<NormalizedLandmark> lm, int idx) {
        NormalizedLandmark n = lm.get(idx);
        return new Triple(n.x(), n.y(), n.z());
    }

    public static Triple getWorld(List<Landmark> world, int idx) {
        Landmark lm = world.get(idx);
        return new Triple(lm.x(), lm.y(), lm.z());
    }

    // === Computes the 3D angle (A–B–C) using vector math ===
    public static float angleDeg(Triple A, Triple B, Triple C) {
        float bax = A.ax - B.ax, bay = A.ay - B.ay, baz = A.az - B.az;
        float bcx = C.ax - B.ax, bcy = C.ay - B.ay, bcz = C.az - B.az;
        double dot = bax*bcx + bay*bcy + baz*bcz;
        double nb = Math.sqrt(bax*bax + bay*bay + baz*baz) * Math.sqrt(bcx*bcx + bcy*bcy + bcz*bcz);
        if (nb < 1e-6) return 0f;
        double cos = Math.max(-1.0, Math.min(1.0, dot / nb));
        return (float)(Math.toDegrees(Math.acos(cos)));
    }

    // === Moving average smoother to stabilize angle readings ===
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

    // === Visibility utilities ===
    private static float vis(NormalizedLandmark n) { return n.visibility().orElse(0f); }

    private static float minVis(List<NormalizedLandmark> lm, int... idxs) {
        float m = 1f;
        for (int i : idxs) m = Math.min(m, vis(lm.get(i)));
        return m;
    }

    // === Core computation method for angles ===
    public static Angles computeAngles(PoseLandmarkerResult res,
                                       Smoother hipSm, Smoother kneeSm,
                                       float visibilityThresh) {
        Angles out = new Angles();
        out.valid = false;
        if (res.landmarks().isEmpty()) return out;

        List<NormalizedLandmark> lm = res.landmarks().get(0);
        List<Landmark> world = res.worldLandmarks().isEmpty() ? null : res.worldLandmarks().get(0);

        // Chooses the more visible side (left/right) based on knee-hip-ankle landmarks.
        float leftVis = (vis(lm.get(L_HIP)) + vis(lm.get(L_KNEE)) + vis(lm.get(L_ANKLE))) / 3f;
        float rightVis = (vis(lm.get(R_HIP)) + vis(lm.get(R_KNEE)) + vis(lm.get(R_ANKLE))) / 3f;
        boolean useLeft = leftVis >= rightVis;

        int SHO = useLeft ? L_SHOULDER : R_SHOULDER;
        int HIP = useLeft ? L_HIP : R_HIP;
        int KNE = useLeft ? L_KNEE : R_KNEE;
        int ANK = useLeft ? L_ANKLE : R_ANKLE;

        // Rejects low-visibility frames.
        float minv = minVis(lm, SHO, HIP, KNE, ANK);
        if (minv < visibilityThresh) return out;

        // Extracts either world or normalized coordinates.
        Triple SHO3 = world != null ? getWorld(world, SHO) : get2D(lm, SHO);
        Triple HIP3 = world != null ? getWorld(world, HIP) : get2D(lm, HIP);
        Triple KNE3 = world != null ? getWorld(world, KNE) : get2D(lm, KNE);
        Triple ANK3 = world != null ? getWorld(world, ANK) : get2D(lm, ANK);

        // Calculates main angles:
        float hipFlex = angleDeg(SHO3, HIP3, KNE3);  // Hip flexion
        float knee    = angleDeg(HIP3, KNE3, ANK3);  // Knee extension

        // Smooths angles using moving average.
        out.hipFlexDeg = hipSm.add(hipFlex);
        out.kneeDeg = kneeSm.add(knee);

        // Stores Y coordinates for hip-lift detection logic.
        out.leftHipY = lm.get(L_HIP).y();
        out.rightHipY = lm.get(R_HIP).y();
        out.leftShoulderY = lm.get(L_SHOULDER).y();
        out.rightShoulderY = lm.get(R_SHOULDER).y();

        out.valid = true;
        return out;
    }
}

// Summary
// ✅ Computes hip and knee angles for Double Leg Raise
// ✅ Chooses the more visible body side
// ✅ Smooths values using moving average
// ✅ Handles low-visibility frames safely
// ✅ Supplies coordinates for hip-lift detection
