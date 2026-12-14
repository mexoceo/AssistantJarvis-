package com.mexo.jarvis;

import android.content.Context;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.media.audiofx.AcousticEchoCanceler;
import android.media.audiofx.AutomaticGainControl;
import android.media.audiofx.NoiseSuppressor;

import java.io.ByteArrayOutputStream;

/**
 * v8.11: mic se asal audio record karo (SpeechRecognizer par nirbhar nahi).
 * Level live milta hai (screen par bar hilta hai), VAD bolna rukna
 * pakadta hai, phir WAV bytes Gemini transcription ko jaate hain.
 */
public final class MicRecorder {

    public interface Listener {
        /** Live level 0..1 (background thread se aata hai). */
        void onLevel(float level);
        /** Recording khatam. wav = poori WAV file, peak = sabse uncha level. */
        void onDone(byte[] wav, float peak, boolean heardSpeech, long durationMs);
        /** Mic khul hi nahi paya — wajah saaf shabdon me. */
        void onError(String reason);
    }

    private volatile boolean running = false;
    private volatile boolean cancelled = false;
    private Thread thread;
    private AudioRecord record;

    public boolean isRunning() { return running; }

    /**
     * Recording shuru karo.
     * fixedMs > 0 ho to utni der pakki recording (mic test ke liye 3 sec),
     * warna VAD: bolna ruke to band, 7 sec khaali to band.
     */
    public synchronized void start(final Context ctx, final long fixedMs,
                                   final boolean noiseReduce,
                                   final Listener listener) {
        if (running) return;
        cancelled = false;
        running = true;
        thread = new Thread(() -> runRecord(fixedMs, noiseReduce, listener),
                "mic-recorder");
        thread.start();
    }

    /** Abhi band karo aur jo suna wahi de do (mute tap par cancel alag hai). */
    public synchronized void finishNow() {
        running = false;
    }

    /** Bina result diye band karo (mute). */
    public synchronized void cancel() {
        cancelled = true;
        running = false;
    }

    private void runRecord(long fixedMs, boolean noiseReduce, Listener listener) {
        int rate = VoiceEar.SAMPLE_RATE;
        int minBuf = AudioRecord.getMinBufferSize(rate,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
        if (minBuf <= 0) minBuf = rate;
        AudioRecord rec = null;
        // VOICE_RECOGNITION pehle (phone khud noise saaf karta hai),
        // na chale to aam MIC.
        int[] sources = {
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                MediaRecorder.AudioSource.MIC,
                MediaRecorder.AudioSource.DEFAULT
        };
        for (int source : sources) {
            try {
                AudioRecord candidate = new AudioRecord(source, rate,
                        AudioFormat.CHANNEL_IN_MONO,
                        AudioFormat.ENCODING_PCM_16BIT,
                        Math.max(minBuf * 2, rate));
                if (candidate.getState() == AudioRecord.STATE_INITIALIZED) {
                    rec = candidate;
                    break;
                }
                candidate.release();
            } catch (Exception ignored) { }
        }
        if (rec == null) {
            running = false;
            if (!cancelled) {
                listener.onError("Mic khul nahi paya, Sir. Koi aur app mic "
                        + "use kar raha ho to use band karke MIC dobara dabao.");
            }
            return;
        }
        record = rec;
        NoiseSuppressor ns = null;
        AcousticEchoCanceler aec = null;
        AutomaticGainControl agc = null;
        try {
            if (noiseReduce) {
                int session = rec.getAudioSessionId();
                try {
                    if (NoiseSuppressor.isAvailable()) {
                        ns = NoiseSuppressor.create(session);
                        if (ns != null) ns.setEnabled(true);
                    }
                } catch (Exception ignored) { }
                try {
                    if (AcousticEchoCanceler.isAvailable()) {
                        aec = AcousticEchoCanceler.create(session);
                        if (aec != null) aec.setEnabled(true);
                    }
                } catch (Exception ignored) { }
                try {
                    if (AutomaticGainControl.isAvailable()) {
                        agc = AutomaticGainControl.create(session);
                        if (agc != null) agc.setEnabled(true);
                    }
                } catch (Exception ignored) { }
            }
            rec.startRecording();
            if (rec.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING) {
                throw new IllegalStateException("recording state nahi aayi");
            }
            ByteArrayOutputStream pcm = new ByteArrayOutputStream(rate * 4);
            short[] buf = new short[1024]; // 64ms frame
            VoiceEar.Vad vad = new VoiceEar.Vad();
            long startedAt = System.currentTimeMillis();
            long lastLevelAt = 0;
            while (running && !cancelled) {
                int n = rec.read(buf, 0, buf.length);
                if (n < 0) break;
                if (n == 0) continue;
                for (int i = 0; i < n; i++) {
                    pcm.write(buf[i] & 0xFF);
                    pcm.write((buf[i] >> 8) & 0xFF);
                }
                float level = VoiceEar.levelOf(buf, n);
                long now = System.currentTimeMillis();
                if (now - lastLevelAt >= 90) {
                    lastLevelAt = now;
                    listener.onLevel(level);
                }
                long frameMs = (long) n * 1000L / rate;
                if (fixedMs > 0) {
                    vad.feed(level, frameMs);
                    if (now - startedAt >= fixedMs) break;
                } else {
                    VoiceEar.VadState st = vad.feed(level, frameMs);
                    if (st == VoiceEar.VadState.DONE_SPEECH
                            || st == VoiceEar.VadState.DONE_SILENCE
                            || st == VoiceEar.VadState.DONE_TOO_LONG) {
                        break;
                    }
                }
            }
            long duration = System.currentTimeMillis() - startedAt;
            boolean wasCancelled = cancelled;
            running = false;
            if (!wasCancelled) {
                byte[] wav = VoiceEar.wavBytes(pcm.toByteArray(), rate);
                listener.onDone(wav, vad.peak(), vad.heardSpeech(), duration);
            }
        } catch (Exception e) {
            running = false;
            if (!cancelled) {
                listener.onError("Mic recording ruk gayi, Sir. MIC dobara dabao. "
                        + "Phir bhi ho to phone restart karke dekho.");
            }
        } finally {
            try { if (ns != null) ns.release(); } catch (Exception ignored) { }
            try { if (aec != null) aec.release(); } catch (Exception ignored) { }
            try { if (agc != null) agc.release(); } catch (Exception ignored) { }
            try { rec.stop(); } catch (Exception ignored) { }
            try { rec.release(); } catch (Exception ignored) { }
            record = null;
        }
    }
}
