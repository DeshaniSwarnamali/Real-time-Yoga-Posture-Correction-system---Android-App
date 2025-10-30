# Team2-Task16 — Real-Time Plank Pose Correction (Android) 

Real-time plank form coach for Android using MediaPipe Tasks – Pose Landmarker + CameraX.</br>
It detects 3D body landmarks, computes joint angles continuously, and classifies posture as Correct/Incorrect with on-screen overlay and voice feedback.</br>

https://ai.google.dev/edge/mediapipe/solutions/vision/pose_landmarker/android</br>


## ✨ Features ->

1. Live camera with CameraX (≥ 24 FPS on mid-range devices targeted)</br>
2. MediaPipe Pose Landmarker (LIVE_STREAM mode)</br>
3. 3D/2D landmarks for: shoulder, elbow, wrist, hip, knee, ankle/heel, foot index</br>
4. Angles (deg) computed every frame:</br>
5. Elbow: Shoulder → Elbow → Wrist</br>
6. Hip: Shoulder → Hip → Knee</br>
7. Heel/Ankle: Knee → Ankle(Heel) → Foot index</br>
8. Smoothing (moving average window 7) + visibility gating</br>
9. Classification & thresholds (all must pass):</br>
	- Elbow 165–180°
	- Hip 165–180°
	- Heel/Ankle 80–100°</b>
10. Hysteresis to avoid flicker (≥ 4 consecutive frames before switching state)</br>
11. Overlay: skeleton, angles, status pill (green/red), hint message</br>
12. Voice (TTS): “Correct Plank”, “Adjust hips”, “Straighten elbows”, etc.</br>
13. Graceful handling: low visibility, rotation, lifecycle, permission</br>


## 🧩 Tech Stack ->

- Android: minSdk 24, compileSdk 34
- Language: Java (UI/Camera/Logic)
- Camera: CameraX (Preview + ImageAnalysis, RGBA_8888)
- Pose: MediaPipe Tasks – Pose Landmarker (LIVE_STREAM)
- TTS: Android TextToSpeech
- UI: PreviewView + custom OverlayView (Canvas)


## 🧠 How It Works ->

1. Pipeline
	- CameraX ImageAnalysis outputs RGBA_8888 frames (single plane).
	- Convert to Bitmap → MPImage; pass to PoseLandmarker (LIVE_STREAM) via detectAsync.
	- Receive 33 landmarks (2D normalized + optional 3D/world).
	- Angles (deg) each frame:
		- angleDeg(A,B,C) using BA·BC with clamped cosine
		- Elbow: Shoulder–Elbow–Wrist
		- Hip: Shoulder–Hip–Knee
		- Heel/Ankle: Knee–Ankle(Heel)–Foot index
	- Smoothing: moving average (window 7) per joint.
	- Classification:
		- Correct if Elbow 165–180, Hip 165–180, Heel 80–100 simultaneously
		- Else Incorrect with reason: “Hips too high/low”, “Straighten elbows”, “Feet misaligned”
		- Hysteresis: require ≥ 4 consecutive frames to flip state
	- Overlay: draw skeleton lines + keypoints + live angle labels + status pill
	- TTS: announce on state transitions only, with ≥ 2.5 s cooldown


## 🎛️ Customization ->

1. Thresholds: change in PlankClassifier:
	- elbowOk = inRange(v, 165, 180)
	- hipOk = inRange(v, 165, 180)
	- heelOk = inRange(v, 80, 100)
2. Smoothing window: new AngleUtils.Smoother(7)
3. Hysteresis: consecutive frames to flip (4) in gate()
4. Voice: phrases and cooldown (2.5 s) in PlankClassifier + TTSHelper
