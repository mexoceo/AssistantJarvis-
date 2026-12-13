package com.mexo.jarvis;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/** Local routines, background tasks and last briefing for the HUD panels. */
public class CommandCenterStore {
    private final SharedPreferences prefs;

    public CommandCenterStore(Context ctx) {
        prefs = ctx.getSharedPreferences("jarvis_command_center", Context.MODE_PRIVATE);
    }

    public static class Routine {
        public long id;
        public String title;
        public String action;
        public int hour;
        public int minute;
        public int daysMask; // bit 0=Sunday ... bit 6=Saturday; 0 = every day
        public boolean enabled = true;

        public String describe() {
            String days;
            if (daysMask == 0 || daysMask == 0x7f) days = "har roz";
            else if (daysMask == 0x3e) days = "weekdays";
            else if (daysMask == 0x41) days = "weekend";
            else {
                String[] names = {"Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"};
                List<String> picked = new ArrayList<>();
                for (int i = 0; i < 7; i++) {
                    if ((daysMask & (1 << i)) != 0) picked.add(names[i]);
                }
                days = String.join("/", picked);
            }
            return String.format("%s %02d:%02d — %s%s", days, hour, minute,
                    title, enabled ? "" : " (band)");
        }

        public long nextTrigger() {
            Calendar now = Calendar.getInstance();
            for (int add = 0; add < 8; add++) {
                Calendar c = (Calendar) now.clone();
                c.add(Calendar.DAY_OF_YEAR, add);
                c.set(Calendar.HOUR_OF_DAY, hour);
                c.set(Calendar.MINUTE, minute);
                c.set(Calendar.SECOND, 0);
                c.set(Calendar.MILLISECOND, 0);
                int dow = c.get(Calendar.DAY_OF_WEEK) - 1; // Sunday=0
                boolean dayOk = daysMask == 0 || (daysMask & (1 << dow)) != 0;
                if (dayOk && c.getTimeInMillis() > now.getTimeInMillis()) {
                    return c.getTimeInMillis();
                }
            }
            return now.getTimeInMillis() + 24L * 60 * 60 * 1000;
        }
    }

    public static class TaskItem {
        public long id;
        public String title;
        public String status; // RUNNING / DONE / FAILED
        public long createdAt;
        public String result;

        public String describe() {
            return status + " — " + title;
        }
    }

    public synchronized List<Routine> routines() {
        List<Routine> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(prefs.getString("routines", "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                Routine r = new Routine();
                r.id = o.optLong("id");
                r.title = o.optString("title", "Routine");
                r.action = o.optString("action", r.title);
                r.hour = o.optInt("hour", 7);
                r.minute = o.optInt("minute", 0);
                r.daysMask = o.optInt("days", 0);
                r.enabled = o.optBoolean("enabled", true);
                out.add(r);
            }
        } catch (Exception ignored) { }
        return out;
    }

    public synchronized Routine addRoutine(String title, String action,
                                           int hour, int minute, int daysMask) {
        Routine r = new Routine();
        r.id = System.currentTimeMillis();
        r.title = title;
        r.action = action;
        r.hour = hour;
        r.minute = minute;
        r.daysMask = daysMask;
        r.enabled = true;
        List<Routine> all = routines();
        all.add(r);
        saveRoutines(all);
        return r;
    }

    public synchronized Routine routineById(long id) {
        for (Routine r : routines()) if (r.id == id) return r;
        return null;
    }

    public synchronized boolean setRoutineEnabled(long id, boolean enabled) {
        List<Routine> all = routines();
        boolean found = false;
        for (Routine r : all) {
            if (r.id == id) { r.enabled = enabled; found = true; }
        }
        if (found) saveRoutines(all);
        return found;
    }

    public synchronized boolean removeRoutineMatching(String needle) {
        String n = needle == null ? "" : needle.toLowerCase();
        List<Routine> all = routines();
        boolean removed = all.removeIf(r ->
                r.title.toLowerCase().contains(n)
                        || r.action.toLowerCase().contains(n));
        if (removed) saveRoutines(all);
        return removed;
    }

    private void saveRoutines(List<Routine> all) {
        try {
            JSONArray arr = new JSONArray();
            for (Routine r : all) {
                JSONObject o = new JSONObject();
                o.put("id", r.id);
                o.put("title", r.title);
                o.put("action", r.action);
                o.put("hour", r.hour);
                o.put("minute", r.minute);
                o.put("days", r.daysMask);
                o.put("enabled", r.enabled);
                arr.put(o);
            }
            prefs.edit().putString("routines", arr.toString()).apply();
        } catch (Exception ignored) { }
    }

    public synchronized List<TaskItem> tasks() {
        List<TaskItem> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(prefs.getString("tasks", "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                TaskItem t = new TaskItem();
                t.id = o.optLong("id");
                t.title = o.optString("title", "Task");
                t.status = o.optString("status", "DONE");
                t.createdAt = o.optLong("createdAt");
                t.result = o.optString("result", "");
                out.add(t);
            }
        } catch (Exception ignored) { }
        return out;
    }

    public synchronized TaskItem addTask(String title) {
        TaskItem t = new TaskItem();
        t.id = System.currentTimeMillis();
        t.title = title;
        t.status = "RUNNING";
        t.createdAt = t.id;
        t.result = "";
        List<TaskItem> all = tasks();
        all.add(0, t);
        while (all.size() > 20) all.remove(all.size() - 1);
        saveTasks(all);
        return t;
    }

    public synchronized void finishTask(long id, boolean ok, String result) {
        List<TaskItem> all = tasks();
        for (TaskItem t : all) {
            if (t.id == id) {
                t.status = ok ? "DONE" : "FAILED";
                t.result = result == null ? "" : result;
            }
        }
        saveTasks(all);
    }

    private void saveTasks(List<TaskItem> all) {
        try {
            JSONArray arr = new JSONArray();
            for (TaskItem t : all) {
                JSONObject o = new JSONObject();
                o.put("id", t.id);
                o.put("title", t.title);
                o.put("status", t.status);
                o.put("createdAt", t.createdAt);
                o.put("result", t.result);
                arr.put(o);
            }
            prefs.edit().putString("tasks", arr.toString()).apply();
        } catch (Exception ignored) { }
    }

    public void saveBriefing(String text) {
        prefs.edit().putString("briefing", text == null ? "" : text).apply();
    }

    public String briefing() {
        return prefs.getString("briefing", "");
    }
}
