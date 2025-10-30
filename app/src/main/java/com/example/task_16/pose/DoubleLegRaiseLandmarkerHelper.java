package com.example.task_16.pose;

// Purpose - A helper class to manage the MediaPipe Pose Landmarker model setup, configuration,
// and asynchronous detection specifically for the Double Leg Raise (Uttanapadasana) pose.

import android.content.Context;
import android.util.Log;

import com.google.mediapipe.framework.image.MPImage;
import com.google.mediapipe.tasks.core.BaseOptions;
import com.google.mediapipe.tasks.core.OutputHandler;
import com.google.mediapipe.tasks.vision.core.RunningMode;
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarker;
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarkerResult;

public class DoubleLegRaiseLandmarkerHelper implements AutoCloseable {

    // Callback interface to deliver pose landmark results back to the main activity.
    public interface ResultCb {
        void onResult(PoseLandmarkerResult result, MPImage input);
    }

    // Callback interface to handle detection or model errors.
    public interface ErrorCb {
        void onError(Exception e);
    }

    // The main MediaPipe object that performs real-time pose detection.
    private final PoseLandmarker landmarker;

    // Logging tag for debugging purposes.
    private static final String TAG = "DoubleLegRaiseLandmarker";

    public DoubleLegRaiseLandmarkerHelper(
            Context context,
            String modelAssetName,
            float detConf, float trackConf, float presenceConf,
            ResultCb cb,
            ErrorCb errorCb
    ) {
        try {
            // BaseOptions defines the model asset path and runtime behavior.
            BaseOptions baseOptions = BaseOptions.builder()
                    .setModelAssetPath(modelAssetName)
                    .build();

            // Configures the PoseLandmarker with thresholds and callbacks.
            PoseLandmarker.PoseLandmarkerOptions.Builder opt =
                    PoseLandmarker.PoseLandmarkerOptions.builder()
                            .setBaseOptions(baseOptions)
                            // Detection confidence threshold (min probability for detecting a person)
                            .setMinPoseDetectionConfidence(detConf)
                            // Tracking confidence threshold (to stabilize tracking)
                            .setMinTrackingConfidence(trackConf)
                            // Pose presence confidence threshold (for pose landmark visibility)
                            .setMinPosePresenceConfidence(presenceConf)
                            // Only one person is tracked for this use case
                            .setNumPoses(1)
                            // RunningMode.LIVE_STREAM enables real-time continuous detection
                            .setRunningMode(RunningMode.LIVE_STREAM)
                            // Receives asynchronous results for each frame
                            .setResultListener(new OutputHandler.ResultListener<PoseLandmarkerResult, MPImage>() {
                                @Override
                                public void run(PoseLandmarkerResult result, MPImage input) {
                                    if (cb != null) cb.onResult(result, input);
                                }
                            })
                            // Handles runtime errors and exceptions gracefully
                            .setErrorListener(e -> {
                                if (errorCb != null) errorCb.onError(e);
                            });

            // Creates and initializes the PoseLandmarker model with the configured options.
            landmarker = PoseLandmarker.createFromOptions(context, opt.build());
        } catch (Exception e) {
            throw new RuntimeException("Failed to init Double Leg Raise PoseLandmarker", e);
        }
    }

    // Sends each camera frame (MPImage) for asynchronous pose detection.
    // The timestamp is used to maintain frame order in live stream mode.
    public void detectAsync(MPImage mpImage, long timestampMs) {
        try {
            landmarker.detectAsync(mpImage, timestampMs);
        } catch (Exception e) {
            Log.e(TAG, "detectAsync failed", e);
        }
    }

    // Releases MediaPipe and model resources when detection is stopped.
    @Override
    public void close() {
        if (landmarker != null) landmarker.close();
    }
}

// Summary
// ✅ Initializes and manages MediaPipe PoseLandmarker for Double Leg Raise
// ✅ Processes live camera frames asynchronously
// ✅ Returns results through callbacks for real-time classification
// ✅ Handles detection errors gracefully
