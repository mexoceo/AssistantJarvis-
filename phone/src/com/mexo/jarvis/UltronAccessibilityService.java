package com.mexo.jarvis;

import android.accessibilityservice.AccessibilityService;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.accessibilityservice.GestureDescription;
import android.graphics.Bitmap;
import android.graphics.Path;
import android.graphics.Rect;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.view.Display;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Toast;

import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Executor;

/**
 * App khol ke andar kaam (Accessibility ON ho tabhi).
 *  - SEND: chat me message type karke SEND khud dabata hai (final send).
 *  - PROMPT: AI app (ChatGPT/Gemini/Claude...) me prompt likh ke
 *    Send/Generate khud dabata hai, phir image banne ka intezaar karke
 *    batata hai.
 *  - DOWNLOAD: bani image ka download/save button dabata hai, na mile
 *    to image par long-press, phir bhi na ho to screenshot boli hui
 *    folder me save karke saaf batata hai.
 * Login/CAPTCHA/OTP dikhe to ruk ke Mexo ko bolta hai, khud nahi bharta.
 * Sirf wahi kaam karta hai jo Mexo ne bola ho (pending task).
 */
public class UltronAccessibilityService extends AccessibilityService {

    public static volatile UltronAccessibilityService instance;

    private static final int MODE_SEND = 1, MODE_PROMPT = 2,
            MODE_WATCH = 3, MODE_DOWNLOAD = 4;
    private static int mode = 0;
    private static String pendingPackage;
    private static String pendingRecipient;
    private static String pendingMessage;
    private static String pendingFolder;
    private static long pendingSince;
    private static long pendingTimeoutMs = 60_000;
    private static boolean typed;
    private final Handler handler = new Handler(Looper.getMainLooper());

    /** Chat message final send. */
    public static void queueSend(String pkg, String recipient, String message) {
        mode = MODE_SEND;
        pendingPackage = pkg;
        pendingRecipient = recipient;
        pendingMessage = message;
        pendingSince = System.currentTimeMillis();
        pendingTimeoutMs = 90_000;
        typed = false;
    }

    /** AI app me prompt likh ke bhejo, image ho to banne ka wait bhi. */
    public static void queuePrompt(String pkg, String appLabel,
                                   String prompt, boolean image) {
        mode = MODE_PROMPT;
        pendingPackage = pkg;
        pendingRecipient = appLabel;
        pendingMessage = prompt;
        pendingFolder = image ? "image" : null;
        pendingSince = System.currentTimeMillis();
        pendingTimeoutMs = 90_000;
        typed = false;
    }

    /** Screen par bani image download karke folder me save karo. */
    public static void queueDownload(String pkg, String folder) {
        mode = MODE_DOWNLOAD;
        pendingPackage = pkg;
        pendingFolder = folder == null || folder.isEmpty() ? "JARVIS" : folder;
        pendingMessage = "download";
        pendingSince = System.currentTimeMillis();
        pendingTimeoutMs = 45_000;
        typed = false;
    }

    public static boolean isRunning() {
        return instance != null;
    }

    public static boolean hasPending() {
        return mode != 0 && pendingMessage != null
                && System.currentTimeMillis() - pendingSince < pendingTimeoutMs;
    }

    @Override
    protected void onServiceConnected() {
        instance = this;
    }

    @Override
    public void onDestroy() {
        if (instance == this) instance = null;
        super.onDestroy();
    }

    @Override
    public void onInterrupt() { }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (!hasPending()) {
            if (mode != 0 && pendingMessage != null) {
                // Samay khatm: saaf batao, chupchaap gayab nahi
                if (mode == MODE_PROMPT) {
                    tellMain("automation_error",
                            pendingRecipient + " me prompt likhne ki jagah "
                            + "nahi mili, Sir. App khula hai, login check karke "
                            + "phir bolo.");
                } else if (mode == MODE_WATCH) {
                    tellMain("automation_error",
                            "Image banne me zyada time lag raha hai, Sir. "
                            + "App me dekh lo, ban jaye to bolo "
                            + "\"image download kar lo\".");
                } else if (mode == MODE_DOWNLOAD) {
                    screenshotFallback();
                    return;
                }
                clearPending();
            }
            return;
        }
        if (event == null) return;
        CharSequence pkg = event.getPackageName();
        if (pkg == null || pendingPackage == null
                || !pendingPackage.equals(pkg.toString())) return;
        handler.removeCallbacksAndMessages(null);
        handler.postDelayed(this::tryTask, 450);
    }

    // ---------- v8.9 LIVE screen kaam (aankhon ke saamne) ----------
    /**
     * Screen par asal me kaam karo: pehla result, scroll, back, tab,
     * copy, link dabao, screenshot. Jawab wali line wapas deta hai.
     * Banking/OTP screen par ruk jata hai.
     */
    public String liveAction(LiveScreen.Action action, String arg) {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) {
            return "Screen nahi dikh rahi, Mexo. App khol ke phir bolo.";
        }
        try {
            String pkg = root.getPackageName() == null ? ""
                    : root.getPackageName().toString();
            if (LiveScreen.isSensitiveScreen(pkg, screenText(root))) {
                return "Ye banking/OTP wali screen lagti hai, Mexo. "
                        + "Yahan main ruk raha hu, khud kuch nahi karunga.";
            }
            switch (action) {
                case BACK:
                    return performGlobalAction(GLOBAL_ACTION_BACK)
                            ? "Back kar diya, Mexo." : "Back nahi hua, Mexo.";
                case SCROLL_DOWN:
                    return scrollScreen(root, true)
                            ? "Neeche scroll kar diya, Mexo."
                            : "Scroll nahi hua, Mexo.";
                case SCROLL_UP:
                    return scrollScreen(root, false)
                            ? "Upar scroll kar diya, Mexo."
                            : "Scroll nahi hua, Mexo.";
                case OPEN_FIRST:
                    return openFirstResult(root)
                            ? "Pehla wala khol diya, Mexo. Dekho screen par."
                            : "Pehla result nahi mila, Mexo. Thoda scroll karke bolo.";
                case NEW_TAB:
                    return tapByLabel(root, new String[]{"new tab", "naya tab"})
                            ? "Naya tab khol diya, Mexo."
                            : "Naya tab wala button nahi mila, Mexo. "
                            + "Browser ke tab wale nishan par tap karo.";
                case TAP_TEXT:
                    return tapByLabel(root, new String[]{arg})
                            ? "\"" + arg + "\" dabaa diya, Mexo."
                            : "\"" + arg + "\" screen par nahi mila, Mexo.";
                case COPY_TEXT:
                    return copyScreenText(root);
                case SCREENSHOT:
                    pendingFolder = "JARVIS";
                    screenshotFallback();
                    return "Screenshot le raha hu, Mexo. Pictures/JARVIS me milega.";
                default:
                    return "Ye live kaam samajh nahi aaya, Mexo.";
            }
        } catch (Exception e) {
            return "Live kaam nahi hua, Mexo: " + e.getMessage();
        } finally {
            root.recycle();
        }
    }

    private boolean scrollScreen(AccessibilityNodeInfo root, boolean down) {
        // Pehle scrollable node, warna ungli jaisa swipe gesture.
        java.util.ArrayDeque<AccessibilityNodeInfo> q =
                new java.util.ArrayDeque<>();
        q.add(root);
        while (!q.isEmpty()) {
            AccessibilityNodeInfo n = q.poll();
            if (n == null) continue;
            if (n.isScrollable() && n.isVisibleToUser()) {
                boolean ok = n.performAction(down
                        ? AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
                        : AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD);
                if (ok) return true;
            }
            for (int i = 0; i < n.getChildCount(); i++) {
                AccessibilityNodeInfo c = n.getChild(i);
                if (c != null) q.add(c);
            }
        }
        Rect r = new Rect();
        root.getBoundsInScreen(r);
        int cx = r.centerX();
        int y1 = down ? (int) (r.height() * 0.75) : (int) (r.height() * 0.30);
        int y2 = down ? (int) (r.height() * 0.30) : (int) (r.height() * 0.75);
        Path path = new Path();
        path.moveTo(cx, y1);
        path.lineTo(cx, y2);
        GestureDescription gesture = new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(
                        path, 0, 350))
                .build();
        return dispatchGesture(gesture, null, null);
    }

    private boolean openFirstResult(AccessibilityNodeInfo root) {
        // Search box ke neeche sabse upar wala lamba clickable text = pehla result.
        AccessibilityNodeInfo best = null;
        int bestTop = Integer.MAX_VALUE;
        java.util.ArrayDeque<AccessibilityNodeInfo> q =
                new java.util.ArrayDeque<>();
        q.add(root);
        while (!q.isEmpty()) {
            AccessibilityNodeInfo n = q.poll();
            if (n == null) continue;
            CharSequence text = n.getText();
            if (text != null && text.length() >= 18 && n.isVisibleToUser()) {
                Rect r = new Rect();
                n.getBoundsInScreen(r);
                if (r.top > 260 && r.top < bestTop) {
                    AccessibilityNodeInfo clickable = clickableOf(n);
                    if (clickable != null) {
                        best = clickable;
                        bestTop = r.top;
                    }
                }
            }
            for (int i = 0; i < n.getChildCount(); i++) {
                AccessibilityNodeInfo c = n.getChild(i);
                if (c != null) q.add(c);
            }
        }
        return best != null
                && best.performAction(AccessibilityNodeInfo.ACTION_CLICK);
    }

    private boolean tapByLabel(AccessibilityNodeInfo root, String[] labels) {
        java.util.ArrayDeque<AccessibilityNodeInfo> q =
                new java.util.ArrayDeque<>();
        q.add(root);
        while (!q.isEmpty()) {
            AccessibilityNodeInfo n = q.poll();
            if (n == null) continue;
            if (n.isVisibleToUser()) {
                String all = ((n.getText() == null ? "" : n.getText())
                        + " " + (n.getContentDescription() == null ? ""
                        : n.getContentDescription()))
                        .toLowerCase(Locale.ROOT);
                for (String label : labels) {
                    if (label != null && !label.isEmpty()
                            && all.contains(label.toLowerCase(Locale.ROOT))) {
                        AccessibilityNodeInfo clickable = clickableOf(n);
                        if (clickable != null && clickable.performAction(
                                AccessibilityNodeInfo.ACTION_CLICK)) {
                            return true;
                        }
                    }
                }
            }
            for (int i = 0; i < n.getChildCount(); i++) {
                AccessibilityNodeInfo c = n.getChild(i);
                if (c != null) q.add(c);
            }
        }
        return false;
    }

    private String copyScreenText(AccessibilityNodeInfo root) {
        String best = "";
        java.util.ArrayDeque<AccessibilityNodeInfo> q =
                new java.util.ArrayDeque<>();
        q.add(root);
        while (!q.isEmpty()) {
            AccessibilityNodeInfo n = q.poll();
            if (n == null) continue;
            CharSequence text = n.getText();
            if (text != null && text.length() > best.length()
                    && n.isVisibleToUser()) {
                best = text.toString();
            }
            for (int i = 0; i < n.getChildCount(); i++) {
                AccessibilityNodeInfo c = n.getChild(i);
                if (c != null) q.add(c);
            }
        }
        if (best.isEmpty()) return "Copy karne ko text nahi mila, Mexo.";
        try {
            ClipboardManager cm = (ClipboardManager)
                    getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("jarvis", best));
            }
        } catch (Exception ignored) { }
        String shown = best.length() > 80 ? best.substring(0, 80) + "..." : best;
        return "Copy kar diya, Mexo: \"" + shown + "\"";
    }

    private void clearPending() {
        mode = 0;
        pendingMessage = null;
        pendingPackage = null;
        typed = false;
    }

    private void tellMain(String key, String value) {
        Intent back = new Intent(this, MainActivity.class);
        back.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_CLEAR_TOP
                | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        back.putExtra(key, value);
        try { startActivity(back); } catch (Exception ignored) { }
    }

    private void tryTask() {
        if (!hasPending()) return;
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return;
        try {
            // Login/CAPTCHA/OTP: ruk jao, Mexo ko bolo
            if ((mode == MODE_PROMPT || mode == MODE_SEND) && !typed
                    && AppAutomation.looksLikeLoginOrCaptcha(screenText(root))
                    && findMessageInput(root) == null) {
                tellMain("automation_error",
                        pendingRecipient + " me login ya verification maang "
                        + "raha hai, Sir. Pehle khud login kar lo, phir bolo "
                        + "— main aage ka kaam kar dunga.");
                clearPending();
                return;
            }
            switch (mode) {
                case MODE_SEND: trySend(root); break;
                case MODE_PROMPT: tryPrompt(root); break;
                case MODE_WATCH: tryWatch(root); break;
                case MODE_DOWNLOAD: tryDownload(root); break;
                default: break;
            }
        } catch (Exception ignored) {
        } finally {
            root.recycle();
        }
    }

    private String screenText(AccessibilityNodeInfo root) {
        StringBuilder b = new StringBuilder();
        java.util.ArrayDeque<AccessibilityNodeInfo> q = new java.util.ArrayDeque<>();
        q.add(root);
        int seen = 0;
        while (!q.isEmpty() && seen < 220) {
            AccessibilityNodeInfo n = q.poll();
            if (n == null) continue;
            seen++;
            if (n.getText() != null) b.append(n.getText()).append(' ');
            if (n.getContentDescription() != null)
                b.append(n.getContentDescription()).append(' ');
            for (int i = 0; i < n.getChildCount(); i++) {
                AccessibilityNodeInfo c = n.getChild(i);
                if (c != null) q.add(c);
            }
        }
        return b.toString();
    }

    private boolean typeInto(AccessibilityNodeInfo input, String text) {
        Bundle args = new Bundle();
        args.putCharSequence(
                AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text);
        boolean ok = input.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args);
        if (!ok) {
            input.performAction(AccessibilityNodeInfo.ACTION_CLICK);
            input.performAction(AccessibilityNodeInfo.ACTION_FOCUS);
            ok = input.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args);
        }
        return ok;
    }

    private void trySend(AccessibilityNodeInfo root) {
        if (!typed) {
            AccessibilityNodeInfo input = findMessageInput(root);
            if (input == null) return;
            if (!typeInto(input, pendingMessage)) return;
            typed = true;
            handler.postDelayed(this::tryTask, 500);
            return;
        }
        AccessibilityNodeInfo send = findButton(root, true);
        if (send != null && send.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            String done = pendingRecipient;
            clearPending();
            tellMain("v6_sent_to", done);
        }
    }

    private void tryPrompt(AccessibilityNodeInfo root) {
        if (!typed) {
            AccessibilityNodeInfo input = findMessageInput(root);
            if (input == null) return;   // app abhi khul raha hai, wait
            if (!typeInto(input, pendingMessage)) return;
            typed = true;
            handler.postDelayed(this::tryTask, 600);
            return;
        }
        AccessibilityNodeInfo send = findButton(root, true);
        if (send == null) {
            // Kuch apps me Enter hi bhejna hota hai — button na mile to
            // thoda aur wait, phir timeout par saaf error aayega.
            handler.postDelayed(this::tryTask, 900);
            return;
        }
        if (!send.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return;
        String app = pendingRecipient;
        boolean image = "image".equals(pendingFolder);
        Toast.makeText(this, app + " me prompt bhej diya",
                Toast.LENGTH_SHORT).show();
        if (image) {
            // Image banne ka intezaar: download button dikhte hi batao
            mode = MODE_WATCH;
            typed = false;
            pendingSince = System.currentTimeMillis();
            pendingTimeoutMs = 180_000;
            handler.postDelayed(this::tryTask, 4000);
        } else {
            clearPending();
            tellMain("automation_done",
                    app + " me prompt likh ke bhej diya, Sir. Jawab app me "
                    + "aa raha hoga.");
        }
    }

    private void tryWatch(AccessibilityNodeInfo root) {
        if (findButton(root, false) != null) {
            String app = pendingRecipient;
            clearPending();
            tellMain("automation_done",
                    "Image ban gayi lagti hai, Sir. Bolo \"image download "
                    + "kar lo\" aur folder ka naam, main save kar dunga.");
            return;
        }
        handler.postDelayed(this::tryTask, 3000);
    }

    private void tryDownload(AccessibilityNodeInfo root) {
        AccessibilityNodeInfo btn = findButton(root, false);
        if (btn != null && btn.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            String folder = pendingFolder;
            long since = pendingSince;
            clearPending();
            // MainActivity nayi image dhundh ke boli folder me rakhega
            Intent back = new Intent(this, MainActivity.class);
            back.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_CLEAR_TOP
                    | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            back.putExtra("automation_download_folder", folder);
            back.putExtra("automation_download_since", since);
            try { startActivity(back); } catch (Exception ignored) { }
            return;
        }
        // Download button nahi: sabse badi image par long-press (save menu)
        if (!typed) {
            AccessibilityNodeInfo img = largestImage(root);
            if (img != null && img.performAction(
                    AccessibilityNodeInfo.ACTION_LONG_CLICK)) {
                typed = true;
                handler.postDelayed(this::tryTask, 900);
                return;
            }
        }
        handler.postDelayed(this::tryTask, 1200);
    }

    /** Download na mile to screenshot boli folder me, saaf bata ke. */
    private void screenshotFallback() {
        final String folder = pendingFolder == null ? "JARVIS" : pendingFolder;
        clearPending();
        if (Build.VERSION.SDK_INT < 30) {
            tellMain("automation_error",
                    "Download button nahi mila, Sir. Image par khud tap "
                    + "karke save kar lo.");
            return;
        }
        Executor exec = r -> handler.post(r);
        try {
            takeScreenshot(Display.DEFAULT_DISPLAY, exec,
                    new TakeScreenshotCallback() {
                        @Override
                        public void onSuccess(ScreenshotResult result) {
                            try {
                                Bitmap bmp = Bitmap.wrapHardwareBuffer(
                                        result.getHardwareBuffer(),
                                        result.getColorSpace());
                                if (bmp != null) {
                                    Bitmap soft = bmp.copy(
                                            Bitmap.Config.ARGB_8888, false);
                                    String path = saveBitmap(soft, folder);
                                    tellMain("automation_done",
                                            "Download button nahi mila, Sir, "
                                            + "to screen ka screenshot "
                                            + path + " me save kar diya. "
                                            + "Gallery me dikhega.");
                                    return;
                                }
                            } catch (Exception ignored) { }
                            tellMain("automation_error",
                                    "Image save nahi ho payi, Sir. App me "
                                    + "download button dabaa do.");
                        }

                        @Override
                        public void onFailure(int errorCode) {
                            tellMain("automation_error",
                                    "Download button nahi mila aur screenshot "
                                    + "bhi nahi liya gaya, Sir.");
                        }
                    });
        } catch (Exception e) {
            tellMain("automation_error",
                    "Image save nahi ho payi, Sir: " + e.getMessage());
        }
    }

    private String saveBitmap(Bitmap bitmap, String folder) {
        String name = "Jarvis-" + new SimpleDateFormat("yyyyMMdd-HHmmss",
                Locale.ENGLISH).format(new Date()) + ".png";
        String rel = "Pictures/" + folder;
        try {
            ContentValues values = new ContentValues();
            values.put(MediaStore.Images.Media.DISPLAY_NAME, name);
            values.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
            if (Build.VERSION.SDK_INT >= 29) {
                values.put(MediaStore.Images.Media.RELATIVE_PATH, rel);
            }
            Uri uri = getContentResolver().insert(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
            if (uri == null) return rel;
            try (OutputStream out = getContentResolver().openOutputStream(uri)) {
                if (out != null) bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
            }
            return rel + "/" + name;
        } catch (Exception e) {
            return rel;
        }
    }

    /** Likhne wala box: editable, hint me message/ask/type ho to pakka. */
    private AccessibilityNodeInfo findMessageInput(AccessibilityNodeInfo root) {
        AccessibilityNodeInfo fallback = null;
        java.util.ArrayDeque<AccessibilityNodeInfo> queue =
                new java.util.ArrayDeque<>();
        queue.add(root);
        while (!queue.isEmpty()) {
            AccessibilityNodeInfo node = queue.poll();
            if (node == null) continue;
            if (node.isEditable() && node.isVisibleToUser()) {
                String hint = node.getHintText() == null ? ""
                        : node.getHintText().toString();
                String desc = node.getContentDescription() == null ? ""
                        : node.getContentDescription().toString();
                String all = (hint + " " + desc).toLowerCase(Locale.ROOT);
                if (all.contains("message") || all.contains("type")
                        || all.contains("ask") || all.contains("prompt")
                        || all.contains("likho") || all.contains("text")
                        || all.contains("chat")) {
                    return node;
                }
                if (fallback == null) fallback = node;
            }
            for (int i = 0; i < node.getChildCount(); i++) {
                AccessibilityNodeInfo child = node.getChild(i);
                if (child != null) queue.add(child);
            }
        }
        return fallback;
    }

    /** send=true: Send/Generate button. false: Download/Save button. */
    private AccessibilityNodeInfo findButton(AccessibilityNodeInfo root,
                                             boolean send) {
        java.util.ArrayDeque<AccessibilityNodeInfo> queue =
                new java.util.ArrayDeque<>();
        queue.add(root);
        while (!queue.isEmpty()) {
            AccessibilityNodeInfo node = queue.poll();
            if (node == null) continue;
            if (node.isVisibleToUser()) {
                String desc = node.getContentDescription() == null ? ""
                        : node.getContentDescription().toString();
                String text = node.getText() == null ? ""
                        : node.getText().toString();
                boolean hit = send
                        ? AppAutomation.isSendLabel(desc)
                                || AppAutomation.isSendLabel(text)
                        : AppAutomation.isDownloadLabel(desc)
                                || AppAutomation.isDownloadLabel(text);
                if (hit) {
                    AccessibilityNodeInfo clickable = clickableOf(node);
                    if (clickable != null) return clickable;
                }
            }
            for (int i = 0; i < node.getChildCount(); i++) {
                AccessibilityNodeInfo child = node.getChild(i);
                if (child != null) queue.add(child);
            }
        }
        return null;
    }

    private AccessibilityNodeInfo largestImage(AccessibilityNodeInfo root) {
        AccessibilityNodeInfo best = null;
        long bestArea = 0;
        java.util.ArrayDeque<AccessibilityNodeInfo> queue =
                new java.util.ArrayDeque<>();
        queue.add(root);
        while (!queue.isEmpty()) {
            AccessibilityNodeInfo node = queue.poll();
            if (node == null) continue;
            String cls = node.getClassName() == null ? ""
                    : node.getClassName().toString();
            if (cls.contains("ImageView") && node.isVisibleToUser()) {
                Rect r = new Rect();
                node.getBoundsInScreen(r);
                long area = (long) r.width() * r.height();
                if (area > bestArea && r.width() > 200) {
                    bestArea = area;
                    best = node;
                }
            }
            for (int i = 0; i < node.getChildCount(); i++) {
                AccessibilityNodeInfo child = node.getChild(i);
                if (child != null) queue.add(child);
            }
        }
        return best;
    }

    private AccessibilityNodeInfo clickableOf(AccessibilityNodeInfo node) {
        AccessibilityNodeInfo cur = node;
        int depth = 0;
        while (cur != null && depth < 5) {
            if (cur.isClickable()) return cur;
            cur = cur.getParent();
            depth++;
        }
        return null;
    }
}
