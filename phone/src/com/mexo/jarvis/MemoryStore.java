package com.mexo.jarvis;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** JARVIS ki yaadein: simple list in SharedPreferences (JSON array string). */
public class MemoryStore {

    private static final String PREFS = "jarvis_memory";
    private static final String KEY_ITEMS = "items";
    private static final int MAX_ITEMS = 100;

    private final SharedPreferences prefs;

    public MemoryStore(Context ctx) {
        prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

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
        prefs.edit().putString(KEY_ITEMS, arr.toString()).apply();
    }

    /** @return true if newly added, false if it was already remembered. */
    public synchronized boolean add(String text) {
        String clean = text == null ? "" : text.trim();
        if (clean.isEmpty()) return false;
        List<String> items = list();
        for (String item : items) {
            if (item.equalsIgnoreCase(clean)) return false;
        }
        items.add(clean);
        while (items.size() > MAX_ITEMS) items.remove(0);
        save(items);
        return true;
    }

    /** Removes every item containing the given text (case-insensitive).
     *  @return the removed items (empty if nothing matched). */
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

    public synchronized int clear() {
        int count = list().size();
        prefs.edit().remove(KEY_ITEMS).apply();
        return count;
    }

    /** Context block for the Gemini system prompt: latest max 20 items. */
    public synchronized String contextForPrompt() {
        List<String> items = list();
        if (items.isEmpty()) return "";
        int from = Math.max(0, items.size() - 20);
        StringBuilder sb = new StringBuilder();
        sb.append("User ne tumhe ye baatein yaad rakhne ko kaha hai. "
                + "Sirf tab use karo jab sawaal se relevant ho, bina wajah mat dohrao:\n");
        for (int i = from; i < items.size(); i++) {
            sb.append("- ").append(items.get(i)).append('\n');
        }
        return sb.toString().trim();
    }
}
