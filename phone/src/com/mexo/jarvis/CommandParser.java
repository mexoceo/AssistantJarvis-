package com.mexo.jarvis;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure command parsing helpers (no Android dependencies, unit-testable).
 * Hinglish first: "Rahul ko Telegram pe message bhejo main kal aaunga",
 * "Open YouTube play Arijit Singh Tum Hi Ho song", etc.
 */
public final class CommandParser {

    private CommandParser() { }

    public static String lower(String text) {
        return text == null ? "" : text.toLowerCase(Locale.ROOT)
                .replaceAll("[?.!,]", " ").replaceAll("\\s+", " ").trim();
    }

    static boolean has(String paddedLower, String... needles) {
        for (String n : needles) if (paddedLower.contains(n)) return true;
        return false;
    }

    private static final Pattern EMAIL = Pattern.compile(
            "[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}");
    private static final Pattern USERNAME = Pattern.compile(
            "(?<![A-Za-z0-9._])@([A-Za-z][A-Za-z0-9_.]{2,29})");

    static String firstEmail(String cmd) {
        if (cmd == null) return null;
        Matcher m = EMAIL.matcher(cmd);
        return m.find() ? m.group() : null;
    }

    /** Telegram/Instagram username without '@', or null. Emails are ignored. */
    public static String firstUsername(String cmd) {
        if (cmd == null) return null;
        Matcher m = USERNAME.matcher(cmd);
        if (!m.find()) return null;
        String user = m.group(1).replaceAll("\\.+$", "");
        return user.length() >= 3 ? user : null;
    }

    /**
     * Message body after the first command marker:
     * "Rahul ko WhatsApp message bhejo main kal aaunga" -> "main kal aaunga".
     */
    public static String extractMessage(String cmd) {
        if (cmd == null) return null;
        String lower = cmd.toLowerCase(Locale.ROOT);
        String[] markers = {
                "message bhejo", "message bhej do", "msg bhejo", "message karo",
                "message kar do", "email bhejo", "mail bhejo", "email karo",
                "mail karo", "sms bhejo", "sms karo", "whatsapp karo",
                "telegram karo", "instagram karo", "bhej do", "bhejo",
                "likho", "bolo", "kaho", "message hai", "message:", ":"
        };
        int bestIndex = -1;
        String bestMarker = null;
        for (String marker : markers) {
            int i = lower.indexOf(marker);
            if (i < 0) continue;
            if (bestIndex < 0 || i < bestIndex
                    || (i == bestIndex && marker.length() > bestMarker.length())) {
                bestIndex = i;
                bestMarker = marker;
            }
        }
        if (bestIndex < 0) return null;
        String msg = cmd.substring(bestIndex + bestMarker.length())
                .replaceAll("^[\\s,:-]+", "").trim();
        if (msg.toLowerCase(Locale.ROOT).startsWith("ki ")) {
            msg = msg.substring(3).trim();
        }
        return msg.isEmpty() ? null : msg;
    }

    /**
     * Recipient name for a channel command, e.g.
     * "Rahul ko telegram pe message bhejo ..." -> "rahul"
     * "telegram pe Rahul ko bolo ..." -> "rahul"
     * "whatsapp pe Rahul ko message karo ..." -> "rahul"
     */
    public static String extractRecipient(String cmd, String... channels) {
        if (cmd == null) return null;
        String s = " " + lower(cmd) + " ";
        String channelAlt = String.join("|", channels);
        Pattern[] patterns = new Pattern[] {
                Pattern.compile("^\\s*(?:jarvis\\s+)?(.+?)\\s+ko\\s+(?:"
                        + channelAlt + ")\\b"),
                Pattern.compile("\\b(?:" + channelAlt
                        + ")\\s+(?:pe|par|me|mein)\\s+(.+?)\\s+ko\\b"),
                Pattern.compile("^\\s*(?:jarvis\\s+)?(.+?)\\s+ko\\s+(?:message|msg)\\b"),
                Pattern.compile("\\b(?:" + channelAlt
                        + ")\\s+(?:pe|par|me|mein)\\s+(.+?)\\s+(?:message|msg)\\b")
        };
        for (Pattern p : patterns) {
            Matcher m = p.matcher(s);
            if (m.find()) {
                String name = cleanRecipient(m.group(1));
                if (name != null && !name.isEmpty()) return name;
            }
        }
        return null;
    }

    static String cleanRecipient(String name) {
        if (name == null) return null;
        String n = lower(name)
                .replaceAll("\\b(jarvis|please|bhai|ko|message|msg|whatsapp|telegram|email|mail|sms|instagram)\\b", " ")
                .replaceAll("\\s+", " ").trim();
        // A recipient is a name, not a whole sentence.
        String[] words = n.split(" ");
        if (words.length > 4) {
            StringBuilder sb = new StringBuilder();
            for (int i = words.length - 4; i < words.length; i++) {
                if (sb.length() > 0) sb.append(' ');
                sb.append(words[i]);
            }
            n = sb.toString();
        }
        return n.isEmpty() ? null : n;
    }

    static String extractSubject(String cmd) {
        if (cmd == null) return null;
        Matcher m = Pattern.compile(
                "(?i)subject\\s*[:\\-]?\\s*(.+?)(?:,?\\s+(?:message|body|likho)\\s*[:\\-]?\\s+.*)?$")
                .matcher(cmd.trim());
        if (!m.find()) return null;
        String subject = m.group(1).replaceAll("[,\\s]+$", "").trim();
        return subject.isEmpty() ? null : subject;
    }

    static String extractEmailBody(String cmd) {
        if (cmd == null) return null;
        String lower = cmd.toLowerCase(Locale.ROOT);
        int subjectAt = lower.indexOf("subject");
        if (subjectAt >= 0) {
            String[] bodyMarkers = {"message", "body", "likho"};
            for (String marker : bodyMarkers) {
                int i = lower.indexOf(marker, subjectAt + "subject".length());
                if (i >= 0) {
                    String body = cmd.substring(i + marker.length())
                            .replaceAll("^[\\s,:-]+", "").trim();
                    if (!body.isEmpty()) return body;
                }
            }
            return null;
        }
        return extractMessage(cmd);
    }

    static boolean isYouTubePlayCommand(String paddedLower) {
        boolean youtube = paddedLower.contains("youtube");
        boolean song = has(paddedLower, " song", " gaana", " gana", " music");
        boolean play = has(paddedLower, " play", " chalao", " chala do",
                " lagao", " laga do", " sunao", " search", " dhundho", " dhundo");
        if (youtube && play) return true;
        if (youtube && has(paddedLower, " pe ", " par ") && !has(paddedLower, " kholo", " open")) {
            return true;
        }
        return song && play;
    }

    /** "Open youtube Play Arjit Singh tum hi ho song" -> "arjit singh tum hi ho". */
    static String extractYouTubeQuery(String cmd) {
        String q = " " + lower(cmd) + " ";
        q = q.replaceAll("\\b(open youtube|youtube kholo|youtube open karo|youtube pe|youtube par|youtube me|youtube)\\b", " ");
        q = q.replaceAll("\\b(play karo|play kar do|play|chalao|chala do|lagao|laga do|sunao|search karo|search|dhundho|dhundo)\\b", " ");
        q = q.replaceAll("\\b(song|gaana|gana|music|jarvis|please|karo|kar do|kholo|open)\\b", " ");
        q = q.replaceAll("\\s+", " ").trim();
        return q.isEmpty() ? null : q;
    }

    static boolean isSearchAnswerRequest(String paddedLower) {
        boolean explicit = has(paddedLower,
                "google search karke", "google pe search karke",
                "google par search karke", "internet pe dhundh",
                "internet par dhundh", "online search karke",
                "search karke batao", "search karke bata",
                "google karke batao", "dhundh ke batao", "dhundh kar batao");
        return explicit || needsFreshSearch(paddedLower);
    }

    static boolean needsFreshSearch(String paddedLower) {
        return has(paddedLower,
                " latest", " news", " khabar", " score", " mausam", " weather",
                " price kya", " kimat", " keemat", " rate kya", " aaj ka",
                " aaj ki", " abhi ka", " abhi ki", " recent", " update kya",
                " kal ka match", " aaj ka match");
    }

    static String extractSearchAnswerQuery(String cmd) {
        String q = " " + lower(cmd) + " ";
        q = q.replaceAll("\\b(google search karke batao|google pe search karke batao|google par search karke batao|internet pe dhundh ke batao|internet par dhundh ke batao|online search karke batao|search karke batao|search karke bata|google karke batao|dhundh ke batao|dhundh kar batao)\\b", " ");
        q = q.replaceAll("\\b(jarvis|please)\\b", " ");
        q = q.replaceAll("\\s+", " ").trim();
        return q.isEmpty() ? lower(cmd) : q;
    }

    /**
     * Teach JARVIS a shortcut:
     * "jab main bolu study mode to YouTube pe lofi chalao"
     * -> {"study mode", "YouTube pe lofi chalao"}
     */
    static String[] parseCustomCommand(String cmd) {
        if (cmd == null) return null;
        String[] regexes = {
                "(?i)^\\s*(?:jarvis\\s+)?jab\\s+main\\s+(?:bolu|kahu|kahun|bolun)\\s+(.+?)\\s+(?:to|tab)\\s+(.+)$",
                "(?i)^\\s*(?:jarvis\\s+)?(.+?)\\s+bolu\\s+to\\s+(.+?)\\s+karna\\s*$"
        };
        for (String regex : regexes) {
            Matcher m = Pattern.compile(regex).matcher(cmd.trim());
            if (m.find()) {
                String trigger = lower(m.group(1));
                String action = m.group(2).trim();
                if (!trigger.isEmpty() && !action.isEmpty()
                        && trigger.length() <= 60 && action.length() <= 200) {
                    return new String[] {trigger, action};
                }
            }
        }
        return null;
    }

    /**
     * Facts worth remembering automatically from normal talk.
     * Returns the statement to store, or null when nothing durable was said.
     */
    public static String autoLearnFact(String cmd) {
        if (cmd == null) return null;
        String s = " " + lower(cmd) + " ";
        if (s.contains("?") || has(s, " kya ", " kaise ", " kab ", " kahan ", " kaunsa ", " konsa ", " kaun ")) {
            // Questions are conversation history, not facts about the user.
            if (!has(s, "pasand hai", "mera naam", "telegram username")) return null;
        }
        boolean fact = has(s,
                " mera naam ", " mujhe ", " meri pasand ", " mera college ",
                " mera school ", " mera ghar ", " mera shahar ", " mera city ",
                " mera exam ", " mera birthday ", " meri birthday ",
                " mera favourite ", " mera favorite ", " telegram username ",
                " ka email ", " allergy hai ", " me padhta ", " mein padhta ",
                " mera dost ", " meri class ", " mera course ", " meri branch ",
                " mera subject ", " roz ", " har roz ", " mujhe pasand ",
                " mera kaam ", " meri umar ", " mera gaon ", " mera pata ",
                " me padhti ", " mein padhti ");
        if (s.contains(" mujhe ") && !has(s, "pasand", "allergy", "chahiye")) {
            fact = false;
        }
        if (Pattern.compile("^\\s*(?:jarvis\\s+)?main\\s+.+\\s+(?:hu|hoon|hun)\\s*$")
                .matcher(lower(cmd)).find()) {
            fact = true;
        }
        if (!fact) return null;
        String clean = cmd.trim().replaceAll("\\s+", " ");
        return clean.length() <= 220 ? clean : null;
    }
}
