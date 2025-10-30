package com.example.task_16.pose;

// Purpose - A helper class to manage the MediaPipe Pose Landmarker model setup, configuration, and asynchronous detection.

import android.content.Context;

import com.google.mediapipe.framework.image.MPImage;
import com.google.mediapipe.tasks.core.BaseOptions;
import com.google.mediapipe.tasks.core.OutputHandler;
import com.google.mediapipe.tasks.vision.core.RunningMode;
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarker;
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarkerResult;

public class PlankLandmarkerHelper implements AutoCloseable {

    public interface ResultCb {
        void onResult(PoseLandmarkerResult result, MPImage input);
    }
    public interface ErrorCb {
        void onError(Exception e);
    }

    // Main MediaPipe object that performs pose detection.
    // Model asset name (pose landmark model)
    private final PoseLandmarker landmarker;

    public PlankLandmarkerHelper(
            Context context,
            String modelAssetName,
            float detConf, float trackConf, float presenceConf,
            ResultCb cb,
            ErrorCb errorCb
    ) {
        try {
            BaseOptions baseOptions = BaseOptions.builder()
                    .setModelAssetPath(modelAssetName)
                    .build();

            PoseLandmarker.PoseLandmarkerOptions.Builder opt =
                    PoseLandmarker.PoseLandmarkerOptions.builder()
                            .setBaseOptions(baseOptions)
                            // Confidence thresholds
                            .setMinPoseDetectionConfidence(detConf)
                            .setMinTrackingConfidence(trackConf)
                            .setMinPosePresenceConfidence(presenceConf)
                            .setNumPoses(1)
                            // RunningMode.LIVE_STREAM for real-time operation
                            .setRunningMode(RunningMode.LIVE_STREAM)
                            // Registers a ResultListener to handle results asynchronously.
                            .setResultListener(new OutputHandler.ResultListener<PoseLandmarkerResult, MPImage>() {
                                @Override
                                public void run(PoseLandmarkerResult result, MPImage input) {
                                    if (cb != null) cb.onResult(result, input);
                                }
                            })
                            // Callback interfaces for detection result and error handling.
                            .setErrorListener(e -> { if (errorCb != null) errorCb.onError(e); });

            landmarker = PoseLandmarker.createFromOptions(context, opt.build());
        } catch (Exception e) {
            throw new RuntimeException("Failed to init PoseLandmarker", e);
        }
    }

    // Sends each camera frame for detection with timestamp.
    public void detectAsync(MPImage mpImage, long timestampMs) {
        landmarker.detectAsync(mpImage, timestampMs);
    }

    // Releases MediaPipe resources when done.
    @Override
    public void close() {
        if (landmarker != null) landmarker.close();
    }
}

// Summary
//✅ Initializes and manages MediaPipe PoseLandmarker
//✅ Runs asynchronously for live camera frames
//✅ Delivers results to callback function for further processing