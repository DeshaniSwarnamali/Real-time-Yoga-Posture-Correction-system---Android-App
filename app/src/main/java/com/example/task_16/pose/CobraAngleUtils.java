package com.example.task_16.pose;

// Purpose - Computes spinal extension and elbow angles for Cobra Pose (Bhujangasana)
// using MediaPipe Pose Landmarks. Includes smoothing, side selection, and visibility checks.

import com.google.mediapipe.tasks.components.containers.Landmark;
import com.google.mediapipe.tasks.components.containers.NormalizedLandmark;
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarkerResult;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

public class CobraAngleUtils {

    // === Landmark indices for upper body ===
    public static final int L_SHOULDER = 11, R_SHOULDER = 12;
    public static final int L_ELBOW = 13, R_ELBOW = 14;
    public static final int L_WRIST = 15, R_WRIST = 16;
    public static final int L_HIP = 23, R_HIP = 24;

    // 3D coordinate holder
    public static class Triple {
        public float ax, ay, az;
        public Triple(float x, float y, float z) { ax = x; ay = y; az = z; }
    }

    // Extracts normalized or 3D world coordinates
    public static Triple get2D(List<NormalizedLandmark> lm, int idx) {
        NormalizedLandmark n = lm.get(idx);
        return new Triple(n.x(), n.y(), n.z());
    }
    public static Triple getWorld(List<Landmark> world, int idx) {
        Landmark lm = world.get(idx);
        return new Triple(lm.x(), lm.y(), lm.z());
    }

    // === Computes angle (A–B–C) between three landmarks ===
    public static float angleDeg(Triple A, Triple B, Triple C) {
        float bax = A.ax - B.ax, bay = A.ay - B.ay, baz = A.az - B.az;
        float bcx = C.ax - B.ax, bcy = C.ay - B.ay, bcz = C.az - B.az;
        double dot = bax*bcx + bay*bcy + baz*bcz;
        double nb = Math.sqrt(bax*bax + bay*bay + baz*baz) * Math.sqrt(bcx*bcx + bcy*bcy + bcz*bcz);
        if (nb < 1e-6) return 0f;
        double cos = Math.max(-1.0, Math.min(1.0, dot / nb));
        return (float)(Math.toDegrees(Math.acos(cos)));
    }

    // === Moving average smoother for stable angle estimation ===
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

    // === Container for calculated angles and coordinate data ===
    public static class Angles {
        public float spinalDeg;   // Hip–Shoulder–Elbow angle (spinal extension)
        public float elbowDeg;    // Shoulder–Elbow–Wrist angle
        public boolean valid;
        public float leftHipY, rightHipY;
        public float leftShoulderY, rightShoulderY;
    }

    // === Visibility helpers ===
    private static float vis(NormalizedLandmark n) { return n.visibility().orElse(0f); }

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

    // === Core computation: derives Cobra angles from landmarks ===
    public static Angles computeAngles(PoseLandmarkerResult res,
                                       Smoother spinalSm, Smoother elbowSm,
                                       float visibilityThresh) {
        Angles out = new Angles();
        out.valid = false;
        if (res.landmarks().isEmpty()) return out;

        List<NormalizedLandmark> lm = res.landmarks().get(0);
        List<Landmark> world = res.worldLandmarks().isEmpty() ? null : res.worldLandmarks().get(0);

        // Selects side with higher overall visibility (left or right)
        float leftVis = avgVis(lm, L_SHOULDER, L_ELBOW, L_WRIST, L_HIP);
        float rightVis = avgVis(lm, R_SHOULDER, R_ELBOW, R_WRIST, R_HIP);
        boolean useLeft = leftVis >= rightVis;

        int SHO = useLeft ? L_SHOULDER : R_SHOULDER;
        int ELB = useLeft ? L_ELBOW    : R_ELBOW;
        int WRI = useLeft ? L_WRIST    : R_WRIST;
        int HIP = useLeft ? L_HIP      : R_HIP;

        // Rejects frames where landmarks are not visible enough.
        float minv = minVis(lm, SHO, ELB, WRI, HIP);
        if (minv < visibilityThresh) return out;

        // Retrieve coordinates for chosen side.
        Triple SHO3 = world != null ? getWorld(world, SHO) : get2D(lm, SHO);
        Triple ELB3 = world != null ? getWorld(world, ELB) : get2D(lm, ELB);
        Triple WRI3 = world != null ? getWorld(world, WRI) : get2D(lm, WRI);
        Triple HIP3 = world != null ? getWorld(world, HIP) : get2D(lm, HIP);

        // Computes biomechanical angles:
        float spinal = angleDeg(HIP3, SHO3, ELB3);  // Spinal extension
        float elbow  = angleDeg(SHO3, ELB3, WRI3);  // Arm extension

        // Applies smoothing to reduce jitter.
        out.spinalDeg = spinalSm.add(spinal);
        out.elbowDeg  = elbowSm.add(elbow);
        out.valid = true;

        // Store key joint Y coordinates for later checks (e.g., hip lift).
        out.leftHipY = lm.get(L_HIP).y();
        out.rightHipY = lm.get(R_HIP).y();
        out.leftShoulderY = lm.get(L_SHOULDER).y();
        out.rightShoulderY = lm.get(R_SHOULDER).y();

        return out;
    }
}

// Summary
// ✅ Computes spinal extension and elbow angles for Cobra Pose
// ✅ Automatically selects the most visible side
// ✅ Applies moving average smoothing
// ✅ Handles visibility and stability checks
// ✅ Supplies Y-coordinates for hip/shoulder-level evaluation
