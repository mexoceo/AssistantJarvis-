package com.mexo.jarvis;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.net.URLEncoder;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Minimal Gemini API client (free tier). Key is supplied by the user in Settings.
 *
 *  Model handling is self-healing: we try the cached/default model first, and if
 *  Google says 404 (model retired), we fetch the live models list, pick the best
 *  available "flash" model that supports generateContent, retry with it, and
 *  cache it for next time. So a retired model never breaks the app again. */
public class GeminiClient {

    public interface Callback {
        void onResult(String text);
        void onError(String message);
    }

    private static final String DEFAULT_MODEL = "gemini-3.8-flash";
    private static final String PREFS = "jarvis_prefs";
    private static final String PREF_MODEL = "gemini_model";
    private static final String BASE = "https://generativelanguage.googleapis.com/v1beta";

    /** HTTP error with a user-friendly Hinglish message (never raw JSON). */
    private static class GeminiException extends Exception {
        final int code;
        GeminiException(int code, String friendly) {
            super(friendly);
            this.code = code;
        }
    }

    public static void ask(final Context ctx, final String apiKey,
                           final String question, final Callback cb) {
        new Thread(() -> {
            SharedPreferences prefs =
                    ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            String cached = prefs.getString(PREF_MODEL, null);
            List<String> tried = new ArrayList<>();
            String first = (cached != null && !cached.isEmpty()) ? cached : DEFAULT_MODEL;

            try {
                String answer = tryModel(apiKey, first, question, tried);
                prefs.edit().putString(PREF_MODEL, first).apply();
                cb.onResult(answer);
                return;
            } catch (GeminiException e) {
                if (e.code != 404) {
                    cb.onError(e.getMessage());
                    return;
                }
                // Model retired/unavailable: discover a live one and retry.
            } catch (Exception e) {
                cb.onError(friendlyNetworkError(e));
                return;
            }

            List<String> candidates;
            try {
                candidates = discoverFlashModels(apiKey);
            } catch (GeminiException e) {
                cb.onError(e.getMessage());
                return;
            } catch (Exception e) {
                cb.onError(friendlyNetworkError(e));
                return;
            }
            for (String model : candidates) {
                if (tried.contains(model)) continue;
                try {
                    String answer = tryModel(apiKey, model, question, tried);
                    prefs.edit().putString(PREF_MODEL, model).apply();
                    cb.onResult(answer);
                    return;
                } catch (GeminiException e) {
                    if (e.code != 404) {
                        cb.onError(e.getMessage());
                        return;
                    }
                    // This one is retired too; try the next candidate.
                } catch (Exception e) {
                    cb.onError(friendlyNetworkError(e));
                    return;
                }
            }
            cb.onError("Gemini ka koi model abhi available nahi hai, Sir. "
                    + "Thodi der baad dobara try karo.");
        }).start();
    }

    private static String tryModel(String apiKey, String model, String question,
                                   List<String> tried) throws Exception {
        tried.add(model);
        String answer = callModel(apiKey, model, question);
        if (answer == null || answer.trim().isEmpty()) {
            throw new GeminiException(0, "Gemini se khaali jawab aaya, Sir. Dobara poochho.");
        }
        return answer.trim();
    }

    /** GET the live models list and return flash models that support
     *  generateContent, best (newest version) first. */
    static List<String> discoverFlashModels(String apiKey) throws Exception {
        URL url = new URL(BASE + "/models?key="
                + URLEncoder.encode(apiKey, "UTF-8") + "&pageSize=100");
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestMethod("GET");
        conn.setConnectTimeout(20000);
        conn.setReadTimeout(30000);
        conn.setRequestProperty("x-goog-api-key", apiKey);
        int code = conn.getResponseCode();
        String body = readBody(conn, code);
        if (code < 200 || code >= 300) throw httpError(code);
        JSONObject root = new JSONObject(body);
        return pickFlashModels(root.optJSONArray("models"));
    }

    /** Pure parsing/selection logic (unit-testable without network). */
    static List<String> pickFlashModels(JSONArray models) {
        List<String> out = new ArrayList<>();
        if (models == null) return out;
        for (int i = 0; i < models.length(); i++) {
            JSONObject m = models.optJSONObject(i);
            if (m == null) continue;
            String name = m.optString("name", "");
            if (name.startsWith("models/")) name = name.substring("models/".length());
            String lower = name.toLowerCase();
            if (!lower.contains("flash")) continue;
            // Skip special-purpose variants that cannot answer plain questions.
            if (lower.contains("image") || lower.contains("tts")
                    || lower.contains("audio") || lower.contains("live")
                    || lower.contains("embedding")) continue;
            JSONArray methods = m.optJSONArray("supportedGenerationMethods");
            boolean canGenerate = false;
            if (methods != null) {
                for (int j = 0; j < methods.length(); j++) {
                    if ("generateContent".equals(methods.optString(j))) {
                        canGenerate = true;
                        break;
                    }
                }
            }
            if (canGenerate && !out.contains(name)) out.add(name);
        }
        // Newest version first; plain flash before lite/preview variants.
        out.sort((a, b) -> {
            int byVersion = compareVersion(versionOf(b), versionOf(a));
            if (byVersion != 0) return byVersion;
            return Integer.compare(variantRank(a), variantRank(b));
        });
        return out;
    }

    private static int variantRank(String name) {
        String n = name.toLowerCase();
        int rank = 0;
        if (n.contains("lite")) rank += 2;
        if (n.contains("preview") || n.contains("exp")) rank += 1;
        return rank;
    }

    /** "gemini-3.8-flash" -> {3, 8}; no number -> {0}. */
    static int[] versionOf(String name) {
        List<Integer> nums = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (char c : name.toCharArray()) {
            if (Character.isDigit(c)) {
                cur.append(c);
            } else if (c == '.' && cur.length() > 0) {
                nums.add(Integer.parseInt(cur.toString()));
                cur.setLength(0);
            } else if (cur.length() > 0) {
                nums.add(Integer.parseInt(cur.toString()));
                cur.setLength(0);
                break;
            }
        }
        if (cur.length() > 0) nums.add(Integer.parseInt(cur.toString()));
        if (nums.isEmpty()) return new int[]{0};
        int[] v = new int[nums.size()];
        for (int i = 0; i < nums.size(); i++) v[i] = nums.get(i);
        return v;
    }

    private static int compareVersion(int[] a, int[] b) {
        int len = Math.max(a.length, b.length);
        for (int i = 0; i < len; i++) {
            int x = i < a.length ? a[i] : 0;
            int y = i < b.length ? b[i] : 0;
            if (x != y) return Integer.compare(x, y);
        }
        return 0;
    }

    private static GeminiException httpError(int code) {
        if (code == 400 || code == 403) {
            return new GeminiException(code,
                    "API key galat hai ya band hai, Sir. Settings me sahi Gemini key dalo.");
        }
        if (code == 429) {
            return new GeminiException(code,
                    "Free limit khatam ho gayi hai, Sir. Thodi der baad try karo.");
        }
        if (code == 404) {
            return new GeminiException(code, "Gemini model available nahi hai, Sir.");
        }
        if (code >= 500) {
            return new GeminiException(code,
                    "Gemini server abhi busy hai, Sir. Thodi der baad try karo.");
        }
        return new GeminiException(code,
                "Gemini se jawab nahi aaya, Sir (error " + code + "). Dobara try karo.");
    }

    private static String friendlyNetworkError(Exception e) {
        if (e instanceof UnknownHostException) {
            return "Internet nahi mil raha, Sir. Net check karke dobara try karo.";
        }
        if (e instanceof SocketTimeoutException) {
            return "Jawab aane me der ho gayi, Sir. Dobara try karo.";
        }
        return "Network dikkat hai, Sir. Internet check karke dobara try karo.";
    }

    private static String readBody(HttpURLConnection conn, int code) throws Exception {
        InputStream in = code >= 200 && code < 300
                ? conn.getInputStream() : conn.getErrorStream();
        StringBuilder sb = new StringBuilder();
        if (in != null) {
            try (BufferedReader br = new BufferedReader(
                    new InputStreamReader(in, StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) sb.append(line);
            }
        }
        return sb.toString();
    }

    private static String callModel(String apiKey, String model, String question)
            throws Exception {
        URL url = new URL(BASE + "/models/" + model + ":generateContent");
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
        String response = readBody(conn, code);
        if (code < 200 || code >= 300) throw httpError(code);

        JSONObject root = new JSONObject(response);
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
