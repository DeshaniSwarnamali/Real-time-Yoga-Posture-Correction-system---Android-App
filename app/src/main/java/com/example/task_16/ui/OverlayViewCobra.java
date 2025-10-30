package com.example.task_16.ui;

// Purpose : This overlay view renders the skeleton, joint angles, and feedback for Cobra Pose (Bhujangasana).
// It displays spinal and elbow angles, hip contact indication, and correctness status using MediaPipe results.

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;

import com.example.task_16.pose.CobraAngleUtils;
import com.example.task_16.pose.CobraClassifier;
import com.google.mediapipe.tasks.components.containers.NormalizedLandmark;
import com.google.mediapipe.tasks.vision.core.RunningMode;
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarkerResult;

import java.util.List;

public class OverlayViewCobra extends View {

    // Paint objects for rendering elements
    private final Paint sk = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint kp = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint txt = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pill = new Paint(Paint.ANTI_ALIAS_FLAG);

    private PoseLandmarkerResult results;
    private CobraClassifier.Status status;

    private float scaleFactor = 1f;
    private int imageWidth = 1, imageHeight = 1;
    private RunningMode runningMode = RunningMode.LIVE_STREAM;

    private float offX = 0f, offY = 0f;
    private boolean isFrontFacing = false;

    // Joint pairs forming the body skeleton
    private static final int[][] SKELETON = new int[][]{
            {11,12}, {11,13}, {13,15}, {12,14}, {14,16},
            {11,23}, {12,24}, {23,24},
            {23,25}, {25,27}, {27,29}, {29,31},
            {24,26}, {26,28}, {28,30}, {30,32}
    };

    public OverlayViewCobra(Context c, @Nullable AttributeSet a) {
        super(c, a);
        sk.setStyle(Paint.Style.STROKE); sk.setStrokeWidth(6f);
        kp.setStyle(Paint.Style.FILL);   kp.setStrokeWidth(2f);
        txt.setTextSize(40f);
        pill.setStyle(Paint.Style.FILL);
    }

    public void clear() { results = null; invalidate(); }

    public void setFrontFacing(boolean front) { this.isFrontFacing = front; }

    public void setCobraStatus(CobraClassifier.Status s) { this.status = s; }

    // Updates pose landmarks and scales display to camera frame.
    public void setResults(PoseLandmarkerResult res, int imgHeight, int imgWidth, RunningMode mode) {
        this.results = res;
        this.imageHeight = Math.max(1, imgHeight);
        this.imageWidth  = Math.max(1, imgWidth);
        this.runningMode = mode;
        computeScale();
        invalidate();
    }

    private void computeScale() {
        float vw = getWidth();
        float vh = getHeight();
        if (vw <= 0 || vh <= 0) { scaleFactor = 1f; offX = offY = 0f; return; }

        if (runningMode == RunningMode.LIVE_STREAM)
            scaleFactor = Math.max(vw / imageWidth, vh / imageHeight);
        else
            scaleFactor = Math.min(vw / imageWidth, vh / imageHeight);

        float scaledW = imageWidth * scaleFactor;
        float scaledH = imageHeight * scaleFactor;
        offX = (vw - scaledW) * 0.5f;
        offY = (vh - scaledH) * 0.5f;
    }

    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        computeScale();
    }

    // === Draws the Cobra pose overlay ===
    @Override public void draw(Canvas canvas) {
        super.draw(canvas);
        if (results == null || results.landmarks().isEmpty()) return;

        boolean ok = status != null && status.isCorrect;
        int col = ok ? 0xFF2ECC71 : 0xFFE74C3C;
        sk.setColor(col);
        kp.setColor(col);
        txt.setColor(0xFFFFFFFF);

        List<NormalizedLandmark> lm = results.landmarks().get(0);

        // Draw skeleton connections
        for (int[] e : SKELETON) {
            NormalizedLandmark a = lm.get(e[0]);
            NormalizedLandmark b = lm.get(e[1]);
            canvas.drawLine(mapX(a.x()), mapY(a.y()), mapX(b.x()), mapY(b.y()), sk);
        }

        // Draw joints
        for (NormalizedLandmark p : lm) {
            canvas.drawCircle(mapX(p.x()), mapY(p.y()), 7f, kp);
        }

        // Draw dynamic labels, angles, and feedback text
        if (status != null) {
            // Spinal and elbow angles
            drawAngleLabel(canvas, lm, CobraAngleUtils.L_SHOULDER, CobraAngleUtils.R_SHOULDER, "Spinal", status.spinal);
            drawAngleLabel(canvas, lm, CobraAngleUtils.L_ELBOW, CobraAngleUtils.R_ELBOW, "Elbow", status.elbow);

            // Hip-ground indicator
            String hipText = status.hipLifted ? "Hips lifted" : "Hips on floor";

            // Top feedback pill
            String pillText = ok ? "Correct Cobra" : "Incorrect";
            pill.setColor(ok ? 0x882ECC71 : 0x88E74C3C);
            RectF r = new RectF(30, 30, 30 + 520, 120);
            canvas.drawRoundRect(r, 24, 24, pill);
            canvas.drawText(pillText, 50, 90, txt);

            // Reason message
            if (!ok && status.reason != null) canvas.drawText(status.reason, 50, 185, txt);

            // Draw hip status near midpoint of hips
            NormalizedLandmark leftHip = lm.get(CobraAngleUtils.L_HIP);
            float hx = mapX((leftHip.x() + lm.get(CobraAngleUtils.R_HIP).x()) * 0.5f);
            float hy = mapY((leftHip.y() + lm.get(CobraAngleUtils.R_HIP).y()) * 0.5f);
            canvas.drawText(hipText, hx + 10f, hy, txt);
        }
    }

    // === Coordinate mapping helpers ===
    private float vis(NormalizedLandmark n) { return n.visibility().orElse(0f); }

    private float mapX(float xNorm) {
        float x = isFrontFacing ? (1f - xNorm) : xNorm;
        return offX + x * imageWidth * scaleFactor;
    }

    private float mapY(float yNorm) { return offY + yNorm * imageHeight * scaleFactor; }

    // Draws the text label for a specific joint angle
    private void drawAngleLabel(Canvas c, List<NormalizedLandmark> lm,
                                int leftIdx, int rightIdx, String label, float value) {
        NormalizedLandmark L = lm.get(leftIdx), R = lm.get(rightIdx);
        NormalizedLandmark P = (vis(L) >= vis(R)) ? L : R;
        float x = mapX(P.x()), y = mapY(P.y()) - 20f;
        c.drawText(label + ": " + Math.round(value) + "°", x, y, txt);
    }
}

// Summary
// ✅ Draws Cobra Pose skeleton and key landmarks
// ✅ Displays spinal and elbow angles in real-time
// ✅ Shows hip-ground feedback and correctness status
// ✅ Supports mirrored preview for front camera
// ✅ Visualizes reasoning text when posture is incorrect
