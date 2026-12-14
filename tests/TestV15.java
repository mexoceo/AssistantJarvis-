import com.mexo.jarvis.V89Engine;
import com.mexo.jarvis.LiveScreen;
import com.mexo.jarvis.V6Engine;
import java.nio.file.*;

/** v8.10: noise, fast, saaf screen, kami txt, mic toggle, hey zeno/jarvis. */
public class TestV15 {
    static int pass = 0, fail = 0;
    static void ok(boolean c, String name) {
        if (c) pass++; else { fail++; System.out.println("FAIL: " + name); }
    }
    public static void main(String[] args) throws Exception {
        // Mic toggle state
        ok(V89Engine.micTap(V89Engine.MicState.MUTED)
                == V89Engine.MicState.LISTENING, "mute dabao = sunna shuru");
        ok(V89Engine.micTap(V89Engine.MicState.LISTENING)
                == V89Engine.MicState.MUTED, "sunte dabao = mute");
        ok(V89Engine.micTap(V89Engine.MicState.SPEAKING)
                == V89Engine.MicState.MUTED, "bolte dabao = mute");
        ok(V89Engine.micLabel(V89Engine.MicState.MUTED).contains("MIC OFF"),
                "mute label saaf");
        ok(V89Engine.micLabel(V89Engine.MicState.LISTENING).contains("SUN RAHA"),
                "listening label saaf");
        // Wake character
        ok("zeno".equals(V89Engine.wakeCharacter("hey zeno battery batao")),
                "hey zeno = zeno");
        ok("jarvis".equals(V89Engine.wakeCharacter("hey jarvis battery batao")),
                "hey jarvis = jarvis");
        ok("jarvis".equals(V89Engine.wakeCharacter("hey ultron suno")),
                "hey ultron = jarvis");
        ok(V89Engine.wakeCharacter("battery batao") == null,
                "bina wake koi character nahi");
        ok("battery batao".equals(
                V89Engine.commandAfterWake("hey zeno battery batao")),
                "wake ke baad command");
        ok(V6Engine.isWakePhrase("hey zeno"), "V6 wake hey zeno");
        ok("zeno".equals(V6Engine.wakeCharacter("zeno suno")),
                "zeno suno wake");
        // Kami note parse
        ok("mic dheere sunta hai".equals(
                V89Engine.kamiNote("ye kami hai mic dheere sunta hai")),
                "ye kami hai parse");
        ok("awaaz kat ti hai".equals(
                V89Engine.kamiNote("note karo awaaz kat ti hai")),
                "note karo parse");
        ok("screen par shor hai".equals(V89Engine.kamiNote(
                "hey zeno ye kami hai screen par shor hai")),
                "wake ke saath kami");
        ok(V89Engine.kamiNote("battery batao") == null,
                "aam command kami nahi");
        ok(V89Engine.kamiNote("note karo") == null,
                "khali note karo kami nahi");
        ok(V89Engine.isKamiList("kami list batao"), "kami list");
        ok(V89Engine.isKamiShare("kami wali file bhejo"), "kami share");
        ok(V89Engine.kamiLine("test kami", "2026-12-14 14:38")
                .equals("- [ ] test kami  (2026-12-14 14:38)\n"),
                "kami txt line tareekh ke saath");
        ok("mic dheere hai".equals(
                V6Engine.improvementNote("ye kami hai mic dheere hai")),
                "V6 improvement kami shabd");
        // Noise / saaf / fast
        ok(V89Engine.noiseReduceDefault(), "noise kam default ON");
        ok(V89Engine.cleanScreenDefault(), "saaf screen default");
        ok(V89Engine.latencyLabel(420).contains("420ms"), "latency ms");
        ok(V89Engine.latencyLabel(1500).contains("1.5s"), "latency sec");
        ok(V89Engine.partialFastCommand("ruko"), "partial ruko turant");
        ok(!V89Engine.partialFastCommand("battery batao"),
                "partial aam command final par");
        ok(V89Engine.wakeLimitText().contains("force-stop")
                && V89Engine.wakeLimitText().contains("power off"),
                "wake limit sach saaf");
        // Code wiring static check
        String main = Files.readString(Path.of(
                "phone/src/com/mexo/jarvis/MainActivity.java"));
        String svc = Files.readString(Path.of(
                "phone/src/com/mexo/jarvis/SystemService.java"));
        String store = Files.readString(Path.of(
                "phone/src/com/mexo/jarvis/V6Store.java"));
        String build = Files.readString(Path.of("phone/build.sh"));
        ok(main.contains("Noise kam karo"), "settings noise toggle");
        ok(main.contains("AutomaticGainControl"), "AGC laga");
        ok(main.contains("consoleViews"), "console panels CONTROLS peeche");
        ok(main.contains("Kami Note dekho (improvements.txt)"),
                "settings kami note");
        ok(main.contains("micMuted"), "mic mute state");
        ok(svc.contains("Hey Zeno") && svc.contains("speakAs"),
                "service hey zeno + character awaaz");
        ok(store.contains("improvements.txt"), "kami txt file");
        ok(build.contains("--version-code 23 --version-name 8.10"),
                "build 23 / 8.10");
        ok(main.contains("v8.10"), "version v8.10");
        ok(Files.exists(Path.of(
                "phone/src/com/mexo/jarvis/BootReceiver.java")),
                "boot receiver");
        // Live screen kaam
        LiveScreen.Result r1 = LiveScreen.parse(
                "browser me cricket score search karo");
        ok(r1.action == LiveScreen.Action.BROWSER_SEARCH
                && r1.arg.equals("cricket score"), "live browser search");
        ok(LiveScreen.parse("pehla wala kholo").action
                == LiveScreen.Action.OPEN_FIRST, "live pehla kholo");
        ok(LiveScreen.parse("neeche scroll karo").action
                == LiveScreen.Action.SCROLL_DOWN, "live scroll down");
        ok(LiveScreen.parse("upar scroll karo").action
                == LiveScreen.Action.SCROLL_UP, "live scroll up");
        ok(LiveScreen.parse("back karo").action
                == LiveScreen.Action.BACK, "live back");
        ok(LiveScreen.parse("naya tab kholo").action
                == LiveScreen.Action.NEW_TAB, "live naya tab");
        ok(LiveScreen.parse("ye text copy karo").action
                == LiveScreen.Action.COPY_TEXT, "live copy");
        LiveScreen.Result r2 = LiveScreen.parse("score wala link dabao");
        ok(r2.action == LiveScreen.Action.TAP_TEXT
                && r2.arg.equals("score"), "live link dabao");
        ok(LiveScreen.parse("battery batao").action
                == LiveScreen.Action.NONE, "aam command live nahi");
        ok(LiveScreen.isSensitiveScreen("com.bank.app", ""),
                "banking screen sensitive");
        ok(LiveScreen.isSensitiveScreen("com.android.chrome",
                "enter upi pin"), "upi pin sensitive");
        ok(!LiveScreen.isSensitiveScreen("com.android.chrome",
                "cricket score"), "browser sensitive nahi");
        String svc2 = Files.readString(Path.of(
                "phone/src/com/mexo/jarvis/SystemService.java"));
        ok(svc2.contains("liveMode") && svc2.contains("handleLiveHeard"),
                "dusre app par sunna jaari");
        ok(Files.exists(Path.of(
                "phone/src/com/mexo/jarvis/FloatingMicService.java")),
                "floating mic service");
        ok(main.contains("handleLiveCommand")
                && main.contains("Floating mic"), "main live + floating");
        System.out.println("TestV15: " + pass + " pass, " + fail + " fail");
        if (fail > 0) System.exit(1);
    }
}
