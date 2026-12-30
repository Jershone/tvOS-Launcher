package com.techgenius.tvoslauncher;

import android.content.Context;
import java.io.*;
import java.net.*;
import org.json.*;

/** Minimal Pollinations.ai chat client (OpenAI-compatible endpoint). Key lives in prefs "assistant"/"pollinations_key". */
public class PollinationsClient {
    static final String ENDPOINT = "https://gen.pollinations.ai/v1/chat/completions";
    static final String MODEL = "openai";

    public static String key(Context c) { return c.getSharedPreferences("assistant", 0).getString("pollinations_key", ""); }

    public static String chat(String key, String system, String user) throws Exception {
        JSONArray msgs = new JSONArray()
            .put(new JSONObject().put("role", "system").put("content", system))
            .put(new JSONObject().put("role", "user").put("content", user));
        JSONObject body = new JSONObject().put("model", MODEL).put("messages", msgs).put("temperature", 0.2);
        HttpURLConnection c = (HttpURLConnection) new URL(ENDPOINT).openConnection();
        c.setRequestMethod("POST");
        c.setDoOutput(true);
        c.setConnectTimeout(15000);
        c.setReadTimeout(45000);
        c.setRequestProperty("Content-Type", "application/json");
        if (key != null && !key.isEmpty()) c.setRequestProperty("Authorization", "Bearer " + key);
        c.getOutputStream().write(body.toString().getBytes("UTF-8"));
        int code = c.getResponseCode();
        InputStream is = code < 400 ? c.getInputStream() : c.getErrorStream();
        BufferedReader br = new BufferedReader(new InputStreamReader(is, "UTF-8"));
        StringBuilder sb = new StringBuilder();
        String ln;
        while ((ln = br.readLine()) != null) sb.append(ln);
        if (code >= 400) throw new IOException("HTTP " + code + ": " + sb);
        return new JSONObject(sb.toString()).getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content");
    }

    /** Pulls the first JSON object out of a model reply (handles ```json fences). */
    public static JSONObject json(String s) throws JSONException {
        int a = s.indexOf('{'), b = s.lastIndexOf('}');
        if (a < 0 || b < a) throw new JSONException("No JSON in reply");
        return new JSONObject(s.substring(a, b + 1));
    }
}
