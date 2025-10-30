package com.example.task_16.pose;

// Purpose - Analyzes the computed angles from the Cobra Pose (Bhujangasana) to determine posture correctness,
// provides real-time feedback, and triggers voice (TTS) guidance for adjustments.

import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarkerResult;

public class CobraClassifier {

    // Result object containing correctness flag, reason, and measured angles.
    public static class Status {
        public boolean isCorrect;           // Overall correctness flag
        public String reason;               // Message explaining incorrect posture
        public float spinal;                // Spinal extension angle (hip–shoulder–elbow)
        public float elbow;                 // Elbow straightness (shoulder–elbow–wrist)
        public boolean hipLifted;           // Flag if hips lifted off ground
        public boolean shoulderMisaligned;  // Flag if shoulders uneven
    }

    // Smoothens spinal and elbow angles for stable detection (reduces noise).
    private final CobraAngleUtils.Smoother spinalSm = new CobraAngleUtils.Smoother(7);
    private final CobraAngleUtils.Smoother elbowSm  = new CobraAngleUtils.Smoother(7);

    // Used to stabilize detection and prevent rapid toggling.
    private int consecutiveCorrect = 0, consecutiveIncorrect = 0;
    private boolean lastIsCorrect = false;
    private long lastAnnounceMs = 0L;

    // Holds the next feedback message for TTS playback.
    private String pendingAnnouncement;

    // Baseline hip Y position for checking whether hips lift off the floor.
    private Float hipBaselineY = null;
    private final float HIP_LIFT_THRESHOLD = 0.01f; // If hips move upward by >1% normalized Y → lifted.

    // Shoulder alignment tolerance (difference between left/right shoulder heights).
    private final float SHOULDER_ALIGN_THRESH = 0.08f;

    public Status update(PoseLandmarkerResult res) {
        // Compute smoothed spinal and elbow angles.
        CobraAngleUtils.Angles a = CobraAngleUtils.computeAngles(res, spinalSm, elbowSm, 0.5f);
        Status s = new Status();
        s.spinal = a.spinalDeg;
        s.elbow = a.elbowDeg;
        s.reason = "";
        s.hipLifted = false;
        s.shoulderMisaligned = false;

        // If landmark detection confidence is low → mark as invalid.
        if (!a.valid) {
            s.isCorrect = false;
            s.reason = "Low visibility";
            gate(false);
            return s;
        }

        // Establish a baseline for hip position during the first valid frame.
        float avgHipY = (a.leftHipY + a.rightHipY) * 0.5f;
        if (hipBaselineY == null) hipBaselineY = avgHipY;

        // Detect if hips have lifted off the ground.
        if (avgHipY < hipBaselineY - HIP_LIFT_THRESHOLD) s.hipLifted = true;

        // Optional shoulder alignment check.
        float shoulderDiff = Math.abs(a.leftShoulderY - a.rightShoulderY);
        if (shoulderDiff > SHOULDER_ALIGN_THRESH) s.shoulderMisaligned = true;

        // Validate pose angles within target biomechanical ranges:
        // Spinal Extension: 30°–45° (chest elevation)
        // Elbow Extension: 150°–180° (arms straight)
        boolean spinalOk = inRange(a.spinalDeg, 30f, 45f);
        boolean elbowOk  = inRange(a.elbowDeg, 150f, 180f);
        boolean hipOk    = !s.hipLifted;
        boolean shoulderOk = !s.shoulderMisaligned;

        boolean allOk = spinalOk && elbowOk && hipOk && shoulderOk;

        // Determine reason for incorrect posture.
        if (!allOk) {
            if (!hipOk) s.reason = "Keep your hips on the floor";
            else if (!spinalOk) s.reason = a.spinalDeg < 35 ? "Lift your chest more" : "Lower your chest slightly";
            else if (!elbowOk) s.reason = "Straighten your arms";
            else if (!shoulderOk) s.reason = "Square your shoulders";
        } else s.reason = "";

        // Mark final correctness.
        s.isCorrect = allOk;

        // Use gating to avoid flickering detection.
        boolean switched = gate(allOk);

        // If posture state changed, schedule an audio announcement.
        if (switched && canSpeak()) {
            pendingAnnouncement = allOk ? "Correct Cobra" :
                    (s.reason != null && !s.reason.isEmpty() ? s.reason : "Adjust posture");
            lastAnnounceMs = System.currentTimeMillis();
        }

        return s;
    }

    // Returns and clears the pending TTS announcement.
    public String consumeAnnouncement() {
        String tmp = pendingAnnouncement;
        pendingAnnouncement = null;
        return tmp;
    }

    // Stability gate to prevent flickering between states.
    private boolean gate(boolean nowCorrect) {
        if (nowCorrect) { consecutiveCorrect++; consecutiveIncorrect = 0; }
        else { consecutiveIncorrect++; consecutiveCorrect = 0; }

        boolean newState;
        if (nowCorrect != lastIsCorrect) {
            if (nowCorrect && consecutiveCorrect >= 4) { lastIsCorrect = true; newState = true; }
            else if (!nowCorrect && consecutiveIncorrect >= 4) { lastIsCorrect = false; newState = true; }
            else newState = false;
        } else newState = false;
        return newState;
    }

    // Helper: checks if a value is within an angle range.
    private boolean inRange(float v, float lo, float hi) { return v >= lo && v <= hi; }

    // Helper: allows speech output every 1 second.
    private boolean canSpeak() { return (System.currentTimeMillis() - lastAnnounceMs) >= 1000; }
}

// Summary
// ✅ Applies biomechanical rules for Cobra Pose (spinal and elbow angles)
// ✅ Detects hip lift and shoulder misalignment
// ✅ Provides TTS and text feedback for corrections
// ✅ Debounced detection prevents rapid flickering
// ✅ Works seamlessly with real-time pose tracking and feedback
