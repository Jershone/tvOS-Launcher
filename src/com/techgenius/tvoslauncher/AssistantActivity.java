package com.techgenius.tvoslauncher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.EditText;

/** Entry point: opens from the remote's voice/assist button, the app grid, or the Button Mapper. */
public class AssistantActivity extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        tryEnableAgent(this);
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO}, 1);
        } else proceed();
    }

    @Override public void onRequestPermissionsResult(int rc, String[] p, int[] r) {
        if (r.length > 0 && r[0] == PackageManager.PERMISSION_GRANTED) proceed(); else finish();
    }

    private void proceed() {
        if (PollinationsClient.key(this).isEmpty()) askKey(); else launch();
    }

    private void launch() {
        new Assistant(this, new Runnable() { public void run() { finish(); } }).start();
    }

    private void askKey() {
        final EditText et = new EditText(this);
        et.setHint("sk_... from enter.pollinations.ai");
        new AlertDialog.Builder(this).setTitle("Pollinations API key").setView(et)
            .setPositiveButton("Save", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) {
                    getSharedPreferences("assistant", 0).edit().putString("pollinations_key", et.getText().toString().trim()).apply();
                    launch();
                }
            })
            .setNegativeButton("Cancel", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) { finish(); }
            }).setCancelable(false).show();
    }

    /** Works when WRITE_SECURE_SETTINGS was granted via ADB during the launcher setup. */
    static void tryEnableAgent(Context c) {
        if (UiAgentService.ready()) return;
        try {
            String me = c.getPackageName() + "/" + UiAgentService.class.getName();
            String cur = Settings.Secure.getString(c.getContentResolver(), "enabled_accessibility_services");
            if (cur == null) cur = "";
            if (!cur.contains(me)) {
                Settings.Secure.putString(c.getContentResolver(), "enabled_accessibility_services", cur.isEmpty() ? me : cur + ":" + me);
                Settings.Secure.putString(c.getContentResolver(), "accessibility_enabled", "1");
            }
        } catch (Exception ignored) {}
    }
}
