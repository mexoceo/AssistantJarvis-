import com.mexo.jarvis.CommandParser;
import com.mexo.jarvis.OfflineRouter;
import com.mexo.jarvis.V5Engine;
import com.mexo.jarvis.V6Engine;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Calendar;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** v6.0 Ultron unit tests — pure logic. Chalao: bash tests/run_tests.sh */
public class TestV6 {
    static int pass = 0, fail = 0;

    static void check(String name, boolean cond) {
        if (cond) { pass++; System.out.println("PASS " + name); }
        else { fail++; System.out.println("FAIL " + name); }
    }
    static void offline(String cmd) {
        check("OFFLINE: " + cmd, OfflineRouter.isOffline(cmd));
    }
    static void online(String cmd) {
        check("ONLINE: " + cmd, !OfflineRouter.isOffline(cmd));
    }

    public static void main(String[] args) throws Exception {
        // 8. System ON/OFF + wake
        check("system on", V6Engine.isSystemOn("system on karo"));
        check("system off voice", V6Engine.isSystemOff("system band karo"));
        check("wake hey ultron", V6Engine.isWakePhrase("Hey Ultron"));
        check("wake command baad wala",
                "battery kitni hai".equals(
                        V6Engine.commandAfterWake("hey ultron battery kitni hai")));
        check("wake nahi", !V6Engine.isWakePhrase("battery kitni hai"));
        offline("system on karo");
        offline("system band karo");

        // 1/6/11. Screen / screenshot / folder
        check("screen dekho", V6Engine.isScreenLook("screen dekho kya kami hai"));
        check("screenshot", V6Engine.isScreenshot("screenshot lo"));
        check("folder Download/Ultron", "Download/Ultron".equals(
                V6Engine.screenshotFolder(
                        "screenshot leke Download/Ultron folder me save karo")));
        check("folder sanitize .. hatao",
                "etc/passwd".equals(V6Engine.sanitizeFolder("../etc/passwd"))
                        || "etc/passwd".equals(
                                V6Engine.sanitizeFolder("..//etc/passwd")));
        online("screen dekho kya kami hai");
        offline("screenshot lo");

        // 3. App khol ke send parse
        V6Engine.SendTask t1 = V6Engine.parseSendTask(
                "WhatsApp kholo Rahul ko hii bhejo");
        check("send whatsapp parse", t1 != null
                && "whatsapp".equals(t1.app)
                && t1.recipient.contains("rahul")
                && "hii".equals(t1.message));
        V6Engine.SendTask t2 = V6Engine.parseSendTask(
                "Rahul ko WhatsApp par kal aaunga bhejo");
        check("send whatsapp 2", t2 != null && t2.message.contains("kal"));
        V6Engine.SendTask t3 = V6Engine.parseSendTask(
                "telegram par @rahul ko hii bhejo");
        check("send telegram parse", t3 != null
                && "telegram".equals(t3.app));
        check("send bina message null",
                V6Engine.parseSendTask("whatsapp kholo") == null);
        offline("WhatsApp kholo Rahul ko hii bhejo");

        // 7. Call answer/reject
        check("haan uthao", V6Engine.isAnswerCall("haan uthao"));
        check("kaato", V6Engine.isRejectCall("call kaato"));
        check("mat uthao reject hai answer nahi",
                V6Engine.isRejectCall("mat uthao")
                        && !V6Engine.isAnswerCall("mat uthao"));

        // 9. Improvement
        check("improvement note", "voice tez karo".equals(
                V6Engine.improvementNote(
                        "improvement note karo voice tez karo")));
        check("improvement list", V6Engine.isImprovementList(
                "improvement list batao"));
        check("feature request", V6Engine.isFeatureRequest(
                "naya feature daalo apne andar"));
        offline("improvement note karo voice tez karo");
        offline("improvement list batao");

        // 10. Voice change
        check("awaaz gehri", "deeper".equals(
                V6Engine.voiceChange("awaaz aur gehri karo")));
        check("awaaz normal", "normal".equals(
                V6Engine.voiceChange("normal awaaz karo")));
        check("awaaz badlo cycle", "cycle".equals(
                V6Engine.voiceChange("awaaz badlo")));
        offline("awaaz aur gehri karo");

        // 12. Schedule post
        check("schedule instagram", V6Engine.isSchedulePost(
                "kal 7 baje instagram post schedule karo caption hello"));
        check("schedule caption", "hello doston".equals(
                V6Engine.scheduleCaption(
                        "kal 7 baje instagram post schedule karo caption hello doston")));
        check("schedule list", V6Engine.isScheduleList("schedule list batao"));
        check("schedule cancel", V6Engine.isScheduleCancel(
                "instagram schedule cancel karo"));
        check("post kaise hoga", V6Engine.isPostHowTo(
                "instagram post kaise hoga"));
        Calendar base = Calendar.getInstance();
        base.set(2026, Calendar.DECEMBER, 13, 10, 0, 0);
        base.set(Calendar.MILLISECOND, 0);
        long when = V6Engine.parseWhenMillis("kal 7 baje", base.getTimeInMillis());
        Calendar got = Calendar.getInstance();
        got.setTimeInMillis(when);
        check("kal 7 baje parse", got.get(Calendar.DAY_OF_MONTH) == 14
                && got.get(Calendar.HOUR_OF_DAY) == 7);
        long rel = V6Engine.parseWhenMillis("2 ghante baad post",
                base.getTimeInMillis());
        check("2 ghante baad", rel == base.getTimeInMillis() + 2 * 3600_000L);
        long eve = V6Engine.parseWhenMillis("aaj shaam 6 baje",
                base.getTimeInMillis());
        got.setTimeInMillis(eve);
        check("shaam 6 = 18", got.get(Calendar.HOUR_OF_DAY) == 18);
        V6Engine.ScheduledPost sp = new V6Engine.ScheduledPost();
        sp.id = 42; sp.whenMillis = when; sp.platform = "instagram";
        sp.caption = "hello | doston"; sp.done = false;
        V6Engine.ScheduledPost sp2 =
                V6Engine.ScheduledPost.parse(sp.serialize());
        check("schedule serialize roundtrip", sp2 != null && sp2.id == 42
                && "instagram".equals(sp2.platform));
        check("post howto telegram bot",
                V6Engine.postHowTo("telegram", true).contains("bot"));
        check("post howto instagram sach",
                V6Engine.postHowTo("instagram", false).contains("Post tap"));
        offline("kal 7 baje instagram post schedule karo caption hello");
        offline("schedule list batao");

        // 4. File kinds + zip/docx read (asal bytes par)
        check("kind zip", V6Engine.fileKind("a.zip", null)
                == V6Engine.FileKind.ZIP);
        check("kind video", V6Engine.fileKind("a.mp4", null)
                == V6Engine.FileKind.VIDEO);
        check("kind pdf", V6Engine.fileKind("a.pdf", null)
                == V6Engine.FileKind.PDF);
        check("kind docx", V6Engine.fileKind("a.docx", null)
                == V6Engine.FileKind.DOCX);
        ByteArrayOutputStream zipBytes = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(zipBytes)) {
            zos.putNextEntry(new ZipEntry("notes.txt"));
            zos.write("College Bansal hai".getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
            zos.putNextEntry(new ZipEntry("photo.jpg"));
            zos.write(new byte[]{1, 2, 3});
            zos.closeEntry();
        }
        V6Engine.ZipRead zip = V6Engine.readZip(
                new ByteArrayInputStream(zipBytes.toByteArray()), 10000);
        check("zip list 2 entries", zip.entries.size() == 2);
        check("zip text padha", zip.text.toString().contains("Bansal"));
        ByteArrayOutputStream docxBytes = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(docxBytes)) {
            zos.putNextEntry(new ZipEntry("word/document.xml"));
            zos.write(("<w:document><w:p><w:r><w:t>Hello Mexo</w:t></w:r></w:p>"
                    + "<w:p><w:r><w:t>Dusri line</w:t></w:r></w:p></w:document>")
                    .getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
        }
        String docx = V6Engine.readDocxText(
                new ByteArrayInputStream(docxBytes.toByteArray()), 10000);
        check("docx text", docx.contains("Hello Mexo")
                && docx.contains("Dusri line"));
        check("duration format", "2 minute 5 second".equals(
                V6Engine.formatDuration(125000)));

        // Memory: auto-learn + recall + secret guard (logic level)
        check("auto-learn college", CommandParser.autoLearnFact(
                "mera college Bansal hai") != null);
        check("auto-learn pasand", CommandParser.autoLearnFact(
                "mujhe lofi gaane pasand hain") != null);
        check("sawaal fact nahi", CommandParser.autoLearnFact(
                "mera college kaunsa hai?") == null);
        List<String> mem = Arrays.asList(
                "mera college Bansal hai",
                "mujhe lofi gaane pasand hain",
                "Mummy ka birthday 5 May hai");
        List<String> hits = V5Engine.semanticRecall(
                "mera college kaunsa hai", mem, 3);
        check("college recall", !hits.isEmpty()
                && hits.get(0).contains("Bansal"));
        offline("memory export karo");
        offline("memory import karo");
        offline("meri pasand kya hai");
        offline("kal kya baat hui thi");
        offline("mera college kaunsa hai");
        offline("saari yaad mita do");

        // Regression: purane command route
        offline("hii");
        offline("tumhe kisne banaya");
        offline("battery kitni hai");
        offline("torch chalu karo");
        offline("padhai mode lagao");
        offline("5 minute ka timer lagao");
        online("aaj ki latest news batao");
        online("mausam kaisa hai");

        System.out.println("TestV6: " + pass + " pass, " + fail + " fail");
        if (fail > 0) System.exit(1);
    }
}
