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
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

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

    /** Streaming: onSentence fires as soon as a sentence completes,
     *  so TTS can start before the full answer arrives. */
    public interface StreamCallback {
        void onSentence(String sentence);
        void onDone(String fullText);
        void onError(String message);
    }

    private interface ModelCall {
        String call(String model) throws Exception;
    }

    private static final String DEFAULT_MODEL = "gemini-3.8-flash";
    private static final String PREFS = "jarvis_prefs";
    private static final String PREF_MODEL = "gemini_model";
    private static final String PREF_FAST = "fast_mode";

    static {
        // Keep TLS connections alive between requests (first word jaldi).
        System.setProperty("http.keepAlive", "true");
        System.setProperty("http.maxConnections", "5");
    }

    /** Fast mode (default ON): halki request, chhota jawab, tez model. */
    public static boolean isFastMode(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getBoolean(PREF_FAST, true);
    }

    public static void setFastMode(Context ctx, boolean fast) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putBoolean(PREF_FAST, fast).apply();
    }

    /** v8.12: warm-up request BAND. Pehle app khulte hi aur key save
     *  hote hi models-list request khud chali jaati thi — Mexo ne kuch
     *  manga bhi nahi aur request gin li jaati thi. Ab khud-ba-khud
     *  koi request nahi jayegi, sirf Mexo ke sawaal par. */
    public static void warmUp(final String apiKey) {
        // Jaan-bujh kar khaali: API kharch sirf asal kaam par.
    }

    // ---------- v8.12 API budget: counter + quota band ----------

    private static final String PREF_API_COUNTS = "api_counts";
    private static final String PREF_QUOTA_UNTIL = "api_quota_until";
    private static final String PREF_NO_THINKING = "api_no_thinking";

    private static String today() {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT)
                .format(new Date());
    }

    /** Har asal HTTP request yahan gini jati hai. */
    static void countRequest(Context ctx, String category) {
        if (ctx == null) return;
        try {
            SharedPreferences prefs =
                    ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            String stored = prefs.getString(PREF_API_COUNTS, "");
            prefs.edit().putString(PREF_API_COUNTS,
                    ApiBudget.bump(stored, today(), category)).apply();
        } catch (Exception ignored) { }
    }

    /** Settings ke liye aaj ka kharch. */
    public static String apiSummary(Context ctx) {
        String stored = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(PREF_API_COUNTS, "");
        return ApiBudget.summary(stored, today());
    }

    /** Limit khatm ke baad kuch der API bilkul band hai ya nahi. */
    public static boolean quotaBlocked(Context ctx) {
        long until = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getLong(PREF_QUOTA_UNTIL, 0L);
        return ApiBudget.quotaActive(until, System.currentTimeMillis());
    }

    static void markQuota(Context ctx) {
        if (ctx == null) return;
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putLong(PREF_QUOTA_UNTIL,
                        ApiBudget.quotaUntil(System.currentTimeMillis()))
                .apply();
    }

    /** Mexo chahe to Settings se band hata sake (nayi key dalne par). */
    public static void clearQuota(Context ctx) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .remove(PREF_QUOTA_UNTIL).apply();
    }

    /** thinkingBudget is model par nahi chalta to yaad rakho, taaki
     *  har sawaal par pehle fail + retry = 2 request na lagein. */
    private static boolean thinkingUnsupported(Context ctx) {
        return ctx != null && ctx.getSharedPreferences(PREFS,
                Context.MODE_PRIVATE).getBoolean(PREF_NO_THINKING, false);
    }

    private static void markThinkingUnsupported(Context ctx) {
        if (ctx == null) return;
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putBoolean(PREF_NO_THINKING, true).apply();
    }

    private static HttpURLConnection open(URL url) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestProperty("Connection", "keep-alive");
        return conn;
    }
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
        ask(ctx, apiKey, question, "", cb);
    }

    /** @param memoryContext extra system-prompt block (user ki yaadein), may be "". */
    public static void ask(final Context ctx, final String apiKey,
                           final String question, final String memoryContext,
                           final Callback cb) {
        final boolean fast = isFastMode(ctx);
        runWithSelfHeal(ctx, apiKey, ApiBudget.JAWAB,
                model -> callModel(ctx, apiKey, model, textParts(question), memoryContext, fast),
                cb);
    }

    /**
     * Google Search grounding: latest/news/score/price jaise sawaalon ke liye
     * Gemini khud Google Search karke jawab deta hai. Result ke end me
     * "Sources:" block judta hai (screen par dikhane ke liye, bolne ke liye nahi).
     * Search tool fail ho to normal jawab par girta hai, app rukta nahi.
     */
    public static void askWithSearch(final Context ctx, final String apiKey,
                                     final String question,
                                     final String memoryContext,
                                     final Callback cb) {
        runWithSelfHeal(ctx, apiKey, ApiBudget.SEARCH,
                model -> callModelSearch(ctx, apiKey, model, question, memoryContext),
                cb);
    }

    /** Vision: photo (base64 JPEG/PNG) + prompt. Same cached/discovered
     *  flash model and 404 self-heal as ask(). */
    public static void askVision(final Context ctx, final String apiKey,
                                 final String base64Image, final String mimeType,
                                 final String prompt, final Callback cb) {
        runWithSelfHeal(ctx, apiKey, ApiBudget.PHOTO, model -> {
            JSONArray parts = new JSONArray();
            JSONObject inline = new JSONObject();
            inline.put("mime_type", mimeType);
            inline.put("data", base64Image);
            parts.put(new JSONObject().put("inline_data", inline));
            parts.put(new JSONObject().put("text", prompt));
            return callModel(ctx, apiKey, model, parts, "", isFastMode(ctx));
        }, cb);
    }

    /**
     * v8.11 Asal Kaan: mic ki WAV recording Gemini ko bhejo, Hinglish
     * transcript wapas. Phone ke SpeechRecognizer par nirbhar nahi —
     * Vivo par Google speech service / hi-IN model na ho tab bhi sunega.
     * Jawab VoiceEar.cleanTranscript se saaf hokar aata hai ("" = kuch nahi suna).
     */
    public static void transcribeAudio(final Context ctx, final String apiKey,
                                       final byte[] wavBytes,
                                       final Callback cb) {
        final String base64 = android.util.Base64.encodeToString(
                wavBytes, android.util.Base64.NO_WRAP);
        runWithSelfHeal(ctx, apiKey, ApiBudget.SUNNA, model -> {
            JSONArray parts = new JSONArray();
            JSONObject inline = new JSONObject();
            inline.put("mime_type", "audio/wav");
            inline.put("data", base64);
            parts.put(new JSONObject().put("inline_data", inline));
            parts.put(new JSONObject().put("text", VoiceEar.TRANSCRIBE_PROMPT));
            String raw = callTranscribe(ctx, apiKey, model, parts);
            String clean = VoiceEar.cleanTranscript(raw);
            // Khaali transcript bhi sahi jawab hai — self-heal use
            // "khaali jawab" error na samjhe, isliye marker bhejo.
            return clean.isEmpty() ? "NO_SPEECH" : clean;
        }, new Callback() {
            @Override public void onResult(String text) {
                cb.onResult(VoiceEar.cleanTranscript(text));
            }
            @Override public void onError(String message) {
                cb.onError(message);
            }
        });
    }

    /** Transcription ke liye alag body: persona/system prompt nahi,
     *  temperature 0 — model jawab na de, sirf suna hua likhe. */
    private static String callTranscribe(Context ctx, String apiKey,
                                         String model,
                                         JSONArray parts) throws Exception {
        try {
            return callTranscribeOnce(ctx, apiKey, model, parts,
                    !thinkingUnsupported(ctx));
        } catch (GeminiException e) {
            if (e.code == 400 && !thinkingUnsupported(ctx)) {
                // Ek hi retry, aur yaad rakho taaki agli baar seedha chale.
                markThinkingUnsupported(ctx);
                return callTranscribeOnce(ctx, apiKey, model, parts, false);
            }
            throw e;
        }
    }

    private static String callTranscribeOnce(Context ctx, String apiKey,
                                             String model,
                                             JSONArray parts,
                                             boolean withThinking)
            throws Exception {
        URL url = new URL(BASE + "/models/" + model + ":generateContent");
        HttpURLConnection conn = open(url);
        conn.setRequestMethod("POST");
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(45000);
        conn.setDoOutput(true);
        conn.setRequestProperty("Content-Type", "application/json");
        conn.setRequestProperty("x-goog-api-key", apiKey);
        countRequest(ctx, ApiBudget.SUNNA);

        JSONObject body = new JSONObject();
        JSONObject content = new JSONObject();
        content.put("role", "user");
        content.put("parts", parts);
        body.put("contents", new JSONArray().put(content));
        JSONObject gen = new JSONObject();
        gen.put("maxOutputTokens", 300);
        gen.put("temperature", 0);
        if (withThinking) {
            gen.put("thinkingConfig",
                    new JSONObject().put("thinkingBudget", 0));
        }
        body.put("generationConfig", gen);

        try (OutputStream os = conn.getOutputStream()) {
            os.write(body.toString().getBytes(StandardCharsets.UTF_8));
        }
        int code = conn.getResponseCode();
        String response = readBody(conn, code);
        if (code < 200 || code >= 300) throw httpError(code);
        return extractText(new JSONObject(response));
    }

    /** Fast talk: streamGenerateContent (SSE). Sentences are delivered via
     *  onSentence the moment they complete. If streaming fails before any
     *  sentence arrives, falls back to a normal ask() and delivers its
     *  answer sentence by sentence, so the caller can queue TTS either way. */
    public static void askStreaming(final Context ctx, final String apiKey,
                                    final String question, final String memoryContext,
                                    final StreamCallback cb) {
        if (quotaBlocked(ctx)) {
            cb.onError(ApiBudget.QUOTA_MESSAGE);
            return;
        }
        new Thread(() -> {
            SharedPreferences prefs =
                    ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            String cached = prefs.getString(PREF_MODEL, null);
            String first = (cached != null && !cached.isEmpty()) ? cached : DEFAULT_MODEL;
            List<String> tried = new ArrayList<>();
            StringBuilder full = new StringBuilder();
            boolean[] sentAny = {false};
            String fatalError = null;

            final boolean fast = isFastMode(ctx);
            List<String> order = new ArrayList<>();
            order.add(first);
            for (int attempt = 0; attempt < order.size(); attempt++) {
                String model = order.get(attempt);
                if (tried.contains(model)) continue;
                tried.add(model);
                try {
                    String answer = callModelStreaming(ctx, apiKey, model, question,
                            memoryContext, fast, sentence -> {
                                sentAny[0] = true;
                                full.append(sentence).append(' ');
                                cb.onSentence(sentence);
                            });
                    if (answer != null && !answer.trim().isEmpty()) {
                        prefs.edit().putString(PREF_MODEL, model).apply();
                        cb.onDone(answer.trim());
                        return;
                    }
                    throw new GeminiException(0,
                            "Gemini se khaali jawab aaya, Sir. Dobara poochho.");
                } catch (GeminiException e) {
                    if (e.code == 404 && !sentAny[0] && order.size() == 1) {
                        // Model retired: discover live ones and retry streaming.
                        try {
                            // Sirf ek dusra model: ek sawaal par
                            // requeston ki line nahi lagegi.
                            List<String> found =
                                    discoverFlashModels(ctx, apiKey, fast);
                            if (!found.isEmpty()) order.add(found.get(0));
                            continue;
                        } catch (Exception ignored) {
                            break;
                        }
                    }
                    // Bad key / quota: a normal ask would fail the same way.
                    if (e.code == 400 || e.code == 403 || e.code == 429) {
                        if (ApiBudget.isQuotaError(e.code)) markQuota(ctx);
                        fatalError = e.getMessage();
                    }
                    break;
                } catch (Exception e) {
                    break;
                }
            }

            if (fatalError != null && !sentAny[0]) {
                cb.onError(fatalError);
                return;
            }
            if (sentAny[0]) {
                // Partial answer already spoken; do not repeat it via fallback.
                cb.onDone(full.toString().trim());
                return;
            }
            // v8.12: streaming fail ho to dusri request NAHI jayegi.
            // Pehle yahi fallback har fail sawaal ko 2 request bana
            // deta tha aur limit kha jaata tha.
            cb.onError("Jawab nahi aaya, Sir. Dobara poochho, "
                    + "offline kaam bina API chal raha hai.");
        }).start();
    }

    /** Splits text into sentences on . ! ? and Hindi danda, keeping punctuation. */
    static List<String> splitSentences(String text) {
        List<String> out = new ArrayList<>();
        if (text == null) return out;
        StringBuilder cur = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            cur.append(c);
            if (c == '.' || c == '!' || c == '?' || c == '\u0964') {
                char next = i + 1 < text.length() ? text.charAt(i + 1) : ' ';
                // Avoid splitting decimals like 3.5
                boolean decimal = c == '.' && i > 0
                        && Character.isDigit(text.charAt(i - 1))
                        && Character.isDigit(next);
                if (!decimal && (next == ' ' || next == '\n' || i + 1 >= text.length())) {
                    String s = cur.toString().trim();
                    if (!s.isEmpty()) out.add(s);
                    cur.setLength(0);
                }
            }
        }
        String rest = cur.toString().trim();
        if (!rest.isEmpty()) out.add(rest);
        return out;
    }

    /** Runs a model call with the cached/default model first; on 404
     *  (model retired) discovers live flash models and retries, caching
     *  whichever model works. Shared by ask() and askVision(). */
    private static void runWithSelfHeal(final Context ctx, final String apiKey,
                                        final String category,
                                        final ModelCall call, final Callback cb) {
        if (quotaBlocked(ctx)) {
            // Limit band hai: request bhejna hi nahi, offline chalega.
            cb.onError(ApiBudget.QUOTA_MESSAGE);
            return;
        }
        new Thread(() -> {
            SharedPreferences prefs =
                    ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            String cached = prefs.getString(PREF_MODEL, null);
            List<String> tried = new ArrayList<>();
            String first = (cached != null && !cached.isEmpty()) ? cached : DEFAULT_MODEL;

            try {
                String answer = tryCall(call, first, tried);
                prefs.edit().putString(PREF_MODEL, first).apply();
                cb.onResult(answer);
                return;
            } catch (GeminiException e) {
                if (ApiBudget.isQuotaError(e.code)) markQuota(ctx);
                if (!ApiBudget.mayRetryWithOtherModel(e.code)) {
                    cb.onError(e.getMessage());
                    return;
                }
            } catch (Exception e) {
                cb.onError(friendlyNetworkError(e));
                return;
            }

            List<String> candidates;
            try {
                candidates = discoverFlashModels(ctx, apiKey, isFastMode(ctx));
            } catch (GeminiException e) {
                cb.onError(e.getMessage());
                return;
            } catch (Exception e) {
                cb.onError(friendlyNetworkError(e));
                return;
            }
            // Sirf EK dusra model try hoga (sabse sasta pehle).
            // Pehle poori list ek-ek karke try hoti thi — har try
            // ek request, limit aise hi udti thi.
            for (String model : candidates) {
                if (tried.contains(model)) continue;
                try {
                    String answer = tryCall(call, model, tried);
                    prefs.edit().putString(PREF_MODEL, model).apply();
                    cb.onResult(answer);
                    return;
                } catch (GeminiException e) {
                    if (ApiBudget.isQuotaError(e.code)) markQuota(ctx);
                    cb.onError(e.getMessage());
                    return;
                } catch (Exception e) {
                    cb.onError(friendlyNetworkError(e));
                    return;
                }
            }
            cb.onError("Gemini ka koi model abhi available nahi hai, Sir. "
                    + "Thodi der baad dobara try karo.");
        }).start();
    }

    private static String tryCall(ModelCall call, String model,
                                  List<String> tried) throws Exception {
        tried.add(model);
        String answer = call.call(model);
        if (answer == null || answer.trim().isEmpty()) {
            throw new GeminiException(0, "Gemini se khaali jawab aaya, Sir. Dobara poochho.");
        }
        return answer.trim();
    }

    /** GET the live models list and return flash models that support
     *  generateContent, best (newest version) first. */
    static List<String> discoverFlashModels(String apiKey) throws Exception {
        return discoverFlashModels(null, apiKey, true);
    }

    static List<String> discoverFlashModels(Context ctx, String apiKey,
                                            boolean fast) throws Exception {
        URL url = new URL(BASE + "/models?key="
                + URLEncoder.encode(apiKey, "UTF-8") + "&pageSize=100");
        HttpURLConnection conn = open(url);
        conn.setRequestMethod("GET");
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(20000);
        conn.setRequestProperty("x-goog-api-key", apiKey);
        countRequest(ctx, ApiBudget.MODEL_LIST);
        int code = conn.getResponseCode();
        String body = readBody(conn, code);
        if (code < 200 || code >= 300) throw httpError(code);
        JSONObject root = new JSONObject(body);
        return pickFlashModels(root.optJSONArray("models"), fast);
    }

    /** Pure parsing/selection logic (unit-testable without network). */
    static List<String> pickFlashModels(JSONArray models) {
        return pickFlashModels(models, true);
    }

    static List<String> pickFlashModels(JSONArray models, boolean fast) {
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
        // v8.12: SASTA model pehle (lite = free limit zyada, kharch
        // kam), phir naya version. Pehle naya+bada model pehle tha,
        // usi ki chhoti limit sabse pehle khatm hoti thi.
        out.sort((a, b) -> {
            int byVariant = Integer.compare(variantRank(a, true),
                    variantRank(b, true));
            if (byVariant != 0) return byVariant;
            return compareVersion(versionOf(b), versionOf(a));
        });
        return out;
    }

    private static int variantRank(String name, boolean fast) {
        String n = name.toLowerCase();
        int rank = 0;
        if (n.contains("lite")) rank += fast ? -2 : 2;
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
            return new GeminiException(code, ApiBudget.QUOTA_MESSAGE);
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

    private static JSONArray textParts(String text) throws Exception {
        return new JSONArray().put(new JSONObject().put("text", text));
    }

    private static JSONObject buildBody(JSONArray parts, String memoryContext,
                                        boolean fast, boolean withThinking)
            throws Exception {
        return buildBody(parts, memoryContext, fast, withThinking, null);
    }

    /** @param searchToolField null = no search; warna "google_search" jaisa tool naam. */
    private static JSONObject buildBody(JSONArray parts, String memoryContext,
                                        boolean fast, boolean withThinking,
                                        String searchToolField)
            throws Exception {
        // Chhota prompt = tez pehla shabd.
        String today = new SimpleDateFormat("EEEE, d MMMM yyyy", Locale.ENGLISH)
                .format(new Date());
        String system = "You are JARVIS, Mexo's personal assistant. "
                + "Tumhe Mexo ne banaya hai; koi poochhe kisne banaya to hamesha bolo: "
                + "\"Mujhe Mexo ne banaya hai, Sir. Main Mexo ka personal JARVIS hu.\" "
                + "Aaj ki date: " + today + ". "
                + "Reply in 1-3 short lines, bolne layak. "
                + "Hinglish sawaal par simple Hinglish, English par English. "
                + "Detail sirf jab manga jaye. Galat andaza mat lagao.";
        if (searchToolField != null) {
            system += " Latest jaankari ke liye search ka use karo aur jawab me "
                    + "date/time saaf batao. Source ka naam bol sakte ho, "
                    + "lambi URL mat bolo.";
        }
        if (memoryContext != null && !memoryContext.trim().isEmpty()) {
            system += "\n\n" + memoryContext.trim();
        }
        JSONObject body = new JSONObject();
        JSONObject sys = new JSONObject();
        sys.put("parts", new JSONArray().put(new JSONObject().put("text", system)));
        body.put("systemInstruction", sys);
        JSONObject content = new JSONObject();
        content.put("role", "user");
        content.put("parts", parts);
        body.put("contents", new JSONArray().put(content));
        if (searchToolField != null) {
            JSONObject tool = new JSONObject();
            tool.put(searchToolField, new JSONObject());
            body.put("tools", new JSONArray().put(tool));
        }
        JSONObject gen = new JSONObject();
        gen.put("maxOutputTokens", searchToolField != null ? 520 : (fast ? 220 : 700));
        gen.put("temperature", 0.6);
        if (fast && withThinking) {
            // Sochne ka time minimum: seedha jawab.
            gen.put("thinkingConfig", new JSONObject().put("thinkingBudget", 0));
        }
        body.put("generationConfig", gen);
        return body;
    }

    private static String extractText(JSONObject root) {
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

    /** Grounding sources ko chhote "Sources:" block me badlo. */
    private static String extractSources(JSONObject root) {
        try {
            JSONArray candidates = root.optJSONArray("candidates");
            if (candidates == null || candidates.length() == 0) return "";
            JSONObject meta = candidates.optJSONObject(0)
                    .optJSONObject("groundingMetadata");
            if (meta == null) return "";
            JSONArray chunks = meta.optJSONArray("groundingChunks");
            if (chunks == null || chunks.length() == 0) return "";
            StringBuilder sb = new StringBuilder("\n\nSources:");
            int added = 0;
            for (int i = 0; i < chunks.length() && added < 3; i++) {
                JSONObject web = chunks.optJSONObject(i) == null ? null
                        : chunks.optJSONObject(i).optJSONObject("web");
                if (web == null) continue;
                String uri = web.optString("uri", "").trim();
                String title = web.optString("title", "").trim();
                if (uri.isEmpty()) continue;
                sb.append("\n- ");
                if (!title.isEmpty()) sb.append(title).append(": ");
                sb.append(uri);
                added++;
            }
            return added == 0 ? "" : sb.toString();
        } catch (Exception e) {
            return "";
        }
    }

    /**
     * Search-grounded call. REST field naam ke dono roop try hote hain
     * (google_search, phir googleSearch); dono fail hon to normal jawab,
     * taaki sawaal kabhi bina jawab ke na rahe.
     */
    private static String callModelSearch(Context ctx, String apiKey,
                                          String model,
                                          String question, String memoryContext)
            throws Exception {
        // v8.12: EK search sawaal = EK request. Pehle dono field naam
        // try hote the aur fail par normal jawab ki teesri request bhi
        // jaati thi — ek sawaal, teen kharch.
        URL url = new URL(BASE + "/models/" + model + ":generateContent");
        HttpURLConnection conn = open(url);
        conn.setRequestMethod("POST");
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(60000);
        conn.setDoOutput(true);
        conn.setRequestProperty("Content-Type", "application/json");
        conn.setRequestProperty("x-goog-api-key", apiKey);
        countRequest(ctx, ApiBudget.SEARCH);
        try (OutputStream os = conn.getOutputStream()) {
            os.write(buildBody(textParts(question), memoryContext,
                    false, false, "google_search").toString()
                    .getBytes(StandardCharsets.UTF_8));
        }
        int code = conn.getResponseCode();
        String response = readBody(conn, code);
        if (code < 200 || code >= 300) throw httpError(code);
        JSONObject root = new JSONObject(response);
        String text = extractText(root);
        if (text == null || text.trim().isEmpty()) {
            throw new GeminiException(0,
                    "Search se jawab nahi aaya, Sir. Dobara try karo.");
        }
        return text.trim() + extractSources(root);
    }

    private static String callModel(Context ctx, String apiKey, String model,
                                    JSONArray parts,
                                    String memoryContext, boolean fast) throws Exception {
        try {
            return callModelOnce(ctx, apiKey, model, parts, memoryContext, fast,
                    !thinkingUnsupported(ctx));
        } catch (GeminiException e) {
            // Kuch model thinkingBudget 0 nahi mante (400): ek retry,
            // aur yaad rakho taaki har sawaal 2 request na bane.
            if (e.code == 400 && fast && !thinkingUnsupported(ctx)) {
                markThinkingUnsupported(ctx);
                return callModelOnce(ctx, apiKey, model, parts, memoryContext,
                        fast, false);
            }
            throw e;
        }
    }

    private static String callModelOnce(Context ctx, String apiKey, String model,
                                        JSONArray parts,
                                        String memoryContext, boolean fast,
                                        boolean withThinking) throws Exception {
        URL url = new URL(BASE + "/models/" + model + ":generateContent");
        HttpURLConnection conn = open(url);
        conn.setRequestMethod("POST");
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(45000);
        conn.setDoOutput(true);
        conn.setRequestProperty("Content-Type", "application/json");
        conn.setRequestProperty("x-goog-api-key", apiKey);
        countRequest(ctx, ApiBudget.JAWAB);

        try (OutputStream os = conn.getOutputStream()) {
            os.write(buildBody(parts, memoryContext, fast, withThinking).toString()
                    .getBytes(StandardCharsets.UTF_8));
        }

        int code = conn.getResponseCode();
        String response = readBody(conn, code);
        if (code < 200 || code >= 300) throw httpError(code);
        return extractText(new JSONObject(response));
    }

    private interface SentenceSink {
        void onSentence(String sentence);
    }

    /** SSE streaming call. Emits each completed sentence to the sink as it
     *  arrives and returns the full text. Throws GeminiException(404) before
     *  emitting anything if the model is retired. */
    private static String callModelStreaming(Context ctx, String apiKey,
                                             String model, String question,
                                             String memoryContext, boolean fast,
                                             SentenceSink sink)
            throws Exception {
        try {
            return callStreamingOnce(ctx, apiKey, model, question, memoryContext,
                    fast, !thinkingUnsupported(ctx), sink);
        } catch (GeminiException e) {
            if (e.code == 400 && fast && !thinkingUnsupported(ctx)) {
                markThinkingUnsupported(ctx);
                return callStreamingOnce(ctx, apiKey, model, question,
                        memoryContext, fast, false, sink);
            }
            throw e;
        }
    }

    private static String callStreamingOnce(Context ctx, String apiKey,
                                            String model, String question,
                                            String memoryContext, boolean fast,
                                            boolean withThinking, SentenceSink sink)
            throws Exception {
        URL url = new URL(BASE + "/models/" + model + ":streamGenerateContent?alt=sse");
        HttpURLConnection conn = open(url);
        conn.setRequestMethod("POST");
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(45000);
        conn.setDoOutput(true);
        conn.setRequestProperty("Content-Type", "application/json");
        conn.setRequestProperty("x-goog-api-key", apiKey);
        countRequest(ctx, ApiBudget.JAWAB);

        try (OutputStream os = conn.getOutputStream()) {
            os.write(buildBody(textParts(question), memoryContext, fast, withThinking)
                    .toString().getBytes(StandardCharsets.UTF_8));
        }

        int code = conn.getResponseCode();
        if (code < 200 || code >= 300) {
            readBody(conn, code);
            throw httpError(code);
        }

        StringBuilder full = new StringBuilder();
        StringBuilder pending = new StringBuilder();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(
                conn.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                line = line.trim();
                if (!line.startsWith("data:")) continue;
                String json = line.substring("data:".length()).trim();
                if (json.isEmpty() || json.equals("[DONE]")) continue;
                String delta;
                try {
                    delta = extractText(new JSONObject(json));
                } catch (Exception e) {
                    continue;
                }
                if (delta == null || delta.isEmpty()) continue;
                full.append(delta);
                pending.append(delta);
                // Emit every sentence that is now complete (terminator
                // followed by whitespace inside the buffer).
                while (true) {
                    int cut = sentenceCut(pending);
                    if (cut < 0) break;
                    String sentence = pending.substring(0, cut).trim();
                    pending.delete(0, cut);
                    if (!sentence.isEmpty()) sink.onSentence(sentence);
                }
            }
        }
        String rest = pending.toString().trim();
        if (!rest.isEmpty()) sink.onSentence(rest);
        return full.toString();
    }

    /** Index just past the first complete sentence in buf, or -1.
     *  A sentence counts as complete only when its terminator is followed
     *  by whitespace, so a terminator at the very end waits for more data
     *  (or the final flush). */
    private static int sentenceCut(StringBuilder buf) {
        for (int i = 0; i < buf.length() - 1; i++) {
            char c = buf.charAt(i);
            char next = buf.charAt(i + 1);
            boolean spaceAfter = next == ' ' || next == '\n' || next == '\t';
            if (!spaceAfter) continue;
            if (c == '.' || c == '!' || c == '?' || c == '\u0964') {
                boolean decimal = c == '.' && i > 0
                        && Character.isDigit(buf.charAt(i - 1))
                        && Character.isDigit(next);
                if (!decimal) return i + 1;
            }
            // Fast talk: pehla bada clause (comma/semicolon) aate hi bolo,
            // poore sentence ka intezaar mat karo.
            if ((c == ',' || c == ';' || c == ':') && i >= 20) {
                return i + 1;
            }
        }
        // Bahut lamba bina-ruke jawab: 110 chars par shabd tod ke bolo.
        if (buf.length() > 110) {
            int sp = buf.lastIndexOf(" ", 110);
            if (sp > 40) return sp;
        }
        return -1;
    }
}
