package com.example.task_16.ui;

// Purpose - Handles Text-to-Speech (TTS) feedback to verbally announce whether the user’s plank posture is correct or needs adjustment.

import android.content.Context;
import android.speech.tts.TextToSpeech;

import java.util.Locale;

public class TTSHelper implements TextToSpeech.OnInitListener {

    // Android’s TTS engine instance.
    private TextToSpeech tts;

    // Indicates whether TTS is initialized and ready.
    private boolean ready = false;
    public TTSHelper(Context c) { tts = new TextToSpeech(c, this); }

    // Called when TTS engine is ready. Sets language to US English.
    @Override public void onInit(int i) {
        if (i == TextToSpeech.SUCCESS) {
            tts.setLanguage(Locale.US);
            ready = true;
        }
    }

    // Speaks the provided text immediately (replaces any currently playing speech).
    public void speak(String s) {
        if (!ready || s == null) return;
        tts.stop();
        tts.speak(s, TextToSpeech.QUEUE_FLUSH, null, "plank-tts");
    }

    // Releases TTS resources when activity is destroyed.
    public void shutdown() { if (tts != null) tts.shutdown(); }
}

//Summary

//✅ Simple TTS wrapper
//✅ Ensures only one speech plays at a time
//✅ Used to announce feedback like “Correct Plank” or “Adjust hips”
