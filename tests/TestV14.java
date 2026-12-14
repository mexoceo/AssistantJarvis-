import java.nio.file.*;
/** v8.8: Zeno hamesha 2D pehle jaisi, Jarvis NEW me 3D. */
public class TestV14 {
    static int pass = 0, fail = 0;
    static void ok(boolean c, String name) {
        if (c) pass++; else { fail++; System.out.println("FAIL: " + name); }
    }
    public static void main(String[] args) throws Exception {
        String main = Files.readString(Path.of(
            "phone/src/com/mexo/jarvis/MainActivity.java"));
        String build = Files.readString(Path.of("phone/build.sh"));
        ok(!main.contains("female3d"), "Zeno 3D view phone se gaya");
        ok(main.contains("female ? View.VISIBLE : View.GONE"),
           "Zeno 2D NEW/CLASSIC dono me dikhe");
        ok(main.contains("new Head3DView(this, false)"),
           "Jarvis 3D view barkarar");
        ok(main.contains("(!female && !classic) ? View.VISIBLE : View.GONE"),
           "Jarvis NEW me 3D dikhe");
        ok(main.contains("(!female && classic) ? View.VISIBLE : View.GONE"),
           "Jarvis CLASSIC me 2D dikhe");
        ok(main.contains("v8.12"), "version v8.12");
        ok(build.contains("--version-code 25 --version-name 8.12"),
           "build versionCode 25 / 8.12");
        ok(main.contains("AppAutomation") || main.contains("automation"),
           "AI automation barkarar");
        System.out.println("TestV14: " + pass + " pass, " + fail + " fail");
        if (fail > 0) System.exit(1);
    }
}
