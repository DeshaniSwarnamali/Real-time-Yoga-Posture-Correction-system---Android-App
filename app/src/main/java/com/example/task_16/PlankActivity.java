package com.example.task_16;

import android.Manifest;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.os.Bundle;
import android.os.SystemClock;
import android.widget.ImageButton;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.OptIn;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ExperimentalGetImage;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.ImageProxy;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;

import com.example.task_16.pose.PlankClassifier;
import com.example.task_16.pose.PlankLandmarkerHelper;
import com.example.task_16.ui.OverlayViewPlank;
import com.example.task_16.ui.TTSHelper;
import com.google.common.util.concurrent.ListenableFuture;
import com.google.mediapipe.framework.image.BitmapImageBuilder;
import com.google.mediapipe.framework.image.MPImage;
import com.google.mediapipe.tasks.vision.core.RunningMode;
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarkerResult;

import java.nio.ByteBuffer;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/*
  Purpose: This activity captures camera frames, runs MediaPipe pose detection
           for plank posture, classifies the pose, and provides feedback via
           overlay and text-to-speech (TTS).
*/
public class PlankActivity extends AppCompatActivity {

    // UI elements
    private PreviewView previewView;             // Camera preview
    private OverlayViewPlank overlay;            // Custom overlay to draw skeleton & feedback
    private ImageButton btnSwitchCamera;         // Button to switch front/back camera

    // Pose processing & classification
    private PlankLandmarkerHelper landmarkerHelper; // Handles MediaPipe pose detection
    private ExecutorService analysisExecutor;       // Background thread for analysis
    private TTSHelper tts;                          // Text-to-speech for feedback
    private PlankClassifier classifier;             // Plank pose classifier

    // Camera handling
    private ProcessCameraProvider cameraProvider;
    private boolean useFrontCamera = false;

    // Camera permission handler
    private final ActivityResultLauncher<String> camPermission =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) startCamera();
                else Toast.makeText(this, "Camera permission denied", Toast.LENGTH_LONG).show();
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main_plank);

        // Initialize UI
        previewView = findViewById(R.id.previewView);
        overlay = findViewById(R.id.overlay);
        btnSwitchCamera = findViewById(R.id.btnSwitchCamera);

        // Initialize helpers
        tts = new TTSHelper(this);
        classifier = new PlankClassifier();

        // Initialize MediaPipe landmarker
        landmarkerHelper = new PlankLandmarkerHelper(
                this,
                "pose_landmarker_full.task",
                0.5f, 0.5f, 0.5f,
                (PoseLandmarkerResult result, MPImage input) -> {
                    // classify pose and update overlay on UI thread
                    PlankClassifier.Status status = classifier.update(result);
                    runOnUiThread(() -> {
                        overlay.setPlankStatus(status);
                        overlay.setResults(result, input.getHeight(), input.getWidth(), RunningMode.LIVE_STREAM);
                        String phrase = classifier.consumeAnnouncement();
                        if (phrase != null) tts.speak(phrase);
                    });
                },
                e -> runOnUiThread(() ->
                        Toast.makeText(PlankActivity.this, "Pose error: " + e.getMessage(), Toast.LENGTH_SHORT).show())
        );

        analysisExecutor = Executors.newSingleThreadExecutor();

        // 🔄 Switch camera button logic
        btnSwitchCamera.setOnClickListener(v -> {
            useFrontCamera = !useFrontCamera;
            Toast.makeText(this,
                    useFrontCamera ? "Switched to Front Camera" : "Switched to Back Camera",
                    Toast.LENGTH_SHORT).show();
            bindCamera();
        });

        // Request camera permission if not granted
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED) startCamera();
        else camPermission.launch(Manifest.permission.CAMERA);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        // release resources
        if (landmarkerHelper != null) landmarkerHelper.close();
        if (tts != null) tts.shutdown();
        if (analysisExecutor != null) analysisExecutor.shutdown();
    }

    // Start camera and bind lifecycle
    private void startCamera() {
        ListenableFuture<ProcessCameraProvider> cameraProviderFuture =
                ProcessCameraProvider.getInstance(this);

        cameraProviderFuture.addListener(() -> {
            try {
                cameraProvider = cameraProviderFuture.get();
                bindCamera();
            } catch (Exception e) {
                Toast.makeText(this, "Camera init error: " + e.getMessage(), Toast.LENGTH_SHORT).show();
            }
        }, ContextCompat.getMainExecutor(this));
    }

    // Bind preview and analysis pipeline to camera
    private void bindCamera() {
        if (cameraProvider == null) return;

        try {
            cameraProvider.unbindAll(); // ⚠️ important to unbind previous use

            // Camera preview
            Preview preview = new Preview.Builder().build();
            preview.setSurfaceProvider(previewView.getSurfaceProvider());

            // Image analysis for pose detection
            ImageAnalysis analysis = new ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                    .build();
            analysis.setAnalyzer(analysisExecutor, new FrameAnalyzer());

            // Choose camera lens
            CameraSelector selector = useFrontCamera
                    ? new CameraSelector.Builder().requireLensFacing(CameraSelector.LENS_FACING_FRONT).build()
                    : new CameraSelector.Builder().requireLensFacing(CameraSelector.LENS_FACING_BACK).build();

            // Delay slightly before binding to avoid camera conflicts
            previewView.postDelayed(() -> {
                try {
                    cameraProvider.bindToLifecycle(this, selector, preview, analysis);
                    overlay.setFrontFacing(useFrontCamera);
                } catch (Exception e) {
                    Toast.makeText(this, "Camera bind error: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                }
            }, 150);

        } catch (Exception e) {
            Toast.makeText(this, "Camera bind failed: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private int frameCount = 0; // used to skip every other frame for efficiency

    // Analyzer for camera frames
    @OptIn(markerClass = ExperimentalGetImage.class)
    private class FrameAnalyzer implements ImageAnalysis.Analyzer {
        @Override
        public void analyze(ImageProxy image) {
            try {
                // Skip every other frame to reduce CPU usage
                if ((frameCount++ & 1) == 1) { image.close(); return; }

                // Convert ImageProxy to Bitmap
                final int w = image.getWidth();
                final int h = image.getHeight();
                ByteBuffer buf = image.getPlanes()[0].getBuffer();
                buf.rewind();
                Bitmap bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                bitmap.copyPixelsFromBuffer(buf);

                // Rotate according to device orientation
                int rotationDeg = image.getImageInfo().getRotationDegrees();
                Matrix mx = new Matrix();
                mx.postRotate(rotationDeg);
                Bitmap rotated = Bitmap.createBitmap(bitmap, 0, 0, w, h, mx, true);

                // Convert Bitmap to MPImage and detect asynchronously
                MPImage mpImage = new BitmapImageBuilder(rotated).build();
                long ts = SystemClock.uptimeMillis();
                landmarkerHelper.detectAsync(mpImage, ts);

            } catch (Exception ex) {
                // optionally log ex
            } finally {
                image.close(); // always close image
            }
        }
    }
}

/*
  Summary:
  - Captures live camera frames for Plank exercise.
  - Processes frames with MediaPipe Pose Landmarker.
  - Classifies posture using PlankClassifier.
  - Provides real-time visual overlay and TTS feedback.
  - Allows switching between front and back camera.
*/
