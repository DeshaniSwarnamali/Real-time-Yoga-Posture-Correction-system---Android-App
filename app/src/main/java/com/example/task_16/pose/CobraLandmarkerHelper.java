package com.example.task_16.pose;

// Purpose - A helper class to manage the MediaPipe Pose Landmarker model setup,
// configuration, and asynchronous detection specifically for the Cobra (Bhujangasana) pose.

import android.content.Context;
import android.util.Log;

import com.google.mediapipe.framework.image.MPImage;
import com.google.mediapipe.tasks.core.BaseOptions;
import com.google.mediapipe.tasks.core.OutputHandler;
import com.google.mediapipe.tasks.vision.core.RunningMode;
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarker;
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarkerResult;

public class CobraLandmarkerHelper implements AutoCloseable {

    // Callback interface to deliver pose landmark results back to the main activity.
    public interface ResultCb {
        void onResult(PoseLandmarkerResult result, MPImage input);
    }

    // Callback interface for error handling during pose detection.
    public interface ErrorCb {
        void onError(Exception e);
    }

    // The MediaPipe PoseLandmarker instance used for real-time pose estimation.
    private final PoseLandmarker landmarker;

    // Tag for logging debugging messages and errors.
    private static final String TAG = "CobraLandmarkerHelper";

    public CobraLandmarkerHelper(
            Context context,
            String modelAssetName,
            float detConf, float trackConf, float presenceConf,
            ResultCb cb,
            ErrorCb errorCb
    ) {
        try {
            // Base configuration of the model file.
            BaseOptions baseOptions = BaseOptions.builder()
                    .setModelAssetPath(modelAssetName)
                    .build();

            // Builder pattern used to configure MediaPipe PoseLandmarker options.
            PoseLandmarker.PoseLandmarkerOptions.Builder opt =
                    PoseLandmarker.PoseLandmarkerOptions.builder()
                            .setBaseOptions(baseOptions)
                            // Sets detection confidence (pose detection threshold)
                            .setMinPoseDetectionConfidence(detConf)
                            // Sets tracking confidence (stabilization)
                            .setMinTrackingConfidence(trackConf)
                            // Sets presence confidence (visibility threshold)
                            .setMinPosePresenceConfidence(presenceConf)
                            // Limit detection to one body pose
                            .setNumPoses(1)
                            // Real-time detection for continuous camera feed
                            .setRunningMode(RunningMode.LIVE_STREAM)
                            // Result listener for asynchronous callback handling
                            .setResultListener(new OutputHandler.ResultListener<PoseLandmarkerResult, MPImage>() {
                                @Override
                                public void run(PoseLandmarkerResult result, MPImage input) {
                                    if (cb != null) cb.onResult(result, input);
                                }
                            })
                            // Error listener for exception handling
                            .setErrorListener(e -> {
                                if (errorCb != null) errorCb.onError(e);
                            });

            // Instantiates the PoseLandmarker model with configured options.
            landmarker = PoseLandmarker.createFromOptions(context, opt.build());
        } catch (Exception e) {
            throw new RuntimeException("Failed to init Cobra PoseLandmarker", e);
        }
    }

    // Sends the current video frame for asynchronous pose landmark detection.
    // The timestamp keeps frames synchronized during streaming.
    public void detectAsync(MPImage mpImage, long timestampMs) {
        try {
            landmarker.detectAsync(mpImage, timestampMs);
        } catch (Exception e) {
            Log.e(TAG, "detectAsync failed", e);
        }
    }

    // Cleans up resources and releases model when the detector is no longer needed.
    @Override
    public void close() {
        if (landmarker != null) landmarker.close();
    }
}

// Summary
// ✅ Initializes and manages MediaPipe PoseLandmarker for Cobra Pose
// ✅ Performs real-time live stream detection
// ✅ Sends results and errors via callback interfaces
// ✅ Properly releases model resources to prevent memory leaks
