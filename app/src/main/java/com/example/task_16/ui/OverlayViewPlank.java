package com.example.task_16.ui;

// Purpose : This is a custom view that draws the detected body skeleton and posture evaluation (angles, labels, and text feedback)
// on top of the camera preview.

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;

import com.example.task_16.pose.PlankAngleUtils;
import com.example.task_16.pose.PlankClassifier;
import com.google.mediapipe.tasks.components.containers.NormalizedLandmark;
import com.google.mediapipe.tasks.vision.core.RunningMode;
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarkerResult;

import java.util.List;

public class OverlayViewPlank extends View {
    private final Paint sk = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint kp = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint txt = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pill = new Paint(Paint.ANTI_ALIAS_FLAG);

    private PoseLandmarkerResult results;
    private PlankClassifier.Status status;

    private float scaleFactor = 1f;
    private int imageWidth = 1, imageHeight = 1;
    private RunningMode runningMode = RunningMode.LIVE_STREAM;

    private float offX = 0f, offY = 0f;
    private boolean isFrontFacing = false;

    private static final int[][] SKELETON = new int[][]{
            {11,12}, {11,13}, {13,15}, {12,14}, {14,16},
            {11,23}, {12,24}, {23,24},
            {23,25}, {25,27}, {27,29}, {29,31},
            {24,26}, {26,28}, {28,30}, {30,32}
    };

    public OverlayViewPlank(Context c, @Nullable AttributeSet a) {
        super(c, a);
        sk.setStyle(Paint.Style.STROKE); sk.setStrokeWidth(6f);
        kp.setStyle(Paint.Style.FILL);   kp.setStrokeWidth(2f);
        txt.setTextSize(40f);
        pill.setStyle(Paint.Style.FILL);
    }

    public void clear() {
        results = null;
        invalidate();
    }

    public void setFrontFacing(boolean front) { this.isFrontFacing = front; }

    public void setPlankStatus(PlankClassifier.Status s) {
        this.status = s;
    }

    // Receives the MediaPipe results and image dimensions, recalculates scale, and triggers redraw.
    public void setResults(PoseLandmarkerResult res, int imgHeight, int imgWidth, RunningMode mode) {
        this.results = res;
        this.imageHeight = Math.max(1, imgHeight);
        this.imageWidth  = Math.max(1, imgWidth);
        this.runningMode = mode;
        computeScale();
        invalidate();
    }

    // Computes the scale factor to correctly map landmark positions from camera frame size to display size
    private void computeScale() {
        float vw = getWidth();
        float vh = getHeight();
        if (vw <= 0 || vh <= 0) { scaleFactor = 1f; offX = offY = 0f; return; }

        if (runningMode == RunningMode.LIVE_STREAM) {
            scaleFactor = Math.max(vw / imageWidth, vh / imageHeight);
        } else {
            scaleFactor = Math.min(vw / imageWidth, vh / imageHeight);
        }
        float scaledW = imageWidth * scaleFactor;
        float scaledH = imageHeight * scaleFactor;
        offX = (vw - scaledW) * 0.5f;
        offY = (vh - scaledH) * 0.5f;
    }

    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        computeScale();
    }

    // Draws
    @Override public void draw(Canvas canvas) {
        super.draw(canvas);
        if (results == null || results.landmarks().isEmpty()) return;
        // Color is determined by status.isCorrect.
        boolean ok = status != null && status.isCorrect;
        int col = ok ? 0xFF2ECC71 : 0xFFE74C3C;
        // Draw Skeleton connections.
        sk.setColor(col);
        // Draw Key points (joints).
        kp.setColor(col);
        // Text showing angles for elbow, hip, and heel.
        txt.setColor(0xFFFFFFFF);

        List<NormalizedLandmark> lm = results.landmarks().get(0);

        for (int[] e : SKELETON) {
            NormalizedLandmark a = lm.get(e[0]);
            NormalizedLandmark b = lm.get(e[1]);
            canvas.drawLine(mapX(a.x()), mapY(a.y()), mapX(b.x()), mapY(b.y()), sk);
        }

        for (NormalizedLandmark p : lm) {
            canvas.drawCircle(mapX(p.x()), mapY(p.y()), 7f, kp);
        }

        if (status != null) {
            drawAngleLabel(canvas, lm, PlankAngleUtils.L_ELBOW, PlankAngleUtils.R_ELBOW, "Elbow", status.elbow);
            drawAngleLabel(canvas, lm, PlankAngleUtils.L_HIP,   PlankAngleUtils.R_HIP,   "Hip",   status.hip);
            drawAngleLabel(canvas, lm, PlankAngleUtils.L_ANKLE, PlankAngleUtils.R_ANKLE, "Heel",  status.heel);

            // A colored pill at the top showing “Correct Plank” (green) or “Incorrect” (red).
            String pillText = ok ? "Correct Plank" : "Incorrect";
            pill.setColor(ok ? 0x882ECC71 : 0x88E74C3C);
            RectF r = new RectF(30, 30, 30 + 520, 120);
            canvas.drawRoundRect(r, 24, 24, pill);
            canvas.drawText(pillText, 50, 90, txt);
            if (!ok && status.reason != null) canvas.drawText(status.reason, 50, 185, txt);
        }
    }

    // Convert normalized landmark coordinates (0–1) to actual screen pixel coordinates.
    private float vis(NormalizedLandmark n) { return n.visibility().orElse(0f); }

    private float mapX(float xNorm) {
        float x = isFrontFacing ? (1f - xNorm) : xNorm;
        return offX + x * imageWidth * scaleFactor;
    }
    private float mapY(float yNorm) {
        return offY + yNorm * imageHeight * scaleFactor;
    }

    // Draws the angle value (e.g., “Hip: 170°”) near each joint.
    private void drawAngleLabel(Canvas c, List<NormalizedLandmark> lm,
                                int leftIdx, int rightIdx, String label, float value) {
        NormalizedLandmark L = lm.get(leftIdx), R = lm.get(rightIdx);
        NormalizedLandmark P = (vis(L) >= vis(R)) ? L : R;
        float x = mapX(P.x()), y = mapY(P.y()) - 20f;
        c.drawText(label + ": " + Math.round(value) + "°", x, y, txt);
    }
}

//Summary

//✅ Draws skeleton
//✅ Shows angle feedback (Elbow, Hip, Heel)
//✅ Shows correctness message with reason
//✅ Syncs with camera scaling