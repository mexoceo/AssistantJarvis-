package com.mexo.jarvis;

import android.content.Context;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * v6.0 local stores: improvement list (IMPROVEMENTS.md) aur
 * scheduled posts. Sab phone ke andar, koi server nahi.
 */
public class V6Store {

    private final Context ctx;

    public V6Store(Context ctx) {
        this.ctx = ctx.getApplicationContext();
    }

    // ---------- Improvement list ----------
    public File improvementsFile() {
        return new File(ctx.getFilesDir(), "IMPROVEMENTS.md");
    }

    public synchronized boolean addImprovement(String note) {
        if (note == null || note.trim().isEmpty()) return false;
        try {
            File f = improvementsFile();
            boolean fresh = !f.exists() || f.length() == 0;
            String stamp = new SimpleDateFormat("yyyy-MM-dd HH:mm",
                    Locale.ENGLISH).format(new Date());
            String line = (fresh ? "# JARVIS Improvements — Mexo ki list\n\n" : "")
                    + "- [ ] " + note.trim() + "  (" + stamp + ")\n";
            try (FileOutputStream out = new FileOutputStream(f, true)) {
                out.write(line.getBytes(StandardCharsets.UTF_8));
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public synchronized List<String> improvements() {
        List<String> out = new ArrayList<>();
        File f = improvementsFile();
        if (!f.exists()) return out;
        try (BufferedReader r = new BufferedReader(new InputStreamReader(
                new FileInputStream(f), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                line = line.trim();
                if (line.startsWith("- [")) {
                    out.add(line.replaceAll("^- \\[[ xX]\\]\\s*", ""));
                }
            }
        } catch (Exception ignored) { }
        return out;
    }

    public String improvementsText() {
        List<String> items = improvements();
        if (items.isEmpty()) {
            return "Improvement list khaali hai, Sir. Bolo: "
                    + "\"improvement note karo ...\" to main likh lunga.";
        }
        StringBuilder sb = new StringBuilder("Improvement list, Sir — "
                + items.size() + " baatein:\n");
        for (int i = 0; i < items.size(); i++) {
            sb.append(i + 1).append(". ").append(items.get(i)).append("\n");
        }
        return sb.toString().trim();
    }

    // ---------- Scheduled posts ----------
    private File scheduleFile() {
        return new File(ctx.getFilesDir(), "scheduled_posts.txt");
    }

    public synchronized List<V6Engine.ScheduledPost> schedules() {
        List<V6Engine.ScheduledPost> out = new ArrayList<>();
        File f = scheduleFile();
        if (!f.exists()) return out;
        try (BufferedReader r = new BufferedReader(new InputStreamReader(
                new FileInputStream(f), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                V6Engine.ScheduledPost sp = V6Engine.ScheduledPost.parse(line);
                if (sp != null) out.add(sp);
            }
        } catch (Exception ignored) { }
        out.sort((a, b) -> Long.compare(a.whenMillis, b.whenMillis));
        return out;
    }

    public synchronized V6Engine.ScheduledPost addSchedule(
            long whenMillis, String platform, String caption) {
        V6Engine.ScheduledPost sp = new V6Engine.ScheduledPost();
        sp.id = System.currentTimeMillis();
        sp.whenMillis = whenMillis;
        sp.platform = platform;
        sp.caption = caption == null ? "" : caption;
        sp.done = false;
        List<V6Engine.ScheduledPost> all = schedules();
        all.add(sp);
        saveSchedules(all);
        return sp;
    }

    public synchronized int cancelSchedules(String platformOrNull) {
        List<V6Engine.ScheduledPost> all = schedules();
        int before = all.size();
        all.removeIf(sp -> !sp.done && (platformOrNull == null
                || platformOrNull.equals(sp.platform)));
        saveSchedules(all);
        return before - all.size();
    }

    public synchronized void markDone(long id) {
        List<V6Engine.ScheduledPost> all = schedules();
        for (V6Engine.ScheduledPost sp : all) {
            if (sp.id == id) sp.done = true;
        }
        saveSchedules(all);
    }

    public synchronized V6Engine.ScheduledPost byId(long id) {
        for (V6Engine.ScheduledPost sp : schedules()) {
            if (sp.id == id) return sp;
        }
        return null;
    }

    private void saveSchedules(List<V6Engine.ScheduledPost> all) {
        try (FileOutputStream out = new FileOutputStream(scheduleFile())) {
            for (V6Engine.ScheduledPost sp : all) {
                out.write((sp.serialize() + "\n")
                        .getBytes(StandardCharsets.UTF_8));
            }
        } catch (Exception ignored) { }
    }

    public String schedulesText() {
        List<V6Engine.ScheduledPost> all = schedules();
        StringBuilder sb = new StringBuilder();
        int pending = 0;
        for (V6Engine.ScheduledPost sp : all) {
            if (!sp.done) {
                pending++;
                sb.append("• ").append(sp.label()).append("\n");
            }
        }
        if (pending == 0) {
            return "Koi post schedule nahi hai, Sir. Bolo: \"kal 7 baje "
                    + "Instagram post schedule karo, caption ...\"";
        }
        return "Scheduled posts, Sir:\n" + sb.toString().trim();
    }
}
