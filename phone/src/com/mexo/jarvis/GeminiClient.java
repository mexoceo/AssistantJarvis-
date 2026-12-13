package com.mexo.jarvis;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/** Minimal Gemini API client (free tier). Key is supplied by the user in Settings. */
public class GeminiClient {

    public interface Callback {
        void onResult(String text);
        void onError(String message);
    }

    private static final String[] MODELS = {"gemini-2.5-flash", "gemini-2.0-flash"};

    public static void ask(final String apiKey, final String question, final Callback cb) {
        new Thread(() -> {
            String lastError = "Network error";
            for (String model : MODELS) {
                try {
                    String answer = callModel(apiKey, model, question);
                    if (answer != null && !answer.trim().isEmpty()) {
                        cb.onResult(answer.trim());
                        return;
                    }
                    lastError = "Empty reply from Gemini";
                } catch (Exception e) {
                    lastError = e.getMessage() == null ? "Network error" : e.getMessage();
                    // 404 = model not available for this key, try the next model.
                    if (!lastError.contains("404")) break;
                }
            }
            cb.onError(lastError);
        }).start();
    }

    private static String callModel(String apiKey, String model, String question) throws Exception {
        URL url = new URL("https://generativelanguage.googleapis.com/v1beta/models/"
                + model + ":generateContent");
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestMethod("POST");
        conn.setConnectTimeout(20000);
        conn.setReadTimeout(60000);
        conn.setDoOutput(true);
        conn.setRequestProperty("Content-Type", "application/json");
        conn.setRequestProperty("x-goog-api-key", apiKey);

        String system = "You are JARVIS, a smart personal assistant. "
                + "Reply short and clear (2-4 lines unless asked for detail). "
                + "If the user writes Hinglish (Hindi in Roman script), reply in simple Hinglish. "
                + "If the user writes English, reply in English. "
                + "Never invent facts; if unsure, say so plainly.";

        JSONObject body = new JSONObject();
        JSONObject sys = new JSONObject();
        sys.put("parts", new JSONArray().put(new JSONObject().put("text", system)));
        body.put("systemInstruction", sys);
        JSONObject content = new JSONObject();
        content.put("role", "user");
        content.put("parts", new JSONArray().put(new JSONObject().put("text", question)));
        body.put("contents", new JSONArray().put(content));

        try (OutputStream os = conn.getOutputStream()) {
            os.write(body.toString().getBytes(StandardCharsets.UTF_8));
        }

        int code = conn.getResponseCode();
        InputStream in = code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream();
        StringBuilder sb = new StringBuilder();
        if (in != null) {
            try (BufferedReader br = new BufferedReader(
                    new InputStreamReader(in, StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) sb.append(line);
            }
        }
        if (code < 200 || code >= 300) {
            if (code == 400 || code == 403) {
                throw new Exception(code + " API key galat hai ya band hai. Settings me sahi Gemini key dalo.");
            }
            if (code == 429) {
                throw new Exception("429 Free limit khatam ho gayi hai, thodi der baad try karo.");
            }
            throw new Exception(code + " Gemini error: " + sb.toString());
        }
        JSONObject root = new JSONObject(sb.toString());
        JSONArray candidates = root.optJSONArray("candidates");
        if (candidates == null || candidates.length() == 0) return null;
        JSONObject first = candidates.optJSONObject(0);
        if (first == null) return null;
        JSONObject c = first.optJSONObject("content");
        if (c == null) return null;
        JSONArray parts = c.optJSONArray("parts");
        if (parts == null) return null;
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < parts.length(); i++) {
            JSONObject p = parts.optJSONObject(i);
            if (p != null) out.append(p.optString("text", ""));
        }
        return out.toString();
    }
}
