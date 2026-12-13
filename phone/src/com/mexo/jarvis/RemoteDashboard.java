package com.mexo.jarvis;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.Map;

/** Optional LAN remote dashboard. Off by default; when the user turns it
 *  on in Settings, a PIN-protected page on the home Wi-Fi can send safe
 *  commands and read status. Sensitive actions are refused remotely. */
public class RemoteDashboard {

    public interface Handler {
        String statusText();
        String runCommand(String command);
    }

    public static final int PORT = 8765;

    private final Handler handler;
    private volatile boolean running = false;
    private ServerSocket server;
    private String pin = "";

    public RemoteDashboard(Handler handler) {
        this.handler = handler;
    }

    public boolean isRunning() { return running; }

    public synchronized boolean start(String pin) {
        if (running) return true;
        this.pin = pin == null ? "" : pin.trim();
        if (this.pin.length() < 4) return false;
        try {
            server = new ServerSocket(PORT);
            running = true;
            new Thread(this::acceptLoop, "jarvis-remote").start();
            return true;
        } catch (Exception e) {
            running = false;
            return false;
        }
    }

    public synchronized void stop() {
        running = false;
        try { if (server != null) server.close(); } catch (Exception ignored) { }
        server = null;
    }

    public static String localAddress() {
        try {
            Enumeration<NetworkInterface> interfaces =
                    NetworkInterface.getNetworkInterfaces();
            while (interfaces.hasMoreElements()) {
                NetworkInterface ni = interfaces.nextElement();
                if (!ni.isUp() || ni.isLoopback()) continue;
                Enumeration<InetAddress> addrs = ni.getInetAddresses();
                while (addrs.hasMoreElements()) {
                    InetAddress addr = addrs.nextElement();
                    if (addr instanceof Inet4Address && !addr.isLoopbackAddress()) {
                        return addr.getHostAddress();
                    }
                }
            }
        } catch (Exception ignored) { }
        return null;
    }

    private void acceptLoop() {
        while (running) {
            try {
                Socket client = server.accept();
                new Thread(() -> handle(client)).start();
            } catch (Exception e) {
                if (!running) return;
            }
        }
    }

    private void handle(Socket client) {
        try (Socket socket = client) {
            socket.setSoTimeout(10000);
            BufferedReader reader = new BufferedReader(new InputStreamReader(
                    socket.getInputStream(), StandardCharsets.UTF_8));
            String requestLine = reader.readLine();
            if (requestLine == null) return;
            String[] parts = requestLine.split(" ");
            String method = parts.length > 0 ? parts[0] : "GET";
            String path = parts.length > 1 ? parts[1] : "/";
            int contentLength = 0;
            String line;
            while ((line = reader.readLine()) != null && !line.isEmpty()) {
                if (line.toLowerCase().startsWith("content-length:")) {
                    try {
                        contentLength = Integer.parseInt(
                                line.substring("content-length:".length()).trim());
                    } catch (Exception ignored) { }
                }
            }
            String body = "";
            if (contentLength > 0 && contentLength < 65536) {
                char[] buf = new char[contentLength];
                int read = 0;
                while (read < contentLength) {
                    int n = reader.read(buf, read, contentLength - read);
                    if (n == -1) break;
                    read += n;
                }
                body = new String(buf, 0, read);
            }
            Map<String, String> params = parseParams(body);
            String query = "";
            int q = path.indexOf('?');
            if (q >= 0) {
                query = path.substring(q + 1);
                path = path.substring(0, q);
                params.putAll(parseParams(query));
            }
            String givenPin = params.getOrDefault("pin", "");
            boolean authorized = pin.equals(givenPin);

            String html;
            if (!authorized) {
                html = page("JARVIS Remote",
                        "<h1>JARVIS</h1><p>PIN dalo</p>"
                                + "<form method='get' action='/'>"
                                + "<input name='pin' type='password' inputmode='numeric' "
                                + "placeholder='PIN' style='font-size:20px;padding:10px'>"
                                + "<button style='font-size:20px;padding:10px 18px'>Open</button>"
                                + "</form>");
            } else if ("POST".equals(method) && "/cmd".equals(path)) {
                String command = params.getOrDefault("command", "").trim();
                String result = command.isEmpty() ? "Command khaali hai."
                        : handler.runCommand(command);
                html = dashboardHtml(givenPin, result);
            } else {
                html = dashboardHtml(givenPin, "");
            }
            byte[] bytes = html.getBytes(StandardCharsets.UTF_8);
            OutputStream out = socket.getOutputStream();
            String head = "HTTP/1.1 200 OK\r\n"
                    + "Content-Type: text/html; charset=utf-8\r\n"
                    + "Content-Length: " + bytes.length + "\r\n"
                    + "Connection: close\r\n\r\n";
            out.write(head.getBytes(StandardCharsets.UTF_8));
            out.write(bytes);
            out.flush();
        } catch (Exception ignored) { }
    }

    private String dashboardHtml(String pinValue, String result) {
        String status = escape(handler.statusText()).replace("\n", "<br>");
        String resultHtml = result == null || result.isEmpty() ? ""
                : "<div class='card'><b>Result</b><br>"
                + escape(result).replace("\n", "<br>") + "</div>";
        return page("JARVIS Remote",
                "<h1>JARVIS</h1>"
                        + "<div class='card'>" + status + "</div>"
                        + resultHtml
                        + "<form method='post' action='/cmd'>"
                        + "<input type='hidden' name='pin' value='" + escape(pinValue) + "'>"
                        + "<input name='command' placeholder='Command likho…' "
                        + "style='width:75%;font-size:18px;padding:12px'>"
                        + "<button style='font-size:18px;padding:12px 16px'>Send</button>"
                        + "</form>"
                        + "<p class='dim'>Safe commands hi remote se chalenge. "
                        + "Call/message/payment jaise kaam phone par confirm honge.</p>");
    }

    private String page(String title, String body) {
        return "<!doctype html><html><head><meta charset='utf-8'>"
                + "<meta name='viewport' content='width=device-width,initial-scale=1'>"
                + "<title>" + escape(title) + "</title><style>"
                + "body{background:#060405;color:#d6d9de;font-family:monospace;"
                + "margin:0;padding:20px}h1{color:#ff2638;letter-spacing:6px}"
                + ".card{background:#0e0a0b;border:1px solid #531920;"
                + "padding:14px;margin:14px 0;line-height:1.6}"
                + "input{background:#130d0f;color:#f2f2f4;border:1px solid #7a1f2a}"
                + "button{background:#ff2638;color:#fff;border:0}"
                + ".dim{color:#7b7f88}</style></head><body>"
                + body + "</body></html>";
    }

    private Map<String, String> parseParams(String text) {
        Map<String, String> out = new HashMap<>();
        if (text == null || text.isEmpty()) return out;
        for (String pair : text.split("&")) {
            int eq = pair.indexOf('=');
            if (eq < 0) continue;
            try {
                out.put(URLDecoder.decode(pair.substring(0, eq), "UTF-8"),
                        URLDecoder.decode(pair.substring(eq + 1), "UTF-8"));
            } catch (Exception ignored) { }
        }
        return out;
    }

    private String escape(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;")
                .replace(">", "&gt;").replace("\"", "&quot;");
    }
}
