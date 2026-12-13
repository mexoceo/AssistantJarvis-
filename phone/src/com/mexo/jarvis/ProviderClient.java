package com.mexo.jarvis;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/** Optional providers: any OpenAI-compatible chat endpoint (Groq,
 *  OpenRouter, Ollama/LM Studio on LAN, etc.) and Boson Higgs TTS 3.1.
 *  Keys are supplied by the user in Settings and kept in SecureStore. */
public class ProviderClient {

    public interface Callback {
        void onResult(String text);
        void onError(String message);
    }

    public interface FileCallback {
        void onResult(File file);
        void onError(String message);
    }

    public static void askOpenAiCompatible(final String endpoint, final String apiKey,
                                           final String model, final String question,
                                           final String memoryContext,
                                           final Callback cb) {
        new Thread(() -> {
            HttpURLConnection conn = null;
            try {
                String base = endpoint == null ? "" : endpoint.trim();
                while (base.endsWith("/")) base = base.substring(0, base.length() - 1);
                String urlText = base.endsWith("/chat/completions")
                        ? base : base + "/chat/completions";
                JSONObject body = new JSONObject();
                body.put("model", model);
                JSONArray messages = new JSONArray();
                JSONObject system = new JSONObject();
                system.put("role", "system");
                system.put("content", "You are JARVIS, Mexo's personal assistant. "
                        + "Tumhe Mexo ne banaya hai; koi poochhe kisne banaya to hamesha bolo: "
                        + "\"Mujhe Mexo ne banaya hai, Sir. Main Mexo ka personal JARVIS hu.\" "
                        + "Reply in short Hinglish, bolne layak. "
                        + (memoryContext == null ? "" : memoryContext));
                messages.put(system);
                JSONObject user = new JSONObject();
                user.put("role", "user");
                user.put("content", question);
                messages.put(user);
                body.put("messages", messages);
                body.put("temperature", 0.6);

                conn = (HttpURLConnection) new URL(urlText).openConnection();
                conn.setRequestMethod("POST");
                conn.setConnectTimeout(10000);
                conn.setReadTimeout(60000);
                conn.setDoOutput(true);
                conn.setRequestProperty("Content-Type", "application/json");
                if (apiKey != null && !apiKey.trim().isEmpty()) {
                    conn.setRequestProperty("Authorization", "Bearer " + apiKey.trim());
                }
                try (OutputStream os = conn.getOutputStream()) {
                    os.write(body.toString().getBytes(StandardCharsets.UTF_8));
                }
                int code = conn.getResponseCode();
                String response = readAll(code >= 200 && code < 300
                        ? conn.getInputStream() : conn.getErrorStream());
                if (code < 200 || code >= 300) {
                    cb.onError("Provider error " + code + ". Endpoint/model/key check karo.");
                    return;
                }
                JSONObject root = new JSONObject(response);
                JSONArray choices = root.optJSONArray("choices");
                if (choices == null || choices.length() == 0) {
                    cb.onError("Provider ne khaali jawab diya.");
                    return;
                }
                JSONObject message = choices.getJSONObject(0).optJSONObject("message");
                String text = message == null ? "" : message.optString("content", "");
                if (text.trim().isEmpty()) cb.onError("Provider ne khaali jawab diya.");
                else cb.onResult(text.trim());
            } catch (Exception e) {
                cb.onError("Provider se connect nahi hua. Endpoint aur internet check karo.");
            } finally {
                if (conn != null) conn.disconnect();
            }
        }).start();
    }

    /** Higgs TTS 3.1: expressive streaming-capable TTS via Boson API.
     *  New accounts get trial credit; after that it is paid per character,
     *  so JARVIS only uses it when the user saves their own Boson key. */
    public static void synthesizeHiggs(final Context ctx, final String apiKey,
                                       final String voice, final String text,
                                       final String emotion, final FileCallback cb) {
        new Thread(() -> {
            HttpURLConnection conn = null;
            try {
                String input = text;
                if (emotion != null && !emotion.isEmpty()
                        && !"neutral".equals(emotion)) {
                    input = "<|emotion:" + emotion + "|> " + text;
                }
                JSONObject body = new JSONObject();
                body.put("model", "higgs-tts-3.1");
                body.put("input", input);
                body.put("voice", voice == null || voice.isEmpty() ? "murdock" : voice);
                body.put("response_format", "mp3");

                conn = (HttpURLConnection) new URL(
                        "https://api.boson.ai/v1/audio/speech").openConnection();
                conn.setRequestMethod("POST");
                conn.setConnectTimeout(10000);
                conn.setReadTimeout(60000);
                conn.setDoOutput(true);
                conn.setRequestProperty("Content-Type", "application/json");
                conn.setRequestProperty("Authorization", "Bearer " + apiKey.trim());
                try (OutputStream os = conn.getOutputStream()) {
                    os.write(body.toString().getBytes(StandardCharsets.UTF_8));
                }
                int code = conn.getResponseCode();
                if (code < 200 || code >= 300) {
                    String err = readAll(conn.getErrorStream());
                    cb.onError("Higgs voice error " + code
                            + (err.toLowerCase(Locale.ROOT).contains("credit")
                            ? " — trial credit khatam ho sakta hai." : "."));
                    return;
                }
                File out = new File(ctx.getCacheDir(),
                        "jarvis-higgs-" + System.currentTimeMillis() + ".mp3");
                try (InputStream in = conn.getInputStream();
                     FileOutputStream fos = new FileOutputStream(out)) {
                    byte[] buf = new byte[8192];
                    int n;
                    while ((n = in.read(buf)) > 0) fos.write(buf, 0, n);
                }
                if (out.length() < 200) {
                    cb.onError("Higgs voice khaali aayi.");
                } else {
                    cb.onResult(out);
                }
            } catch (Exception e) {
                cb.onError("Higgs voice se connect nahi hua.");
            } finally {
                if (conn != null) conn.disconnect();
            }
        }).start();
    }

    /** Lightweight emotion read from words (tone itself needs a realtime
     *  model; Gemini Live mode handles that path). */
    public static String detectEmotion(String text) {
        if (text == null) return "neutral";
        String s = " " + text.toLowerCase(Locale.ROOT) + " ";
        if (containsAny(s, "gussa", "angry", "pareshan", "upset", "frustrat",
                "thak gaya", "thak gayi", "tension", "stress", "bura lag",
                "nahi ho raha", "fail")) return "frustration";
        if (containsAny(s, "udaas", "sad", "rona", "akela", "lonely", "dukh")) return "sadness";
        if (containsAny(s, "khush", "happy", "badhiya", "great", "awesome",
                "maza", "haha", "😂", "🔥")) return "enthusiasm";
        if (containsAny(s, "jaldi", "urgent", "turant", "emergency")) return "urgency";
        if (containsAny(s, "darr", "scared", "dar lag", "ghabra")) return "fear";
        return "neutral";
    }

    private static boolean containsAny(String s, String... needles) {
        for (String n : needles) if (s.contains(n)) return true;
        return false;
    }

    private static String readAll(InputStream in) {
        if (in == null) return "";
        StringBuilder sb = new StringBuilder();
        try (BufferedReader br = new BufferedReader(
                new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null && sb.length() < 200_000) {
                sb.append(line);
            }
        } catch (Exception ignored) { }
        return sb.toString();
    }
}
