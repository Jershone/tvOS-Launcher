package com.techgenius.tvoslauncher;

import android.app.Activity;
import android.content.*;
import android.content.pm.ResolveInfo;
import android.media.AudioManager;
import android.net.Uri;
import android.os.*;
import android.speech.*;
import android.widget.Toast;
import java.io.File;
import java.util.ArrayList;
import org.json.JSONObject;

/**
 * Voice assistant: mic -> Pollinations AI -> Tier 1 (direct intents) or Tier 2 (UiAgentService).
 * Optional: put a looping video at /sdcard/assistant_orb.mp4 to play inside the circle.
 */
public class Assistant {
    private final Activity act;
    private final Runnable onClose;
    private final AssistantOverlay overlay;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private SpeechRecognizer sr;

    public Assistant(Activity a, Runnable onClose) {
        act = a;
        this.onClose = onClose;
        overlay = new AssistantOverlay(a);
        File v = new File(Environment.getExternalStorageDirectory(), "assistant_orb.mp4");
        if (v.exists()) overlay.setVideo(Uri.fromFile(v));
    }

    private void close(long delay) {
        ui.postDelayed(new Runnable() { public void run() { overlay.hide(); if (onClose != null) onClose.run(); } }, delay);
    }

    public void start() {
        overlay.show(act);
        if (!SpeechRecognizer.isRecognitionAvailable(act)) { overlay.setText("No speech recognizer on this device"); close(2500); return; }
        sr = SpeechRecognizer.createSpeechRecognizer(act);
        sr.setRecognitionListener(new RecognitionListener() {
            public void onReadyForSpeech(Bundle b) {}
            public void onBeginningOfSpeech() {}
            public void onRmsChanged(float rms) { overlay.setLevel(Math.max(0, Math.min(1, rms / 10f))); }
            public void onBufferReceived(byte[] b) {}
            public void onEndOfSpeech() { overlay.setText("Thinking..."); }
            public void onError(int e) { overlay.setText("Didn't catch that"); close(1500); }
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

    private String system() {
        StringBuilder apps = new StringBuilder();
        Intent q = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
        int n = 0;
        for (ResolveInfo ri : act.getPackageManager().queryIntentActivities(q, 0)) {
            if (n++ > 80) break;
            apps.append(ri.loadLabel(act.getPackageManager())).append('=').append(ri.activityInfo.packageName).append("; ");
        }
        return "You are the voice assistant of an Android TV launcher. The user is Jershone. Reply ONLY with JSON {\"tool\":\"...\",\"arg\":\"...\"}. "
            + "Tools: open_app (arg = package name), open_url (arg = url), set_volume (arg = 0-100), say (arg = short spoken-style answer), "
            + "ui_agent (arg = the full goal; use ONLY when the task needs tapping or typing inside an app, like playing a show). "
            + "Use a simple tool when one call finishes the job. Installed apps: " + apps;
    }

    private void handle(final String text) {
        overlay.setText("\u201C" + text + "\u201D");
        new Thread(new Runnable() {
            public void run() {
                try {
                    final String key = PollinationsClient.key(act);
                    final JSONObject j = PollinationsClient.json(PollinationsClient.chat(key, system(), text));
                    ui.post(new Runnable() { public void run() { Assistant.this.run(j.optString("tool"), j.optString("arg"), key); } });
                } catch (final Exception e) {
                    ui.post(new Runnable() { public void run() { overlay.setText("Error: " + e.getMessage()); close(3000); } });
                }
            }
        }).start();
    }

    private void run(String tool, final String arg, final String key) {
        try {
            switch (tool) {
                case "open_app": {
                    Intent i = act.getPackageManager().getLeanbackLaunchIntentForPackage(arg);
                    if (i == null) i = act.getPackageManager().getLaunchIntentForPackage(arg);
                    if (i != null) act.startActivity(i);
                    break;
                }
                case "open_url": act.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(arg)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); break;
                case "set_volume": {
                    AudioManager am = (AudioManager) act.getSystemService(Context.AUDIO_SERVICE);
                    int max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
                    am.setStreamVolume(AudioManager.STREAM_MUSIC, Math.max(0, Math.min(max, Integer.parseInt(arg.replaceAll("[^0-9]", "")) * max / 100)), AudioManager.FLAG_SHOW_UI);
                    break;
                }
                case "ui_agent": {
                    if (!UiAgentService.ready()) { overlay.setText("Turn on 'tvOS Launcher - AI Agent' in Accessibility settings"); close(4000); return; }
                    final Context app = act.getApplicationContext();
                    overlay.setText("On it...");
                    close(500);
                    ui.postDelayed(new Runnable() { public void run() {
                        UiAgentService.run(arg, key, new UiAgentService.Status() {
                            public void on(final String s) { ui.post(new Runnable() { public void run() { Toast.makeText(app, s, Toast.LENGTH_SHORT).show(); } }); }
                        });
                    } }, 900);
                    return;
                }
                default: overlay.setText(arg); close(4000); return;
            }
            close(600);
        } catch (Exception e) { overlay.setText("Error: " + e.getMessage()); close(3000); }
    }
}
