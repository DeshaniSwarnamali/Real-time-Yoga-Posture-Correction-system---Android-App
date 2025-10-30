package com.example.task_16.pose;

// Purpose - Evaluates Double Leg Raise (Uttanapadasana) posture correctness by analyzing hip and knee angles,
// detects hip-lift off the mat, and generates spoken feedback for real-time correction.

import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarkerResult;

public class DoubleLegRaiseClassifier {

    // Result object storing correctness status, reason, and key joint angles.
    public static class Status {
        public boolean isCorrect;    // True if pose matches ideal ranges
        public String reason;        // Textual feedback or correction message
        public float hipAngle;       // Hip flexion angle (torso–hip–knee)
        public float kneeAngle;      // Knee extension angle (hip–knee–ankle)
        public boolean hipsLifted;   // Flag indicating lower back lifting off mat
    }

    // Smoothers for hip and knee angles to reduce detection noise.
    private final DoubleLegRaiseAngleUtils.Smoother hipSm  = new DoubleLegRaiseAngleUtils.Smoother(7);
    private final DoubleLegRaiseAngleUtils.Smoother kneeSm = new DoubleLegRaiseAngleUtils.Smoother(7);

    // Counters and flags to debounce state transitions.
    private int consecutiveCorrect = 0, consecutiveIncorrect = 0;
    private boolean lastIsCorrect = false;
    private long lastAnnounceMs = 0L;

    // Holds next TTS message.
    private String pendingAnnouncement;

    // Threshold for detecting hip lift (difference between shoulder and hip Y).
    private final float HIP_LIFT_THRESH = 0.05f;

    public Status update(PoseLandmarkerResult res) {
        // Compute the angles for hip and knee joints.
        DoubleLegRaiseAngleUtils.Angles a = DoubleLegRaiseAngleUtils.computeAngles(res, hipSm, kneeSm, 0.5f);
        Status s = new Status();
        s.hipAngle = a.hipFlexDeg;
        s.kneeAngle = a.kneeDeg;
        s.reason = "";
        s.hipsLifted = false;

        // Handle invalid landmark detections.
        if (!a.valid) {
            s.isCorrect = false; s.reason = "Low visibility";
            gate(false);
            return s;
        }

        // Detect if hips are lifted above shoulder baseline.
        float avgHipY = (a.leftHipY + a.rightHipY) * 0.5f;
        float avgShoulderY = (a.leftShoulderY + a.rightShoulderY) * 0.5f;
        if (avgHipY < avgShoulderY - HIP_LIFT_THRESH) s.hipsLifted = true;

        // Validate angles within defined biomechanical ranges:
        // Hip Flexion: 70°–90° (leg lift)
        // Knee Extension: 160°–180° (straight legs)
        boolean hipOk  = inRange(a.hipFlexDeg, 70f, 90f);
        boolean kneeOk = inRange(a.kneeDeg, 160f, 180f);
        boolean hipsOk = !s.hipsLifted;

        boolean allOk = hipOk && kneeOk && hipsOk;

        // Generate correction message based on which condition fails.
        if (!allOk) {
            if (!hipOk) s.reason = a.hipFlexDeg < 70f ? "Lower your legs slightly" : "Raise your legs higher";
            else if (!kneeOk) s.reason = "Straighten your legs";
            else if (!hipsOk) s.reason = "Keep your lower back on the mat";
        } else s.reason = "";

        s.isCorrect = allOk;

        // Apply gating logic to smooth state transitions.
        boolean switched = gate(allOk);

        // Prepare next voice announcement if posture changes.
        if (switched && canSpeak()) {
            pendingAnnouncement = allOk ? "Correct Double Leg Raise" :
                    (s.reason != null && !s.reason.isEmpty() ? s.reason : "Adjust posture");
            lastAnnounceMs = System.currentTimeMillis();
        }

        return s;
    }

    // Returns pending speech message and clears it.
    public String consumeAnnouncement() {
        String tmp = pendingAnnouncement;
        pendingAnnouncement = null;
        return tmp;
    }

    // Prevents flicker by requiring consistent results before switching states.
    private boolean gate(boolean nowCorrect) {
        if (nowCorrect) { consecutiveCorrect++; consecutiveIncorrect = 0; }
        else { consecutiveIncorrect++; consecutiveCorrect = 0; }
        boolean newState = false;
        if (nowCorrect != lastIsCorrect) {
            if (nowCorrect && consecutiveCorrect >= 4) { lastIsCorrect = true; newState = true; }
            else if (!nowCorrect && consecutiveIncorrect >= 4) { lastIsCorrect = false; newState = true; }
        }
        return newState;
    }

    // Helper to check angle within a valid range.
    private boolean inRange(float v, float lo, float hi) { return v >= lo && v <= hi; }

    // Controls TTS frequency to 1 per second.
    private boolean canSpeak() { return (System.currentTimeMillis() - lastAnnounceMs) >= 1000; }
}

// Summary
// ✅ Evaluates hip and knee angles for Double Leg Raise accuracy
// ✅ Detects hip lift (back off the mat)
// ✅ Provides spoken and visual feedback for corrections
// ✅ Stabilized detection to avoid flickering
// ✅ Optimized for real-time posture tracking
