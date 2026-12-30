package com.techgenius.tvoslauncher;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.os.Bundle;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.ArrayList;
import org.json.JSONObject;

/** Tier 2: operates other apps like a user (reads the screen, asks the AI for the next step, clicks/types). */
public class UiAgentService extends AccessibilityService {
    static volatile UiAgentService inst;
    private static volatile boolean running;

    public interface Status { void on(String s); }

    static final String SYS = "You operate an Android TV by reading its accessibility tree. Each step reply ONLY with JSON "
        + "{\"action\":\"...\",\"arg\":\"...\"}. Actions: click (arg = node index like 12), type (arg = text for the focused or first text field), "
        + "scroll (arg = down or up), back, home, open_app (arg = package name), wait, done (arg = short message). "
        + "Never type passwords or payment details. If a sign-in is required reply done with 'Please sign in first'. "
        + "If asked 'Who's watching' choose the profile named Jershone. Prefer the fewest steps.";

    @Override protected void onServiceConnected() { inst = this; }
    @Override public boolean onUnbind(Intent i) { inst = null; return super.onUnbind(i); }
    @Override public void onAccessibilityEvent(AccessibilityEvent e) {}
    @Override public void onInterrupt() { running = false; }

    public static boolean ready() { return inst != null; }
    public static void stop() { running = false; }

    public static void run(final String goal, final String key, final Status st) {
        final UiAgentService s = inst;
        if (s == null) { st.on("Enable the AI agent in Accessibility settings"); return; }
        if (running) return;
        running = true;
        new Thread(new Runnable() {
            public void run() {
                try { s.loop(goal, key, st); }
                catch (Exception e) { st.on("Error: " + e.getMessage()); }
                finally { running = false; }
            }
        }).start();
    }

    private void loop(String goal, String key, Status st) throws Exception {
        StringBuilder hist = new StringBuilder();
        for (int step = 0; step < 15 && running; step++) {
            ArrayList<AccessibilityNodeInfo> nodes = new ArrayList<>();
            String screen = dump(nodes);
            String reply = PollinationsClient.chat(key, SYS, "Goal: " + goal + "\nActions so far:\n" + hist + "\nScreen:\n" + screen);
            JSONObject j = PollinationsClient.json(reply);
            String a = j.optString("action"), arg = j.optString("arg");
            if (a.equals("done")) { st.on(arg.isEmpty() ? "Done" : arg); return; }
            st.on("Step " + (step + 1) + ": " + a + " " + arg);
            exec(a, arg, nodes);
            hist.append(step + 1).append(". ").append(a).append(' ').append(arg).append('\n');
            Thread.sleep(1800);
        }
        st.on("Stopped");
    }

    private String dump(ArrayList<AccessibilityNodeInfo> nodes) {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return "(screen not readable)";
        StringBuilder sb = new StringBuilder("package: " + root.getPackageName() + "\n");
        walk(root, nodes, sb, 0);
        return sb.toString();
    }

    private void walk(AccessibilityNodeInfo n, ArrayList<AccessibilityNodeInfo> nodes, StringBuilder sb, int depth) {
        if (n == null || depth > 25 || nodes.size() > 150) return;
        CharSequence t = n.getText(), d = n.getContentDescription();
        boolean has = (t != null && t.length() > 0) || (d != null && d.length() > 0);
        if (n.isVisibleToUser() && (has || n.isClickable() || n.isEditable() || n.isScrollable())) {
            sb.append('[').append(nodes.size()).append("] ").append(t == null ? "" : t).append(" | ").append(d == null ? "" : d)
              .append(n.isClickable() ? " (clickable)" : "").append(n.isFocused() ? " (focused)" : "")
              .append(n.isEditable() ? " (input)" : "").append(n.isScrollable() ? " (scrollable)" : "").append('\n');
            nodes.add(n);
        }
        for (int i = 0; i < n.getChildCount(); i++) walk(n.getChild(i), nodes, sb, depth + 1);
    }

    private void exec(String a, String arg, ArrayList<AccessibilityNodeInfo> nodes) {
        try {
            switch (a) {
                case "click": {
                    AccessibilityNodeInfo n = nodes.get(Integer.parseInt(arg.replaceAll("[^0-9]", "")));
                    for (AccessibilityNodeInfo p = n; p != null; p = p.getParent()) {
                        if (p.isClickable()) { p.performAction(AccessibilityNodeInfo.ACTION_CLICK); return; }
                    }
                    n.performAction(AccessibilityNodeInfo.ACTION_FOCUS);
                    n.performAction(AccessibilityNodeInfo.ACTION_CLICK);
                    break;
                }
                case "type": {
                    AccessibilityNodeInfo in = null;
                    AccessibilityNodeInfo root = getRootInActiveWindow();
                    if (root != null) in = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
                    if (in == null) for (AccessibilityNodeInfo n : nodes) if (n.isEditable()) { in = n; break; }
                    if (in == null || in.isPassword()) return;
                    Bundle b = new Bundle();
                    b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, arg);
                    in.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, b);
                    break;
                }
                case "scroll":
                    for (AccessibilityNodeInfo n : nodes) if (n.isScrollable()) {
                        n.performAction(arg.equals("up") ? AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD : AccessibilityNodeInfo.ACTION_SCROLL_FORWARD);
                        break;
                    }
                    break;
                case "back": performGlobalAction(GLOBAL_ACTION_BACK); break;
                case "home": performGlobalAction(GLOBAL_ACTION_HOME); break;
                case "open_app": {
                    Intent i = getPackageManager().getLeanbackLaunchIntentForPackage(arg);
                    if (i == null) i = getPackageManager().getLaunchIntentForPackage(arg);
                    if (i != null) { i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); startActivity(i); }
                    break;
                }
                default: break;
            }
        } catch (Exception ignored) {}
    }
}
