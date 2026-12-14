package com.mexo.jarvis;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * v6.0 pure logic (bina Android dependency, unit-testable).
 * Ultron-style features ke command parsing yahan hai; asal Android kaam
 * MainActivity/services karte hain. Code poora apna likha hai.
 */
public final class V6Engine {

    private V6Engine() { }

    public static String norm(String raw) {
        String s = OfflineRouter.normalize(raw == null ? "" : raw);
        if (s.startsWith("ultron ")) s = s.substring(7).trim();
        if (s.startsWith("hey ultron")) s = s.substring(10).trim();
        if (s.startsWith("hey jarvis")) s = s.substring(10).trim();
        if (s.startsWith("hey zeno")) s = s.substring(8).trim();
        return s;
    }

    private static boolean has(String s, String... needles) {
        String padded = " " + s + " ";
        for (String n : needles) if (padded.contains(n)) return true;
        return false;
    }

    // ---------- 8. System ON/OFF + wake word ----------
    public static boolean isSystemOn(String raw) {
        String s = norm(raw);
        return has(s, "system on", "system chalu", "system start",
                "ultron on", "system on karo", "hamesha suno",
                "always listening on", "wake word on");
    }

    public static boolean isSystemOff(String raw) {
        String s = norm(raw);
        return has(s, "system band", "system off", "ultron band",
                "system band karo", "hamesha sunna band",
                "always listening off", "wake word off", "so jao ultron");
    }

    /** Wake phrase mila? "hey zeno", "hey jarvis", "hey ultron". */
    public static boolean isWakePhrase(String raw) {
        return V89Engine.isWake(raw);
    }

    /** Wake se kaunsa character? "zeno" / "jarvis" / null. */
    public static String wakeCharacter(String raw) {
        return V89Engine.wakeCharacter(raw);
    }

    /** Wake ke baad wala command, warna khali. "hey ultron battery batao" -> "battery batao" */
    public static String commandAfterWake(String raw) {
        if (raw == null) return "";
        String s = raw.trim();
        String low = s.toLowerCase(Locale.ROOT);
        String[] wakes = {"hey zeno", "hi zeno", "hello zeno", "zeno suno",
                "hey ultron", "hi ultron", "hello ultron",
                "ultron suno", "hey jarvis", "hi jarvis", "hello jarvis",
                "jarvis suno", "ultron", "jarvis"};
        for (String w : wakes) {
            int i = low.indexOf(w);
            if (i >= 0) {
                String rest = s.substring(i + w.length())
                        .replaceAll("^[\\s,.:-]+", "").trim();
                if (!rest.isEmpty()) return rest;
            }
        }
        return "";
    }

    // ---------- 1/6/11. Screen dekho / screenshot / folder save ----------
    public static boolean isScreenLook(String raw) {
        String s = norm(raw);
        return has(s, "screen dekho", "screen dekh", "meri screen",
                "screen par kya", "screen pe kya", "kya kami hai",
                "screen check", "display dekho", "screen batao");
    }

    public static boolean isScreenshot(String raw) {
        String s = norm(raw);
        return has(s, "screenshot lo", "screenshot le", "screenshot karo",
                "screen shot", "screenshot save", "screenshot bhej");
    }

    /** "screenshot leke Download/Ultron folder me save karo" -> "Download/Ultron" */
    public static String screenshotFolder(String raw) {
        if (raw == null) return null;
        String s = raw.trim();
        Matcher m = Pattern.compile(
                "(?i)([A-Za-z0-9_\\- ]+(?:/[A-Za-z0-9_\\- ]+)*)\\s+folder")
                .matcher(s);
        String found = null;
        while (m.find()) {
            String g = m.group(1).trim();
            // Command ke shabd folder naam me na ghusein.
            String prev;
            do {
                prev = g;
                g = g.replaceAll("(?i)^(screenshot|leke|le kar|le|lo|karo|save|me|mein|is|the)\\s+", "");
            } while (!g.equals(prev));
            g = g.replaceAll("(?i)\\s+(me|mein|par)$", "").trim();
            if (!g.isEmpty() && g.length() <= 60) found = g;
        }
        if (found == null) {
            Matcher m2 = Pattern.compile("(?i)folder\\s+([A-Za-z0-9_\\-/ ]+?)\\s+(me|mein|save)")
                    .matcher(s);
            if (m2.find()) found = m2.group(1).trim();
        }
        return sanitizeFolder(found);
    }

    /** Folder path safe karo: ".." aur ajeeb character hatao. */
    public static String sanitizeFolder(String folder) {
        if (folder == null) return null;
        String f = folder.trim().replace('\\', '/')
                .replaceAll("[^A-Za-z0-9_\\-/ ]", "")
                .replaceAll("/+", "/")
                .replaceAll("^/+|/+$", "").trim();
        if (f.isEmpty()) return null;
        StringBuilder out = new StringBuilder();
        for (String part : f.split("/")) {
            String p = part.trim();
            if (p.isEmpty() || p.equals(".") || p.equals("..")) continue;
            if (out.length() > 0) out.append('/');
            out.append(p);
        }
        return out.length() == 0 ? null : out.toString();
    }

    // ---------- 3. App khol ke message SEND ----------
    public static final class SendTask {
        public final String app;       // whatsapp/telegram/instagram/sms
        public final String recipient; // naam ya @username
        public final String message;
        SendTask(String app, String recipient, String message) {
            this.app = app; this.recipient = recipient; this.message = message;
        }
    }

    /**
     * "WhatsApp kholo Rahul ko hii bhejo" / "telegram par @rahul ko hii bhejo"
     * Message na mile to null (purana flow poochhega).
     */
    public static SendTask parseSendTask(String raw) {
        if (raw == null) return null;
        String s = norm(raw);
        String app = null;
        for (String a : new String[]{"whatsapp", "telegram", "instagram", "sms", "email", "gmail"}) {
            if (s.contains(a)) { app = a; break; }
        }
        if (app == null) return null;
        if (!has(s, "bhejo", "bhej do", "bolo", "bol do", "message", "msg",
                "likho", "send")) return null;
        String recipient = CommandParser.extractRecipient(raw, app, "message", "msg");
        if (recipient == null) {
            String user = CommandParser.firstUsername(raw);
            if (user != null) recipient = user;
        }
        String message = CommandParser.extractMessage(raw);
        // "WhatsApp kholo Rahul ko hii bhejo" / "Rahul ko whatsapp par hii bhejo"
        Matcher m = Pattern.compile(
                "(.+?)\\s+ko\\s+(?:whatsapp|telegram|instagram|sms)?\\s*"
                + "(?:par|pe|me|mein)?\\s*(.+?)\\s+"
                + "(?:bhejo|bhej do|bolo|bol do|send karo|likh do)$")
                .matcher(s);
        if (m.find()) {
            String r = m.group(1)
                    .replaceAll("\\b(whatsapp|telegram|instagram|sms|kholo|open|karo)\\b", " ")
                    .replaceAll("\\s+", " ").trim();
            String msg = m.group(2).trim();
            if (!r.isEmpty() && r.split(" ").length <= 3 && !msg.isEmpty()) {
                recipient = r;
                message = msg;
            }
        }
        if (recipient == null || recipient.trim().isEmpty()) return null;
        if (message == null || message.trim().isEmpty()) return null;
        recipient = recipient.trim()
                .replaceAll("(?i)^(kholo|open|par|pe|me|mein)\\s+", "").trim();
        if (recipient.isEmpty()) return null;
        return new SendTask(app, recipient, message.trim());
    }

    public static String packageForApp(String app) {
        if (app == null) return null;
        switch (app) {
            case "whatsapp": return "com.whatsapp";
            case "telegram": return "org.telegram.messenger";
            case "instagram": return "com.instagram.android";
            case "email": case "gmail": return "com.google.android.gm";
            default: return null;
        }
    }

    // ---------- 7. Call answer/reject ----------
    public static boolean isAnswerCall(String raw) {
        String s = norm(raw);
        return has(s, "haan uthao", "ha uthao", "uthao", "utha lo",
                "call uthao", "answer karo", "pick karo", "haan")
                && !has(s, "mat uthao", "nahi uthana");
    }

    public static boolean isRejectCall(String raw) {
        String s = norm(raw);
        return has(s, "kaato", "kaat do", "call kaato", "reject karo",
                "mat uthao", "nahi uthana", "band karo call", "cut karo");
    }

    // ---------- 9. Improvement list ----------
    public static String improvementNote(String raw) {
        String kami = V89Engine.kamiNote(raw);
        if (kami != null) return kami;
        String s = norm(raw);
        String[] marks = {"improvement note karo", "improvement likho",
                "improvement add karo", "sudhaar note karo",
                "note karo improvement", "improvement me daalo",
                "improvement list me daalo"};
        for (String mark : marks) {
            int i = s.indexOf(mark);
            if (i >= 0) {
                String rest = s.substring(i + mark.length()).trim();
                return rest.isEmpty() ? null : rest;
            }
        }
        return null;
    }

    public static boolean isImprovementList(String raw) {
        String s = norm(raw);
        return has(s, "improvement list", "improvements batao",
                "sudhaar list", "kya sudharna hai", "improvement batao")
                || V89Engine.isKamiList(raw);
    }

    /** Naya feature jo code maange -> improvement list, jhootha vaada nahi. */
    public static boolean isFeatureRequest(String raw) {
        String s = norm(raw);
        return has(s, "naya feature daalo", "feature add karo",
                "ye feature banao", "apne andar feature",
                "khud ko update karo", "apne aap ko badlo")
                && V5Engine.parseNewCommand(raw) == null;
    }

    // ---------- 10. Voice change voice se ----------
    /** Return: "deeper"/"normal"/"jarvis"/"ultron"/"lighter" ya null. */
    public static String voiceChange(String raw) {
        String s = norm(raw);
        if (!has(s, "awaaz", "awaz", "voice")) return null;
        if (has(s, "gehri", "gehra", "bhaari", "deep", "ultron jaisi",
                "ultron wali")) return "deeper";
        if (has(s, "normal", "aam", "seedhi")) return "normal";
        if (has(s, "jarvis wali", "jarvis jaisi")) return "jarvis";
        if (has(s, "halki", "patli", "light")) return "lighter";
        if (has(s, "badlo", "change", "badal")) return "cycle";
        return null;
    }

    // ---------- 12. Schedule post ----------
    public static final class ScheduledPost {
        public long id;
        public long whenMillis;
        public String platform;  // youtube/instagram/telegram
        public String caption;
        public boolean done;
        public String serialize() {
            return id + "|" + whenMillis + "|" + platform + "|"
                    + caption.replace("|", " ").replace("\n", " ")
                    + "|" + (done ? "1" : "0");
        }
        public static ScheduledPost parse(String line) {
            if (line == null) return null;
            String[] p = line.split("\\|", -1);
            if (p.length < 5) return null;
            try {
                ScheduledPost sp = new ScheduledPost();
                sp.id = Long.parseLong(p[0]);
                sp.whenMillis = Long.parseLong(p[1]);
                sp.platform = p[2];
                sp.caption = p[3];
                sp.done = "1".equals(p[4]);
                return sp;
            } catch (Exception e) { return null; }
        }
        public String label() {
            java.text.SimpleDateFormat f = new java.text.SimpleDateFormat(
                    "EEE d MMM, h:mm a", Locale.ENGLISH);
            return platform + " post — " + f.format(new java.util.Date(whenMillis))
                    + " — \"" + caption + "\"" + (done ? " (ho gaya)" : "");
        }
    }

    public static String schedulePlatform(String raw) {
        String s = norm(raw);
        if (s.contains("youtube")) return "youtube";
        if (s.contains("instagram")) return "instagram";
        if (s.contains("telegram")) return "telegram";
        return null;
    }

    public static boolean isSchedulePost(String raw) {
        String s = norm(raw);
        return schedulePlatform(s) != null
                && has(s, "schedule", "post karna", "post karo", "post lagao",
                        "post dalna", "post daalo")
                && !isScheduleList(s) && !isScheduleCancel(s)
                && !isPostHowTo(s);
    }

    public static boolean isScheduleList(String raw) {
        String s = norm(raw);
        return has(s, "schedule list", "scheduled post batao",
                "post schedule batao", "mere schedule");
    }

    public static boolean isScheduleCancel(String raw) {
        String s = norm(raw);
        return has(s, "schedule cancel", "post cancel", "schedule hatao",
                "scheduled post hatao", "schedule band");
    }

    public static boolean isPostHowTo(String raw) {
        String s = norm(raw);
        return has(s, "post kaise hoga", "post kaise karega",
                "schedule kaise", "post kaise karoge", "kaise post");
    }

    /** Caption nikaalo: quotes me ho to wahi, warna "caption ..." ke baad. */
    public static String scheduleCaption(String raw) {
        if (raw == null) return null;
        Matcher q = Pattern.compile("[\"“](.+?)[\"”]").matcher(raw);
        if (q.find()) return q.group(1).trim();
        String s = norm(raw);
        int i = s.indexOf("caption");
        if (i >= 0) {
            String rest = s.substring(i + 7).replaceAll("^\\s*(hai|:|-)?\\s*", "").trim();
            if (!rest.isEmpty()) return rest;
        }
        return null;
    }

    /**
     * Time parse: "kal 7 baje", "aaj shaam 6 baje", "2 ghante baad",
     * "30 minute baad", "kal subah 9:30". Na mile to -1.
     * nowMillis test ke liye diya ja sakta hai.
     */
    public static long parseWhenMillis(String raw, long nowMillis) {
        String s = norm(raw);
        Matcher rel = Pattern.compile("(\\d+)\\s*(minute|min|ghante|ghanta|hour|din|day)")
                .matcher(s);
        if (has(s, "baad") && rel.find()) {
            long n = Long.parseLong(rel.group(1));
            String unit = rel.group(2);
            long mult = unit.startsWith("min") ? 60_000L
                    : (unit.startsWith("din") || unit.startsWith("day"))
                    ? 86_400_000L : 3_600_000L;
            return nowMillis + n * mult;
        }
        Matcher t = Pattern.compile("(\\d{1,2})(?::(\\d{2}))?\\s*(baje|am|pm)?")
                .matcher(s);
        int hour = -1, minute = 0;
        while (t.find()) {
            String suffix = t.group(3);
            int h = Integer.parseInt(t.group(1));
            if (suffix == null && t.group(2) == null) continue;
            if (h > 23) continue;
            hour = h;
            minute = t.group(2) == null ? 0 : Integer.parseInt(t.group(2));
            if ("pm".equals(suffix) && hour < 12) hour += 12;
            if ("am".equals(suffix) && hour == 12) hour = 0;
            break;
        }
        if (hour < 0) return -1;
        if (has(s, "shaam", "raat", "evening", "night") && hour < 12) hour += 12;
        if (has(s, "dopahar", "afternoon") && hour < 12) hour += 12;
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(nowMillis);
        cal.set(Calendar.HOUR_OF_DAY, hour);
        cal.set(Calendar.MINUTE, minute);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        if (has(s, "kal", "tomorrow")) {
            cal.add(Calendar.DAY_OF_YEAR, 1);
        } else if (cal.getTimeInMillis() <= nowMillis) {
            cal.add(Calendar.DAY_OF_YEAR, 1);
        }
        return cal.getTimeInMillis();
    }

    public static String postHowTo(String platform, boolean telegramBotReady) {
        String base = "Suniye Sir, post aise hoga: main time aur caption yaad "
                + "rakhunga. Time aate hi main aapko bolke yaad dilaunga, "
                + "caption clipboard me copy karke " + platform
                + " app khol dunga, aapko sirf photo/video chunke Post dabana hoga. ";
        if ("telegram".equals(platform) && telegramBotReady) {
            return base + "Telegram ke liye bot token set hai, to channel post "
                    + "main khud bot se bhej dunga, aapko kuch nahi karna.";
        }
        if ("telegram".equals(platform)) {
            return base + "Agar Settings me Telegram bot token aur channel daal do, "
                    + "to channel post main khud bhej dunga.";
        }
        return base + platform + " ka official auto-post bina unke API approval "
                + "ke nahi hota, isliye main jhootha vaada nahi karunga — "
                + "taiyaari meri, aakhri Post tap aapka.";
    }

    // ---------- 4. File/zip/video read ----------
    public enum FileKind { TEXT, IMAGE, ZIP, VIDEO, AUDIO, PDF, DOCX, OTHER }

    public static FileKind fileKind(String name, String mime) {
        String n = name == null ? "" : name.toLowerCase(Locale.ROOT);
        String m = mime == null ? "" : mime.toLowerCase(Locale.ROOT);
        if (m.startsWith("image/") || n.matches(".*\\.(jpg|jpeg|png|webp|gif|bmp)$"))
            return FileKind.IMAGE;
        if (m.startsWith("video/") || n.matches(".*\\.(mp4|mkv|mov|webm|avi|3gp)$"))
            return FileKind.VIDEO;
        if (m.startsWith("audio/") || n.matches(".*\\.(mp3|wav|m4a|ogg|flac)$"))
            return FileKind.AUDIO;
        if (n.endsWith(".zip") || m.contains("zip")) return FileKind.ZIP;
        if (n.endsWith(".pdf") || m.contains("pdf")) return FileKind.PDF;
        if (n.endsWith(".docx")) return FileKind.DOCX;
        if (m.startsWith("text/") || n.matches(
                ".*\\.(txt|md|csv|json|xml|java|py|js|html|css|log|ini|cfg|yml|yaml)$"))
            return FileKind.TEXT;
        return FileKind.OTHER;
    }

    public static final class ZipRead {
        public final List<String> entries = new ArrayList<>();
        public final StringBuilder text = new StringBuilder();
    }

    /** Zip ke andar ki list + text files ka content (limit ke saath). */
    public static ZipRead readZip(InputStream in, int maxChars) throws Exception {
        ZipRead out = new ZipRead();
        try (ZipInputStream zis = new ZipInputStream(in)) {
            ZipEntry e;
            byte[] buf = new byte[8192];
            while ((e = zis.getNextEntry()) != null) {
                out.entries.add(e.getName()
                        + (e.isDirectory() ? "/" : " (" + Math.max(0, e.getSize()) + " B)"));
                if (!e.isDirectory()
                        && fileKind(e.getName(), null) == FileKind.TEXT
                        && out.text.length() < maxChars) {
                    ByteArrayOutputStream bos = new ByteArrayOutputStream();
                    int n;
                    while ((n = zis.read(buf)) > 0 && bos.size() < maxChars) {
                        bos.write(buf, 0, n);
                    }
                    out.text.append("\n--- ").append(e.getName()).append(" ---\n")
                            .append(new String(bos.toByteArray(),
                                    StandardCharsets.UTF_8));
                }
                if (out.entries.size() > 500) break;
            }
        }
        if (out.text.length() > maxChars) out.text.setLength(maxChars);
        return out;
    }

    /** DOCX (zip) ke word/document.xml se text nikaalo. */
    public static String readDocxText(InputStream in, int maxChars) throws Exception {
        try (ZipInputStream zis = new ZipInputStream(in)) {
            ZipEntry e;
            byte[] buf = new byte[8192];
            while ((e = zis.getNextEntry()) != null) {
                if ("word/document.xml".equals(e.getName())) {
                    ByteArrayOutputStream bos = new ByteArrayOutputStream();
                    int n;
                    while ((n = zis.read(buf)) > 0 && bos.size() < maxChars * 4) {
                        bos.write(buf, 0, n);
                    }
                    String xml = new String(bos.toByteArray(), StandardCharsets.UTF_8);
                    String text = xml
                            .replaceAll("</w:p>", "\n")
                            .replaceAll("<[^>]+>", "")
                            .replace("&amp;", "&").replace("&lt;", "<")
                            .replace("&gt;", ">").replace("&quot;", "\"")
                            .replaceAll("[ \\t]+", " ")
                            .replaceAll("\n{3,}", "\n\n").trim();
                    return text.length() > maxChars
                            ? text.substring(0, maxChars) : text;
                }
            }
        }
        return "";
    }

    public static String formatDuration(long millis) {
        if (millis < 0) return "pata nahi";
        long sec = millis / 1000;
        long h = sec / 3600, m = (sec % 3600) / 60, s = sec % 60;
        if (h > 0) return h + " ghante " + m + " minute";
        if (m > 0) return m + " minute " + s + " second";
        return s + " second";
    }
}
