package com.example.task_16.pose;

// Purpose - Analyzes the computed angles to decide if the plank posture is correct or incorrect and generates appropriate feedback messages.

import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarkerResult;

public class PlankClassifier {

    // Result object containing correctness flag, reason, and angles.
    public static class Status {
        public boolean isCorrect;
        public String reason;
        public float elbow, hip, heel;
    }

    // Smoothens elbow, hip, and heel angles.
    private final PlankAngleUtils.Smoother elbowSm = new PlankAngleUtils.Smoother(7);
    private final PlankAngleUtils.Smoother hipSm   = new PlankAngleUtils.Smoother(7);
    private final PlankAngleUtils.Smoother heelSm  = new PlankAngleUtils.Smoother(7);

    // Used for debouncing detection.
    private int consecutiveCorrect = 0, consecutiveIncorrect = 0;
    private boolean lastIsCorrect = false;
    private long lastAnnounceMs = 0L;

    // Holds next TTS message to be spoken.
    private String pendingAnnouncement;

    public Status update(PoseLandmarkerResult res) {
        // Computes angles (elbow, hip, heel).
        PlankAngleUtils.Angles a = PlankAngleUtils.computeAngles(res, elbowSm, hipSm, heelSm, 0.5f);
        Status s = new Status();
        s.elbow = a.elbowDeg;
        s.hip = a.hipDeg;
        s.heel = a.heelDeg;
        if (!a.valid) {
            s.isCorrect = false; s.reason = "Low visibility";
            gate(false);
            return s;
        }
        // Checks if each is within target ranges:
            //Elbow: 150°–180°
            //Hip: 150°–180°
            //Heel: 80°–110°
        boolean elbowOk = inRange(a.elbowDeg, 150f, 180f);
        boolean hipOk   = inRange(a.hipDeg,   150f, 180f);
        boolean heelOk  = inRange(a.heelDeg,   80f, 110f);

        boolean allOk = elbowOk && hipOk && heelOk;
        if (!allOk) {
            if (!hipOk) s.reason = a.hipDeg < 165 ? "Hips too low" : "Hips too high";
            else if (!elbowOk) s.reason = "Straighten elbows";
            else if (!heelOk) s.reason = a.heelDeg < 80 ? "Feet too flat" : "Feet too vertical";
        } else s.reason = "";

        // If all are OK → posture is correct.
        s.isCorrect = allOk;

        boolean switched = gate(allOk);
        // If state changes → sets pendingAnnouncement (e.g., “Adjust hips”).
        if (switched && canSpeak()) {
            pendingAnnouncement = allOk ? "Correct Plank" :
                    (s.reason != null && !s.reason.isEmpty() ? s.reason : "Adjust posture");
        }
        return s;
    }

    // Returns the pending speech message and clears it.
    public String consumeAnnouncement() {
        String tmp = pendingAnnouncement;
        pendingAnnouncement = null;
        return tmp;
    }

    // Uses “gate” logic to stabilize changes (avoid flicker).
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

    private boolean inRange(float v, float lo, float hi) { return v >= lo && v <= hi; }

    private boolean canSpeak() { return (System.currentTimeMillis() - lastAnnounceMs) >= 1000; }
}

// Summary

//✅ Applies biomechanical rules for plank form
//✅ Provides verbal/text feedback
//✅ Prevents rapid state changes
//✅ Works with TTS for real-time guidance