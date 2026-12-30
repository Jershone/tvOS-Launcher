package com.techgenius.tvoslauncher;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.graphics.*;
import android.net.Uri;
import android.view.*;
import android.widget.*;

/** Round "orb" assistant overlay: circle with looping video inside + greeting text. */
public class AssistantOverlay extends FrameLayout {
    private final OrbView orb;
    private final VideoView video;
    private final TextView label;
    private final FrameLayout circle;
    private ValueAnimator pulse;

    public AssistantOverlay(Context c) {
        super(c);
        setBackgroundColor(0xE6061A44);
        setClickable(true);
        setFocusable(true);

        int d = dp(c, 320);
        circle = new FrameLayout(c);
        orb = new OrbView(c);
        circle.addView(orb, new LayoutParams(d, d));

        video = new VideoView(c);
        circle.addView(video, new LayoutParams(d, d));
        video.setVisibility(GONE);
        circle.setClipToOutline(true);
        circle.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View v, Outline o) { o.setOval(0, 0, v.getWidth(), v.getHeight()); }
        });
        LayoutParams clp = new LayoutParams(d, d, Gravity.CENTER_HORIZONTAL | Gravity.TOP);
        clp.topMargin = dp(c, 90);
        addView(circle, clp);

        label = new TextView(c);
        label.setTextColor(Color.WHITE);
        label.setTextSize(30);
        label.setGravity(Gravity.CENTER);
        label.setText("I'm listening, Jershone...\nWhat's on your mind?");
        LayoutParams tlp = new LayoutParams(-1, -2, Gravity.CENTER_HORIZONTAL | Gravity.BOTTOM);
        tlp.bottomMargin = dp(c, 90);
        addView(label, tlp);
    }

    /** Optional: play a looping video inside the circle (file:// or http(s):// URI). */
    public void setVideo(Uri uri) {
        video.setVisibility(VISIBLE);
        video.setVideoURI(uri);
        video.setOnPreparedListener(mp -> { mp.setLooping(true); mp.setVolume(0, 0); video.start(); });
    }

    public void show(Activity a) {
        ViewGroup root = (ViewGroup) a.getWindow().getDecorView();
        if (getParent() == null) root.addView(this, new LayoutParams(-1, -1));
        setAlpha(0f); animate().alpha(1f).setDuration(250).start();
        pulse = ValueAnimator.ofFloat(0f, 1f);
        pulse.setDuration(1800); pulse.setRepeatCount(ValueAnimator.INFINITE); pulse.setRepeatMode(ValueAnimator.REVERSE);
        pulse.addUpdateListener(v -> { float f = 1f + 0.04f * (float) v.getAnimatedValue(); circle.setScaleX(f); circle.setScaleY(f); });
        pulse.start();
        requestFocus();
    }

    public void hide() {
        if (pulse != null) pulse.cancel();
        video.stopPlayback();
        animate().alpha(0f).setDuration(200).withEndAction(() -> {
            if (getParent() != null) ((ViewGroup) getParent()).removeView(this);
        }).start();
    }

    public void setText(String s) { label.setText(s); }

    /** Mic level 0..1 makes the orb breathe with your voice. */
    public void setLevel(float lvl) { float f = 1f + 0.08f * lvl; orb.setScaleX(f); orb.setScaleY(f); }

    @Override public boolean onKeyDown(int k, KeyEvent e) {
        if (k == KeyEvent.KEYCODE_BACK) { hide(); return true; }
        return super.onKeyDown(k, e);
    }

    static int dp(Context c, int v) { return (int) (v * c.getResources().getDisplayMetrics().density); }

    /** Blue-to-cyan diagonal gradient sphere like the Siri-style orb. */
    static class OrbView extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        OrbView(Context c) { super(c); }
        @Override protected void onDraw(Canvas cv) {
            float w = getWidth(), h = getHeight(), r = Math.min(w, h) / 2f;
            p.setShader(new LinearGradient(0, 0, w, h,
                new int[]{0xFF1A1FA8, 0xFF2459E8, 0xFF22C8E8, 0xFF3BF0D0},
                new float[]{0f, 0.45f, 0.75f, 1f}, Shader.TileMode.CLAMP));
            cv.drawCircle(w / 2, h / 2, r, p);
            p.setShader(new RadialGradient(w / 2, h / 2, r,
                new int[]{0x00000000, 0x66000000}, new float[]{0.7f, 1f}, Shader.TileMode.CLAMP));
            cv.drawCircle(w / 2, h / 2, r, p);
        }
    }
}
