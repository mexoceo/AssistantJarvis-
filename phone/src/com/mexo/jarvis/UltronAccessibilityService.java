package com.mexo.jarvis;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.List;

/**
 * v6.0: App khol ke andar kaam.
 * Mexo Accessibility ON kare to: chat khulne par message type karke
 * SEND button dabata hai. OFF ho to ye service chalti hi nahi,
 * purana draft wala tareeka rehta hai.
 * Sirf wahi kaam karta hai jo Mexo ne bola ho (pending task), khud se
 * kuch nahi padhta/bhejta.
 */
public class UltronAccessibilityService extends AccessibilityService {

    public static volatile UltronAccessibilityService instance;

    private static String pendingPackage;
    private static String pendingRecipient;
    private static String pendingMessage;
    private static long pendingSince;
    private static boolean typed;
    private final Handler handler = new Handler(Looper.getMainLooper());

    /** MainActivity se: is app me is bande ko ye message bhej do. */
    public static void queueSend(String pkg, String recipient, String message) {
        pendingPackage = pkg;
        pendingRecipient = recipient;
        pendingMessage = message;
        pendingSince = System.currentTimeMillis();
        typed = false;
    }

    public static boolean isRunning() {
        return instance != null;
    }

    public static boolean hasPending() {
        return pendingMessage != null
                && System.currentTimeMillis() - pendingSince < 60_000;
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
            pendingMessage = null;
            return;
        }
        if (event == null) return;
        CharSequence pkg = event.getPackageName();
        if (pkg == null || pendingPackage == null
                || !pendingPackage.equals(pkg.toString())) return;
        // Thoda ruk ke try karo, screen settle ho jaye.
        handler.removeCallbacksAndMessages(null);
        handler.postDelayed(this::trySend, 450);
    }

    private void trySend() {
        if (!hasPending()) return;
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return;
        try {
            if (!typed) {
                AccessibilityNodeInfo input = findMessageInput(root);
                if (input == null) return; // chat screen abhi nahi khuli
                Bundle args = new Bundle();
                args.putCharSequence(
                        AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,
                        pendingMessage);
                boolean ok = input.performAction(
                        AccessibilityNodeInfo.ACTION_SET_TEXT, args);
                if (!ok) {
                    input.performAction(AccessibilityNodeInfo.ACTION_CLICK);
                    input.performAction(AccessibilityNodeInfo.ACTION_FOCUS);
                    ok = input.performAction(
                            AccessibilityNodeInfo.ACTION_SET_TEXT, args);
                }
                if (!ok) return;
                typed = true;
                handler.postDelayed(this::trySend, 500);
                return;
            }
            AccessibilityNodeInfo send = findSendButton(root);
            if (send != null) {
                boolean clicked = send.performAction(
                        AccessibilityNodeInfo.ACTION_CLICK);
                if (clicked) {
                    String done = pendingRecipient;
                    pendingMessage = null;
                    pendingPackage = null;
                    typed = false;
                    Intent back = new Intent(this, MainActivity.class);
                    back.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                            | Intent.FLAG_ACTIVITY_CLEAR_TOP
                            | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                    back.putExtra("v6_sent_to", done);
                    try { startActivity(back); } catch (Exception ignored) { }
                }
            }
        } catch (Exception ignored) {
        } finally {
            root.recycle();
        }
    }

    /** Message likhne wala box: editable node, hint me message/type ho to pakka. */
    private AccessibilityNodeInfo findMessageInput(AccessibilityNodeInfo root) {
        AccessibilityNodeInfo fallback = null;
        java.util.ArrayDeque<AccessibilityNodeInfo> queue =
                new java.util.ArrayDeque<>();
        queue.add(root);
        while (!queue.isEmpty()) {
            AccessibilityNodeInfo node = queue.poll();
            if (node == null) continue;
            if (node.isEditable() && node.isVisibleToUser()) {
                String hint = "";
                if (node.getHintText() != null) hint = node.getHintText().toString();
                String desc = node.getContentDescription() == null ? ""
                        : node.getContentDescription().toString();
                String all = (hint + " " + desc).toLowerCase();
                if (all.contains("message") || all.contains("type")
                        || all.contains("likho") || all.contains("text")) {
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

    /** Send button: contentDescription/text me send/bhejo, clickable. */
    private AccessibilityNodeInfo findSendButton(AccessibilityNodeInfo root) {
        String[] labels = {"Send", "send", "Bhejo", "bhejo", "Send message"};
        for (String label : labels) {
            List<AccessibilityNodeInfo> found =
                    root.findAccessibilityNodeInfosByText(label);
            if (found != null) {
                for (AccessibilityNodeInfo n : found) {
                    AccessibilityNodeInfo clickable = clickableOf(n);
                    if (clickable != null && clickable.isVisibleToUser()) {
                        return clickable;
                    }
                }
            }
        }
        // Description se dhundho (WhatsApp ka send button aisa hi hai).
        java.util.ArrayDeque<AccessibilityNodeInfo> queue =
                new java.util.ArrayDeque<>();
        queue.add(root);
        while (!queue.isEmpty()) {
            AccessibilityNodeInfo node = queue.poll();
            if (node == null) continue;
            CharSequence desc = node.getContentDescription();
            if (desc != null) {
                String d = desc.toString().toLowerCase();
                if ((d.equals("send") || d.contains("send message")
                        || d.contains("bhejo")) && node.isVisibleToUser()) {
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
