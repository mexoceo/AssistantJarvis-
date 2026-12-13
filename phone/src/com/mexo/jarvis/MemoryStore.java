package com.mexo.jarvis;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * JARVIS ki permanent yaad — sab kuch sirf phone ke andar:
 *  - facts: "yaad rakho ..." + normal baat se auto-seekhi baatein
 *  - conversation history: pichhli baatein, taaki context na bhoole
 *  - learned use: kaunsi app/gaana/contact/channel zyada use hota hai
 *  - custom commands: "jab main bolu X to Y karna"
 */
public class MemoryStore {

    private static final String PREFS = "jarvis_memory";
    private static final String KEY_ITEMS = "items";
    private static final String KEY_HISTORY = "history";
    private static final String KEY_USE = "use_counts";
    private static final String KEY_LAST = "last_use";
    private static final String KEY_CUSTOM = "custom_commands";
    private static final int MAX_ITEMS = 500;
    private static final int MAX_HISTORY = 400;

    private final SharedPreferences prefs;

    public MemoryStore(Context ctx) {
        this(ctx, PREFS);
    }

    /** Alag character ki alag memory file (male/female). */
    public MemoryStore(Context ctx, String prefsName) {
        prefs = ctx.getSharedPreferences(prefsName, Context.MODE_PRIVATE);
    }

    // ---------------- Facts ----------------

    public synchronized List<String> list() {
        List<String> out = new ArrayList<>();
        String raw = prefs.getString(KEY_ITEMS, null);
        if (raw == null || raw.isEmpty()) return out;
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                String v = arr.optString(i, "").trim();
                if (!v.isEmpty()) out.add(v);
            }
        } catch (Exception ignored) {
            // Corrupt data: start clean rather than crash.
        }
        return out;
    }

    private synchronized void save(List<String> items) {
        JSONArray arr = new JSONArray();
        for (String item : items) arr.put(item);
        prefs.edit().putString(KEY_ITEMS, arr.toString()).commit();
    }

    /** @return true if newly added, false if it was already remembered. */
    public synchronized boolean add(String text) {
        String clean = text == null ? "" : text.trim().replaceAll("\\s+", " ");
        if (clean.isEmpty() || looksLikeSecret(clean)) return false;
        List<String> items = list();
        for (String item : items) {
            if (item.equalsIgnoreCase(clean)) return false;
        }
        items.add(clean);
        while (items.size() > MAX_ITEMS) items.remove(0);
        save(items);
        return true;
    }

    /** Removes every fact containing the given text (case-insensitive). */
    public synchronized List<String> removeMatching(String needle) {
        List<String> removed = new ArrayList<>();
        String n = needle == null ? "" : needle.trim().toLowerCase(Locale.ROOT);
        if (n.isEmpty()) return removed;
        List<String> items = list();
        List<String> keep = new ArrayList<>();
        for (String item : items) {
            if (item.toLowerCase(Locale.ROOT).contains(n)) removed.add(item);
            else keep.add(item);
        }
        if (!removed.isEmpty()) save(keep);
        return removed;
    }

    /** Clears facts only. Returns how many were removed. */
    public synchronized int clear() {
        int count = list().size();
        prefs.edit().remove(KEY_ITEMS).apply();
        return count;
    }

    /** Clears facts + conversation + learned use + custom commands. */
    public synchronized void clearEverything() {
        prefs.edit()
                .remove(KEY_ITEMS)
                .remove(KEY_HISTORY)
                .remove(KEY_USE)
                .remove(KEY_LAST)
                .remove(KEY_CUSTOM)
                .apply();
    }

    public synchronized int factCount() {
        return list().size();
    }

    // ---------------- Conversation history ----------------

    public synchronized void addConversation(String who, String text) {
        if (text == null) return;
        String clean = text.trim().replaceAll("\\s+", " ");
        if (clean.isEmpty() || looksLikeSecret(clean)) return;
        if (clean.length() > 600) clean = clean.substring(0, 600);
        try {
            JSONArray arr = historyArray();
            if (arr.length() > 0) {
                JSONObject last = arr.optJSONObject(arr.length() - 1);
                if (last != null
                        && who.equals(last.optString("who"))
                        && clean.equals(last.optString("text"))) {
                    return;
                }
            }
            JSONObject entry = new JSONObject();
            entry.put("t", System.currentTimeMillis());
            entry.put("who", who);
            entry.put("text", clean);
            arr.put(entry);
            while (arr.length() > MAX_HISTORY) arr.remove(0);
            prefs.edit().putString(KEY_HISTORY, arr.toString()).commit();
        } catch (Exception ignored) { }
    }

    private JSONArray historyArray() {
        String raw = prefs.getString(KEY_HISTORY, null);
        if (raw == null || raw.isEmpty()) return new JSONArray();
        try {
            return new JSONArray(raw);
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    /** Latest conversation lines, oldest first: "You: ..." / "JARVIS: ...". */
    public synchronized List<String> recentConversation(int max) {
        List<String> out = new ArrayList<>();
        JSONArray arr = historyArray();
        int from = Math.max(0, arr.length() - Math.max(1, max));
        for (int i = from; i < arr.length(); i++) {
            JSONObject e = arr.optJSONObject(i);
            if (e == null) continue;
            String text = e.optString("text", "").trim();
            if (!text.isEmpty()) out.add(e.optString("who", "?") + ": " + text);
        }
        return out;
    }

    public synchronized int historyCount() {
        return historyArray().length();
    }

    // ---------------- Learned use (self-upgrade) ----------------

    /** Record that something was used: category app/song/contact/channel. */
    public synchronized void recordUse(String category, String value) {
        if (category == null || value == null) return;
        String v = value.trim();
        if (v.isEmpty() || looksLikeSecret(v)) return;
        try {
            JSONObject counts = jsonObject(KEY_USE);
            String key = category + ":" + v.toLowerCase(Locale.ROOT);
            counts.put(key, counts.optInt(key, 0) + 1);
            JSONObject last = jsonObject(KEY_LAST);
            last.put(category, v);
            prefs.edit()
                    .putString(KEY_USE, counts.toString())
                    .putString(KEY_LAST, last.toString())
                    .apply();
        } catch (Exception ignored) { }
    }

    public synchronized String lastUse(String category) {
        return jsonObject(KEY_LAST).optString(category, "");
    }

    /** Most-used values in a category, best first, as "value (Nx)". */
    public synchronized List<String> topUse(String category, int max) {
        List<Map.Entry<String, Integer>> entries = new ArrayList<>();
        JSONObject counts = jsonObject(KEY_USE);
        JSONArray names = counts.names();
        if (names != null) {
            for (int i = 0; i < names.length(); i++) {
                String key = names.optString(i, "");
                if (key.startsWith(category + ":")) {
                    entries.add(new java.util.AbstractMap.SimpleEntry<>(
                            key.substring(category.length() + 1),
                            counts.optInt(key, 0)));
                }
            }
        }
        Collections.sort(entries, new Comparator<Map.Entry<String, Integer>>() {
            @Override public int compare(Map.Entry<String, Integer> a,
                                         Map.Entry<String, Integer> b) {
                return Integer.compare(b.getValue(), a.getValue());
            }
        });
        List<String> out = new ArrayList<>();
        for (int i = 0; i < Math.min(max, entries.size()); i++) {
            out.add(entries.get(i).getKey() + " (" + entries.get(i).getValue() + "x)");
        }
        return out;
    }

    private JSONObject jsonObject(String key) {
        String raw = prefs.getString(key, null);
        if (raw == null || raw.isEmpty()) return new JSONObject();
        try {
            return new JSONObject(raw);
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    // ---------------- Custom commands ----------------

    public synchronized void saveCustomCommand(String trigger, String action) {
        if (trigger == null || action == null) return;
        try {
            JSONObject map = jsonObject(KEY_CUSTOM);
            map.put(CommandParser.lower(trigger), action.trim());
            prefs.edit().putString(KEY_CUSTOM, map.toString()).apply();
        } catch (Exception ignored) { }
    }

    /** Action for an exact spoken trigger, or null. */
    public synchronized String customCommandFor(String spoken) {
        if (spoken == null) return null;
        String action = jsonObject(KEY_CUSTOM)
                .optString(CommandParser.lower(spoken), "");
        return action.isEmpty() ? null : action;
    }

    public synchronized List<String> customCommands() {
        List<String> out = new ArrayList<>();
        JSONObject map = jsonObject(KEY_CUSTOM);
        JSONArray names = map.names();
        if (names != null) {
            for (int i = 0; i < names.length(); i++) {
                String trigger = names.optString(i, "");
                out.add("\"" + trigger + "\" -> " + map.optString(trigger, ""));
            }
        }
        Collections.sort(out);
        return out;
    }

    public synchronized boolean removeCustomCommand(String trigger) {
        if (trigger == null) return false;
        JSONObject map = jsonObject(KEY_CUSTOM);
        String key = CommandParser.lower(trigger);
        if (!map.has(key)) return false;
        map.remove(key);
        prefs.edit().putString(KEY_CUSTOM, map.toString()).apply();
        return true;
    }

    // ---------------- Export / Import (backup + phone-PC sync) ----------------

    /** Poori memory ek JSON me: facts, history, custom commands, use. */
    public synchronized String exportJson() {
        try {
            JSONObject root = new JSONObject();
            root.put("app", "mexo-jarvis");
            root.put("version", 6);
            root.put("exported_at", System.currentTimeMillis());
            JSONArray facts = new JSONArray();
            for (String f : list()) facts.put(f);
            root.put("facts", facts);
            root.put("history", historyArray());
            root.put("custom_commands", jsonObject(KEY_CUSTOM));
            root.put("use_counts", jsonObject(KEY_USE));
            root.put("last_use", jsonObject(KEY_LAST));
            return root.toString(2);
        } catch (Exception e) {
            return "{}";
        }
    }

    /**
     * Export file merge karo (duplicate nahi banta).
     * Purana format bhi chalta hai: sirf facts ki list / {"facts":[...]}.
     * @return kitni nayi baatein judi, -1 = file samajh nahi aayi.
     */
    public synchronized int importJson(String raw) {
        if (raw == null || raw.trim().isEmpty()) return -1;
        try {
            String trimmed = raw.trim();
            JSONArray facts;
            JSONObject root = null;
            if (trimmed.startsWith("[")) {
                facts = new JSONArray(trimmed);
            } else {
                root = new JSONObject(trimmed);
                facts = root.optJSONArray("facts");
                if (facts == null) facts = root.optJSONArray("items");
                if (facts == null) facts = root.optJSONArray("memory");
                if (facts == null) return -1;
            }
            int added = 0;
            for (int i = 0; i < facts.length(); i++) {
                String fact = facts.optString(i, "").trim();
                if (!fact.isEmpty() && add(fact)) added++;
            }
            if (root != null) {
                JSONArray hist = root.optJSONArray("history");
                if (hist != null) {
                    JSONArray mine = historyArray();
                    java.util.Set<String> seen = new HashSet<>();
                    for (int i = 0; i < mine.length(); i++) {
                        JSONObject e = mine.optJSONObject(i);
                        if (e != null) seen.add(e.optLong("t") + "|"
                                + e.optString("who") + "|" + e.optString("text"));
                    }
                    for (int i = 0; i < hist.length(); i++) {
                        JSONObject e = hist.optJSONObject(i);
                        if (e == null) continue;
                        String key = e.optLong("t") + "|" + e.optString("who")
                                + "|" + e.optString("text");
                        if (!seen.contains(key)
                                && !looksLikeSecret(e.optString("text", ""))) {
                            mine.put(e);
                            added++;
                        }
                    }
                    while (mine.length() > MAX_HISTORY) mine.remove(0);
                    prefs.edit().putString(KEY_HISTORY, mine.toString()).commit();
                }
                JSONObject custom = root.optJSONObject("custom_commands");
                if (custom != null) {
                    JSONArray names = custom.names();
                    if (names != null) {
                        for (int i = 0; i < names.length(); i++) {
                            String trigger = names.optString(i, "");
                            saveCustomCommand(trigger,
                                    custom.optString(trigger, ""));
                        }
                    }
                }
            }
            return added;
        } catch (Exception e) {
            return -1;
        }
    }

    // ---------------- Prompt context ----------------

    public synchronized String contextForPrompt() {
        return contextForPrompt("");
    }

    /**
     * Relevant memory for one question: matching facts first, then the
     * latest facts, recent conversation, and learned preferences.
     */
    public synchronized String contextForPrompt(String question) {
        StringBuilder sb = new StringBuilder();
        List<String> items = list();
        if (!items.isEmpty()) {
            List<String> chosen = relevantFacts(items, question, 20);
            sb.append("User ke baare me yaad rakhi baatein. Sirf relevant ho tab use karo, "
                    + "bina wajah mat dohrao:\n");
            for (String item : chosen) sb.append("- ").append(item).append('\n');
        }
        List<String> recent = recentConversation(9);
        if (question != null && !recent.isEmpty()) {
            String last = recent.get(recent.size() - 1);
            if (last.equalsIgnoreCase("You: " + question.trim())) {
                recent.remove(recent.size() - 1);
            }
        }
        if (recent.size() > 8) recent = recent.subList(recent.size() - 8, recent.size());
        if (!recent.isEmpty()) {
            if (sb.length() > 0) sb.append('\n');
            sb.append("Pichhli baat-cheet (context ke liye):\n");
            for (String line : recent) sb.append(line).append('\n');
        }
        StringBuilder learned = new StringBuilder();
        appendTop(learned, "song", "Pasandeeda gaane/search");
        appendTop(learned, "app", "Zyada khulne wale apps");
        appendTop(learned, "contact", "Zyada message/call wale contacts");
        appendTop(learned, "channel", "Zyada use hone wale message channels");
        if (learned.length() > 0) {
            if (sb.length() > 0) sb.append('\n');
            sb.append("Seekhi hui pasand:\n").append(learned);
        }
        return sb.toString().trim();
    }

    private void appendTop(StringBuilder sb, String category, String label) {
        List<String> top = topUse(category, 3);
        if (!top.isEmpty()) {
            sb.append("- ").append(label).append(": ")
                    .append(String.join(", ", top)).append('\n');
        }
    }

    private List<String> relevantFacts(List<String> items, String question, int max) {
        Set<String> qWords = words(question);
        Map<String, Integer> score = new HashMap<>();
        for (String item : items) {
            int s = 0;
            for (String w : words(item)) if (qWords.contains(w)) s++;
            score.put(item, s);
        }
        List<String> sorted = new ArrayList<>(items);
        Collections.sort(sorted, new Comparator<String>() {
            @Override public int compare(String a, String b) {
                int byScore = Integer.compare(score.getOrDefault(b, 0),
                        score.getOrDefault(a, 0));
                if (byScore != 0) return byScore;
                return Integer.compare(items.indexOf(b), items.indexOf(a));
            }
        });
        return sorted.subList(0, Math.min(max, sorted.size()));
    }

    private Set<String> words(String text) {
        Set<String> out = new HashSet<>();
        if (text == null) return out;
        for (String w : CommandParser.lower(text).split(" ")) {
            if (w.length() >= 3) out.add(w);
        }
        return out;
    }

    /** API keys / OTP / passwords kabhi memory me mat rakho. */
    static boolean looksLikeSecret(String text) {
        String s = text.toLowerCase(Locale.ROOT);
        return s.contains("api key") || s.contains("apikey")
                || s.contains("password") || s.contains("passwd")
                || s.contains("otp") || s.contains("pin hai")
                || s.contains("cvv") || s.contains("secret key")
                || s.contains("bot token") || s.contains("access token")
                || s.matches(".*\\baiza[0-9a-z_\\-]{20,}.*")
                || s.matches(".*\\b[0-9a-z_\\-]{40,}\\b.*");
    }
}
