package com.techgenius.tvoslauncher;

import android.app.Activity;
import android.content.*;
import android.media.AudioManager;
import android.os.*;
import android.speech.*;
import java.io.*;
import java.net.*;
import java.util.ArrayList;
import org.json.JSONObject;

/**
 * Voice assistant: mic -> LLM proxy -> Tier 1 (direct intents) or Tier 2 (UI agent, TODO hook).
 * Proxy URL is stored in prefs "assistant" key "proxy". Proxy receives {"text": "..."} and
 * returns {"tool":"open_app|set_volume|open_url|ui_agent|say","arg":"..."}.
 * Usage from MainActivity: new Assistant(this).start();
 */
public class Assistant {
    private final Activity act;
    private final AssistantOverlay overlay;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private SpeechRecognizer sr;

    public Assistant(Activity a) { act = a; overlay = new AssistantOverlay(a); }

    public void start() {
        overlay.show(act);
        if (!SpeechRecognizer.isRecognitionAvailable(act)) { overlay.setText("Speech recognition not available"); return; }
        sr = SpeechRecognizer.createSpeechRecognizer(act);
        sr.setRecognitionListener(new RecognitionListener() {
            public void onReadyForSpeech(Bundle b) {}
            public void onBeginningOfSpeech() {}
            public void onRmsChanged(float rms) { overlay.setLevel(Math.max(0, Math.min(1, rms / 10f))); }
            public void onBufferReceived(byte[] b) {}
            public void onEndOfSpeech() { overlay.setText("Thinking..."); }
            public void onError(int e) { overlay.setText("Didn't catch that"); ui.postDelayed(overlay::hide, 1500); }
            public void onPartialResults(Bundle b) {}
            public void onEvent(int t, Bundle b) {}
            public void onResults(Bundle b) {
                ArrayList<String> r = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                if (r != null && !r.isEmpty()) handle(r.get(0));
            }
        });
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        sr.startListening(i);
    }

    private void handle(String text) {
        overlay.setText("\u201C" + text + "\u201D");
        new Thread(() -> {
            try {
                String proxy = act.getSharedPreferences("assistant", 0).getString("proxy", "");
                if (proxy.isEmpty()) { ui.post(() -> overlay.setText("Set the proxy URL first")); return; }
                HttpURLConnection c = (HttpURLConnection) new URL(proxy).openConnection();
                c.setRequestMethod("POST"); c.setDoOutput(true);
                c.setRequestProperty("Content-Type", "application/json");
                c.getOutputStream().write(new JSONObject().put("text", text).toString().getBytes("UTF-8"));
                BufferedReader br = new BufferedReader(new InputStreamReader(c.getInputStream()));
                StringBuilder sb = new StringBuilder(); String ln;
                while ((ln = br.readLine()) != null) sb.append(ln);
                JSONObject j = new JSONObject(sb.toString());
                ui.post(() -> run(j.optString("tool"), j.optString("arg")));
            } catch (Exception e) { ui.post(() -> overlay.setText("Error: " + e.getMessage())); }
        }).start();
    }

    private void run(String tool, String arg) {
        try {
            switch (tool) {
                case "open_app": {
                    Intent i = act.getPackageManager().getLeanbackLaunchIntentForPackage(arg);
                    if (i == null) i = act.getPackageManager().getLaunchIntentForPackage(arg);
                    if (i != null) act.startActivity(i);
                    break;
                }
                case "open_url": act.startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(arg)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); break;
                case "set_volume": {
                    AudioManager am = (AudioManager) act.getSystemService(Context.AUDIO_SERVICE);
                    int max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
                    am.setStreamVolume(AudioManager.STREAM_MUSIC, Math.max(0, Math.min(max, Integer.parseInt(arg) * max / 100)), AudioManager.FLAG_SHOW_UI);
                    break;
                }
                case "ui_agent": overlay.setText("On it..."); /* TODO: UiAgentService (AccessibilityService) */ return;
                default: overlay.setText(arg); return;
            }
            ui.postDelayed(overlay::hide, 600);
        } catch (Exception e) { overlay.setText("Error: " + e.getMessage()); }
    }
}
