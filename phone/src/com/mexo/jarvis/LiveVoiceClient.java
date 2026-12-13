package com.mexo.jarvis;

import android.annotation.SuppressLint;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.AudioTrack;
import android.media.MediaRecorder;
import android.media.audiofx.AcousticEchoCanceler;
import android.media.audiofx.NoiseSuppressor;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import javax.net.ssl.SSLSocketFactory;

/**
 * Gemini Live realtime voice over a raw WebSocket (no libraries).
 * Mic PCM 16 kHz streams up continuously; model PCM 24 kHz streams down
 * and plays immediately, so the user can barge in mid-sentence.
 * The API key travels only in the TLS handshake header to Google.
 */
public class LiveVoiceClient {

    public interface Listener {
        void onStatus(String status);
        void onInputTranscript(String text);
        void onOutputTranscript(String text);
        void onSpeaking(boolean speaking);
        void onAudioLevel(float level);
        void onToolCall(String id, String name, JSONObject args);
        void onError(String message);
        void onClosed();
    }

    private static final String HOST = "generativelanguage.googleapis.com";
    private static final String PATH =
            "/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent";
    private static final String[] MODELS = {"gemini-4-live", "gemini-3.8-live"};

    private final Listener listener;
    private volatile boolean running = false;
    private volatile boolean setupDone = false;
    private Socket socket;
    private InputStream in;
    private OutputStream out;
    private final Object sendLock = new Object();
    private AudioRecord recorder;
    private AudioTrack player;
    private AcousticEchoCanceler echoCanceler;
    private NoiseSuppressor noiseSuppressor;
    private final LinkedBlockingQueue<byte[]> playQueue = new LinkedBlockingQueue<>();
    private String apiKey;
    private String voiceName;
    private String systemInstruction;
    private JSONArray tools;
    private volatile boolean modelSpeaking = false;

    public LiveVoiceClient(Listener listener) {
        this.listener = listener;
    }

    public boolean isRunning() { return running; }

    public void start(String apiKey, String voiceName,
                      String systemInstruction, JSONArray tools) {
        if (running) return;
        this.apiKey = apiKey;
        this.voiceName = voiceName;
        this.systemInstruction = systemInstruction;
        this.tools = tools;
        running = true;
        new Thread(this::runSession, "jarvis-live").start();
    }

    public void stop() {
        running = false;
        setupDone = false;
        try { if (recorder != null) recorder.stop(); } catch (Exception ignored) { }
        try { if (player != null) { player.pause(); player.flush(); } }
        catch (Exception ignored) { }
        playQueue.clear();
        closeSocket();
    }

    public void sendText(String text) {
        if (!setupDone) return;
        try {
            JSONObject msg = new JSONObject();
            JSONObject input = new JSONObject();
            input.put("text", text);
            msg.put("realtimeInput", input);
            sendTextFrame(msg.toString());
        } catch (Exception ignored) { }
    }

    public void sendToolResponse(String id, String name, String result) {
        try {
            JSONObject response = new JSONObject();
            response.put("result", result);
            JSONObject fn = new JSONObject();
            if (id != null && !id.isEmpty()) fn.put("id", id);
            fn.put("name", name);
            fn.put("response", response);
            JSONArray arr = new JSONArray();
            arr.put(fn);
            JSONObject toolResponse = new JSONObject();
            toolResponse.put("functionResponses", arr);
            JSONObject msg = new JSONObject();
            msg.put("toolResponse", toolResponse);
            sendTextFrame(msg.toString());
        } catch (Exception ignored) { }
    }

    private void runSession() {
        Exception lastError = null;
        for (String model : MODELS) {
            if (!running) return;
            setupDone = false;
            try {
                listener.onStatus("LIVE connect ho raha hai (" + model + ")...");
                connectSocket();
                sendTextFrame(buildSetup(model).toString());
                startPlayer();
                readLoop(); // returns on close/error
                if (!running) return;
                if (setupDone) {
                    listener.onError("Live session band ho gaya. Dobara LIVE dabao.");
                    cleanup();
                    listener.onClosed();
                    return;
                }
                // Setup fail: try the fallback model once.
                cleanupSocketOnly();
            } catch (Exception e) {
                lastError = e;
                cleanupSocketOnly();
                if (!running) return;
                if (setupDone) break;
            }
        }
        cleanup();
        if (running) {
            running = false;
            listener.onError("Live voice connect nahi hua. Gemini key, internet "
                    + "aur Live model access check karo."
                    + (lastError == null ? "" : ""));
            listener.onClosed();
        }
    }

    private JSONObject buildSetup(String model) throws Exception {
        JSONObject speech = new JSONObject();
        JSONObject voiceConfig = new JSONObject();
        JSONObject prebuilt = new JSONObject();
        prebuilt.put("voiceName", voiceName == null ? "Fenrir" : voiceName);
        voiceConfig.put("prebuiltVoiceConfig", prebuilt);
        speech.put("voiceConfig", voiceConfig);
        speech.put("languageCode", "hi-IN");

        JSONObject generation = new JSONObject();
        generation.put("responseModalities", new JSONArray().put("AUDIO"));
        generation.put("speechConfig", speech);

        JSONObject setup = new JSONObject();
        setup.put("model", "models/" + model);
        setup.put("generationConfig", generation);
        setup.put("inputAudioTranscription", new JSONObject());
        setup.put("outputAudioTranscription", new JSONObject());
        if (systemInstruction != null && !systemInstruction.isEmpty()) {
            JSONObject part = new JSONObject();
            part.put("text", systemInstruction);
            JSONObject instruction = new JSONObject();
            instruction.put("parts", new JSONArray().put(part));
            setup.put("systemInstruction", instruction);
        }
        if (tools != null && tools.length() > 0) setup.put("tools", tools);

        JSONObject msg = new JSONObject();
        msg.put("setup", setup);
        return msg;
    }

    private void connectSocket() throws Exception {
        socket = SSLSocketFactory.getDefault().createSocket(HOST, 443);
        socket.setSoTimeout(0);
        socket.setTcpNoDelay(true);
        in = new BufferedInputStream(socket.getInputStream(), 65536);
        out = socket.getOutputStream();

        byte[] nonce = new byte[16];
        new SecureRandom().nextBytes(nonce);
        String wsKey = Base64.encodeToString(nonce, Base64.NO_WRAP);
        String request = "GET " + PATH + " HTTP/1.1\r\n"
                + "Host: " + HOST + "\r\n"
                + "Upgrade: websocket\r\n"
                + "Connection: Upgrade\r\n"
                + "Sec-WebSocket-Key: " + wsKey + "\r\n"
                + "Sec-WebSocket-Version: 13\r\n"
                + "x-goog-api-key: " + apiKey + "\r\n"
                + "\r\n";
        out.write(request.getBytes(StandardCharsets.UTF_8));
        out.flush();

        String headers = readHttpHeaders(in);
        if (!headers.contains(" 101")) {
            throw new Exception("WebSocket upgrade failed");
        }
    }

    private String readHttpHeaders(InputStream input) throws Exception {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        int matched = 0;
        int b;
        while ((b = input.read()) != -1) {
            buf.write(b);
            if ((matched == 0 || matched == 2) && b == '\r') matched++;
            else if ((matched == 1 || matched == 3) && b == '\n') matched++;
            else matched = b == '\r' ? 1 : 0;
            if (matched == 4) break;
            if (buf.size() > 16384) throw new Exception("Headers too large");
        }
        return buf.toString("UTF-8");
    }

    private void readLoop() throws Exception {
        ByteArrayOutputStream fragments = new ByteArrayOutputStream();
        boolean fragmenting = false;
        while (running) {
            Frame frame = readFrame();
            if (frame == null) return;
            switch (frame.opcode) {
                case 0x8: // close
                    return;
                case 0x9: // ping -> pong
                    sendFrame(0xA, frame.payload);
                    break;
                case 0xA: // pong
                    break;
                case 0x0: // continuation
                    fragments.write(frame.payload);
                    if (frame.fin) {
                        handleMessage(fragments.toString("UTF-8"));
                        fragments.reset();
                        fragmenting = false;
                    }
                    break;
                case 0x1: // text
                case 0x2: // binary (JSON may arrive as binary)
                    if (frame.fin) {
                        handleMessage(new String(frame.payload, StandardCharsets.UTF_8));
                    } else {
                        fragments.reset();
                        fragments.write(frame.payload);
                        fragmenting = true;
                    }
                    break;
                default:
                    break;
            }
            if (!fragmenting && fragments.size() > 4_000_000) fragments.reset();
        }
    }

    private void handleMessage(String json) {
        try {
            JSONObject root = new JSONObject(json);
            if (root.has("setupComplete")) {
                setupDone = true;
                listener.onStatus("LIVE ready — bolo, main sun raha hoon.");
                startRecorder();
                return;
            }
            if (root.has("goAway")) {
                listener.onStatus("Live session khatam hone wala hai, dobara LIVE dabana.");
                return;
            }
            JSONObject toolCall = root.optJSONObject("toolCall");
            if (toolCall != null) {
                JSONArray calls = toolCall.optJSONArray("functionCalls");
                if (calls != null) {
                    for (int i = 0; i < calls.length(); i++) {
                        JSONObject call = calls.getJSONObject(i);
                        listener.onToolCall(call.optString("id", ""),
                                call.optString("name", ""),
                                call.optJSONObject("args"));
                    }
                }
                return;
            }
            JSONObject content = root.optJSONObject("serverContent");
            if (content == null) return;

            JSONObject inputTr = content.optJSONObject("inputTranscription");
            if (inputTr != null && inputTr.has("text")) {
                String text = inputTr.optString("text", "").trim();
                if (!text.isEmpty()) listener.onInputTranscript(text);
            }
            JSONObject outputTr = content.optJSONObject("outputTranscription");
            if (outputTr != null && outputTr.has("text")) {
                String text = outputTr.optString("text", "").trim();
                if (!text.isEmpty()) listener.onOutputTranscript(text);
            }
            if (content.optBoolean("interrupted", false)) {
                playQueue.clear();
                try {
                    if (player != null) { player.pause(); player.flush(); player.play(); }
                } catch (Exception ignored) { }
                setSpeaking(false);
            }
            JSONObject turn = content.optJSONObject("modelTurn");
            if (turn != null) {
                JSONArray parts = turn.optJSONArray("parts");
                if (parts != null) {
                    for (int i = 0; i < parts.length(); i++) {
                        JSONObject part = parts.getJSONObject(i);
                        JSONObject inline = part.optJSONObject("inlineData");
                        if (inline != null && inline.has("data")) {
                            byte[] pcm = Base64.decode(
                                    inline.optString("data", ""), Base64.DEFAULT);
                            if (pcm.length > 0) {
                                playQueue.offer(pcm);
                                setSpeaking(true);
                                listener.onAudioLevel(pcmLevel(pcm));
                            }
                        }
                        JSONObject fn = part.optJSONObject("functionCall");
                        if (fn != null) {
                            listener.onToolCall(fn.optString("id", ""),
                                    fn.optString("name", ""),
                                    fn.optJSONObject("args"));
                        }
                    }
                }
            }
            if (content.optBoolean("turnComplete", false)
                    || content.optBoolean("generationComplete", false)) {
                // Player thread clears speaking when the queue drains.
                if (playQueue.isEmpty()) setSpeaking(false);
            }
        } catch (Exception ignored) { }
    }

    private void setSpeaking(boolean speaking) {
        if (modelSpeaking != speaking) {
            modelSpeaking = speaking;
            listener.onSpeaking(speaking);
        }
    }

    private float pcmLevel(byte[] pcm) {
        long sum = 0;
        int samples = pcm.length / 2;
        if (samples == 0) return 0f;
        for (int i = 0; i + 1 < pcm.length; i += 2) {
            int sample = (pcm[i] & 0xff) | (pcm[i + 1] << 8);
            sum += (long) sample * sample;
        }
        double rms = Math.sqrt(sum / (double) samples) / 32768.0;
        return (float) Math.min(1.0, rms * 3.0);
    }

    @SuppressLint("MissingPermission")
    private void startRecorder() {
        new Thread(() -> {
            try {
                int minBuf = AudioRecord.getMinBufferSize(16000,
                        AudioFormat.CHANNEL_IN_MONO,
                        AudioFormat.ENCODING_PCM_16BIT);
                recorder = new AudioRecord(
                        MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                        16000, AudioFormat.CHANNEL_IN_MONO,
                        AudioFormat.ENCODING_PCM_16BIT,
                        Math.max(minBuf * 2, 16384));
                if (recorder.getState() != AudioRecord.STATE_INITIALIZED) {
                    listener.onError("Mic start nahi hua. Mic permission check karo.");
                    return;
                }
                try {
                    if (AcousticEchoCanceler.isAvailable()) {
                        echoCanceler = AcousticEchoCanceler.create(
                                recorder.getAudioSessionId());
                        if (echoCanceler != null) echoCanceler.setEnabled(true);
                    }
                    if (NoiseSuppressor.isAvailable()) {
                        noiseSuppressor = NoiseSuppressor.create(
                                recorder.getAudioSessionId());
                        if (noiseSuppressor != null) noiseSuppressor.setEnabled(true);
                    }
                } catch (Exception ignored) { }
                recorder.startRecording();
                byte[] buffer = new byte[3200]; // 100 ms at 16 kHz mono 16-bit
                while (running && setupDone) {
                    int read = recorder.read(buffer, 0, buffer.length);
                    if (read <= 0) {
                        if (!running) break;
                        continue;
                    }
                    byte[] chunk = new byte[read];
                    System.arraycopy(buffer, 0, chunk, 0, read);
                    listener.onAudioLevel(pcmLevel(chunk));
                    JSONObject audio = new JSONObject();
                    audio.put("mimeType", "audio/pcm;rate=16000");
                    audio.put("data", Base64.encodeToString(chunk, Base64.NO_WRAP));
                    JSONObject input = new JSONObject();
                    input.put("audio", audio);
                    JSONObject msg = new JSONObject();
                    msg.put("realtimeInput", input);
                    sendTextFrame(msg.toString());
                }
            } catch (Exception e) {
                if (running) listener.onError("Mic stream band ho gaya.");
            } finally {
                try { if (recorder != null) recorder.release(); }
                catch (Exception ignored) { }
                recorder = null;
            }
        }, "jarvis-live-mic").start();
    }

    private void startPlayer() {
        if (player != null) return;
        int minBuf = AudioTrack.getMinBufferSize(24000,
                AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
        player = new AudioTrack.Builder()
                .setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build())
                .setAudioFormat(new AudioFormat.Builder()
                        .setSampleRate(24000)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build())
                .setBufferSizeInBytes(Math.max(minBuf * 2, 32768))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build();
        player.play();
        new Thread(() -> {
            while (running || !playQueue.isEmpty()) {
                try {
                    byte[] pcm = playQueue.poll(250, TimeUnit.MILLISECONDS);
                    if (pcm == null) {
                        if (modelSpeaking) setSpeaking(false);
                        continue;
                    }
                    if (player != null) player.write(pcm, 0, pcm.length);
                } catch (Exception ignored) { }
            }
        }, "jarvis-live-player").start();
    }

    private static class Frame {
        boolean fin;
        int opcode;
        byte[] payload;
    }

    private Frame readFrame() throws Exception {
        int b0 = in.read();
        if (b0 == -1) return null;
        int b1 = in.read();
        if (b1 == -1) return null;
        Frame frame = new Frame();
        frame.fin = (b0 & 0x80) != 0;
        frame.opcode = b0 & 0x0f;
        boolean masked = (b1 & 0x80) != 0;
        long len = b1 & 0x7f;
        if (len == 126) {
            len = ((long) readByte() << 8) | readByte();
        } else if (len == 127) {
            len = 0;
            for (int i = 0; i < 8; i++) len = (len << 8) | readByte();
        }
        if (len < 0 || len > 16_000_000) throw new Exception("Frame too large");
        byte[] mask = new byte[4];
        if (masked) readFully(mask);
        byte[] payload = new byte[(int) len];
        readFully(payload);
        if (masked) {
            for (int i = 0; i < payload.length; i++) {
                payload[i] = (byte) (payload[i] ^ mask[i % 4]);
            }
        }
        frame.payload = payload;
        return frame;
    }

    private int readByte() throws Exception {
        int b = in.read();
        if (b == -1) throw new Exception("Socket closed");
        return b;
    }

    private void readFully(byte[] buf) throws Exception {
        int offset = 0;
        while (offset < buf.length) {
            int n = in.read(buf, offset, buf.length - offset);
            if (n == -1) throw new Exception("Socket closed");
            offset += n;
        }
    }

    private void sendTextFrame(String text) throws Exception {
        sendFrame(0x1, text.getBytes(StandardCharsets.UTF_8));
    }

    private void sendFrame(int opcode, byte[] payload) throws Exception {
        synchronized (sendLock) {
            if (out == null) throw new Exception("Socket closed");
            ByteArrayOutputStream frame = new ByteArrayOutputStream();
            frame.write(0x80 | opcode);
            int len = payload.length;
            if (len < 126) {
                frame.write(0x80 | len);
            } else if (len <= 0xffff) {
                frame.write(0x80 | 126);
                frame.write((len >> 8) & 0xff);
                frame.write(len & 0xff);
            } else {
                frame.write(0x80 | 127);
                for (int i = 7; i >= 0; i--) {
                    frame.write((int) (((long) len >> (8 * i)) & 0xff));
                }
            }
            byte[] mask = new byte[4];
            new SecureRandom().nextBytes(mask);
            frame.write(mask);
            for (int i = 0; i < len; i++) {
                frame.write(payload[i] ^ mask[i % 4]);
            }
            out.write(frame.toByteArray());
            out.flush();
        }
    }

    private void cleanupSocketOnly() {
        setupDone = false;
        closeSocket();
    }

    private void cleanup() {
        running = false;
        setupDone = false;
        closeSocket();
        try { if (recorder != null) recorder.release(); } catch (Exception ignored) { }
        try { if (player != null) { player.stop(); player.release(); } }
        catch (Exception ignored) { }
        try { if (echoCanceler != null) echoCanceler.release(); }
        catch (Exception ignored) { }
        try { if (noiseSuppressor != null) noiseSuppressor.release(); }
        catch (Exception ignored) { }
        recorder = null;
        player = null;
        playQueue.clear();
        setSpeaking(false);
    }

    private void closeSocket() {
        try { if (socket != null) socket.close(); } catch (Exception ignored) { }
        socket = null;
        in = null;
        out = null;
    }
}
