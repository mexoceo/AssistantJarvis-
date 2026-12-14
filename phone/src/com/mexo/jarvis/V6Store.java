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
 * v6.0 local stores: kami/improvement list aur scheduled posts.
 * v8.9: kami wali file ab improvements.txt hai (Settings me dikhti hai,
 * share hoti hai). Purani IMPROVEMENTS.md ki list pehli baar txt me
 * aa jati hai. Sab phone ke andar, koi server nahi.
 */
public class V6Store {

    private final Context ctx;

    public V6Store(Context ctx) {
        this.ctx = ctx.getApplicationContext();
    }

    // ---------- Kami note: improvements.txt ----------
    public File improvementsFile() {
        return new File(ctx.getFilesDir(), "improvements.txt");
    }

    private File legacyImprovementsFile() {
        return new File(ctx.getFilesDir(), "IMPROVEMENTS.md");
    }

    /** Purani md list txt me le aao (ek hi baar), phir txt hi asal file hai. */
    public synchronized void ensureKamiTxt() {
        try {
            File txt = improvementsFile();
            if (txt.exists() && txt.length() > 0) return;
            StringBuilder sb = new StringBuilder(V89Engine.KAMI_HEADER);
            File legacy = legacyImprovementsFile();
            if (legacy.exists()) {
                try (BufferedReader r = new BufferedReader(new InputStreamReader(
                        new FileInputStream(legacy), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = r.readLine()) != null) {
                        if (line.trim().startsWith("- [")) {
                            sb.append(line.trim()).append("\n");
                        }
                    }
                }
            }
            try (FileOutputStream out = new FileOutputStream(txt)) {
                out.write(sb.toString().getBytes(StandardCharsets.UTF_8));
            }
        } catch (Exception ignored) { }
    }

    public synchronized boolean addImprovement(String note) {
        if (note == null || note.trim().isEmpty()) return false;
        try {
            ensureKamiTxt();
            String stamp = new SimpleDateFormat("yyyy-MM-dd HH:mm",
                    Locale.ENGLISH).format(new Date());
            try (FileOutputStream out = new FileOutputStream(
                    improvementsFile(), true)) {
                out.write(V89Engine.kamiLine(note, stamp)
                        .getBytes(StandardCharsets.UTF_8));
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** Poori improvements.txt ka text (Settings me dikhane/share ke liye). */
    public synchronized String kamiTxtText() {
        ensureKamiTxt();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(
                new FileInputStream(improvementsFile()),
                StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = r.readLine()) != null) sb.append(line).append("\n");
            return sb.toString().trim();
        } catch (Exception e) {
            return V89Engine.KAMI_HEADER.trim();
        }
    }

    public synchronized List<String> improvements() {
        ensureKamiTxt();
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
            return "Kami list khaali hai, Mexo. Bolo: "
                    + "\"ye kami hai ...\" ya \"note karo ...\" to "
                    + "improvements.txt me likh dunga.";
        }
        StringBuilder sb = new StringBuilder("Kami list (improvements.txt), Mexo — "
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
