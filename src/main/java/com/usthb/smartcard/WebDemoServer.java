package com.usthb.smartcard;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import com.usthb.smartcard.SmartCardSimulator.ApduResult;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * WebDemoServer — Lightweight JDK 17 HTTP server exposing the real jCardSim
 * SmartCardSimulator over REST endpoints and serving the interactive browser UI
 * from src/main/resources/web/.
 *
 * Security notes:
 * - Every authentication and access-control decision is executed by StudentCardApplet inside jCardSim.
 * - PIN values are never logged by the server and are masked in APDU command logs.
 * - Incoming HTTP request bodies are capped at 4096 bytes (HTTP 413 Payload Too Large).
 *
 * Run in Codespaces with:
 *   mvn -q compile exec:java -Dexec.mainClass="com.usthb.smartcard.WebDemoServer"
 */
public class WebDemoServer {

    private static final int DEFAULT_PORT = 8080;
    static final int MAX_BODY_BYTES = 4096;
    private static final Pattern JSON_STRING_FIELD =
            Pattern.compile("\"([A-Za-z0-9_]+)\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"");

    private final SmartCardSimulator simulator;
    private final HttpServer server;

    public WebDemoServer(int port) throws IOException {
        this(port, new SmartCardSimulator());
    }

    public WebDemoServer(int port, SmartCardSimulator simulator) throws IOException {
        this.simulator = simulator;
        this.server = HttpServer.create(new InetSocketAddress(port), 0);
        this.server.setExecutor(Executors.newFixedThreadPool(4));
        registerRoutes();
    }

    public void start() {
        server.start();
    }

    public void stop() {
        server.stop(0);
    }

    public int getPort() {
        return server.getAddress().getPort();
    }

    public SmartCardSimulator getSimulator() {
        return simulator;
    }

    private void registerRoutes() {
        server.createContext("/api/status", this::handleStatus);
        server.createContext("/api/verify-pin", this::handleVerifyPin);
        server.createContext("/api/change-pin", this::handleChangePin);
        server.createContext("/api/student", this::handleStudent);
        server.createContext("/api/access", this::handleAccess);
        server.createContext("/api/logout", this::handleLogout);
        server.createContext("/api/card/reset", this::handleCardReset);
        server.createContext("/api/card/warm-reset", this::handleCardWarmReset);
        server.createContext("/", this::handleStatic);
    }

    private void handleStatus(HttpExchange ex) throws IOException {
        if (!requireMethod(ex, "GET")) return;
        ApduResult result = simulator.getStatus();
        sendJson(ex, 200, buildApduJson(result, result.responseData()));
    }

    private void handleVerifyPin(HttpExchange ex) throws IOException {
        if (!requireMethod(ex, "POST")) return;
        String rawBody = readBodyOrSend413(ex);
        if (rawBody == null) return;
        Map<String, String> body = parseFlatJson(rawBody);
        if (body == null || !body.containsKey("pin")) {
            sendErrorJson(ex, 400, "Missing required JSON field: 'pin'");
            return;
        }
        ApduResult result = simulator.verifyPin(body.get("pin"));
        ApduResult status = simulator.getStatus();
        sendJson(ex, 200, buildApduJson(result, status.responseData()));
    }

    private void handleChangePin(HttpExchange ex) throws IOException {
        if (!requireMethod(ex, "POST")) return;
        String rawBody = readBodyOrSend413(ex);
        if (rawBody == null) return;
        Map<String, String> body = parseFlatJson(rawBody);
        if (body == null || !body.containsKey("oldPin") || !body.containsKey("newPin")) {
            sendErrorJson(ex, 400, "Missing required JSON fields: 'oldPin' and 'newPin'");
            return;
        }
        ApduResult result = simulator.changePin(body.get("oldPin"), body.get("newPin"));
        ApduResult status = simulator.getStatus();
        sendJson(ex, 200, buildApduJson(result, status.responseData()));
    }

    private void handleStudent(HttpExchange ex) throws IOException {
        if (!requireMethod(ex, "GET")) return;
        ApduResult result = simulator.getStudentId();
        ApduResult status = simulator.getStatus();
        sendJson(ex, 200, buildApduJson(result, status.responseData()));
    }

    private void handleAccess(HttpExchange ex) throws IOException {
        if (!requireMethod(ex, "POST")) return;
        String rawBody = readBodyOrSend413(ex);
        if (rawBody == null) return;
        Map<String, String> body = parseFlatJson(rawBody);
        if (body == null || !body.containsKey("area")) {
            sendErrorJson(ex, 400, "Missing required JSON field: 'area'");
            return;
        }
        ApduResult result = simulator.checkAccessByName(body.get("area"));
        ApduResult status = simulator.getStatus();
        sendJson(ex, 200, buildApduJson(result, status.responseData()));
    }

    private void handleLogout(HttpExchange ex) throws IOException {
        if (!requireMethod(ex, "POST")) return;
        ApduResult result = simulator.logout();
        ApduResult status = simulator.getStatus();
        sendJson(ex, 200, buildApduJson(result, status.responseData()));
    }

    private void handleCardReset(HttpExchange ex) throws IOException {
        if (!requireMethod(ex, "POST")) return;
        simulator.insertNewCard();
        ApduResult status = simulator.getStatus();
        sendJson(ex, 200, buildApduJson(status, status.responseData()));
    }

    private void handleCardWarmReset(HttpExchange ex) throws IOException {
        if (!requireMethod(ex, "POST")) return;
        simulator.warmReset();
        ApduResult status = simulator.getStatus();
        sendJson(ex, 200, buildApduJson(status, status.responseData()));
    }

    private void handleStatic(HttpExchange ex) throws IOException {
        String path = ex.getRequestURI().getPath();
        if (path.startsWith("/api/")) {
            sendErrorJson(ex, 404, "Unknown API endpoint: " + path);
            return;
        }
        if (!requireMethod(ex, "GET")) return;

        String resourceName;
        String contentType;
        switch (path) {
            case "/", "/index.html" -> {
                resourceName = "/web/index.html";
                contentType = "text/html; charset=UTF-8";
            }
            case "/style.css" -> {
                resourceName = "/web/style.css";
                contentType = "text/css; charset=UTF-8";
            }
            case "/app.js" -> {
                resourceName = "/web/app.js";
                contentType = "application/javascript; charset=UTF-8";
            }
            default -> {
                sendErrorJson(ex, 404, "Resource not found: " + path);
                return;
            }
        }

        try (InputStream is = WebDemoServer.class.getResourceAsStream(resourceName)) {
            if (is == null) {
                sendErrorJson(ex, 404, "Missing classpath resource: " + resourceName);
                return;
            }
            byte[] content = is.readAllBytes();
            ex.getResponseHeaders().set("Content-Type", contentType);
            ex.getResponseHeaders().set("Cache-Control", "no-store");
            ex.sendResponseHeaders(200, content.length);
            try (OutputStream os = ex.getResponseBody()) {
                os.write(content);
            }
        }
    }

    private boolean requireMethod(HttpExchange ex, String expected) throws IOException {
        if (!expected.equalsIgnoreCase(ex.getRequestMethod())) {
            sendErrorJson(ex, 405, "Method not allowed. Expected " + expected);
            return false;
        }
        return true;
    }

    /**
     * Reads at most MAX_BODY_BYTES from the request stream.
     * If the payload exceeds the limit, drains safely without buffering unbounded memory,
     * sends HTTP 413 Payload Too Large, and returns null.
     */
    private String readBodyOrSend413(HttpExchange ex) throws IOException {
        try (InputStream is = ex.getRequestBody()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] chunk = new byte[1024];
            int total = 0;
            int read;
            while ((read = is.read(chunk)) != -1) {
                total += read;
                if (total > MAX_BODY_BYTES) {
                    sendErrorJson(ex, 413, "Payload too large (limit: " + MAX_BODY_BYTES + " bytes)");
                    return null;
                }
                out.write(chunk, 0, read);
            }
            return out.toString(StandardCharsets.UTF_8);
        }
    }

    /**
     * Minimal flat JSON object parser for {"key":"value", ...} payloads.
     * Returns null if the body is not a JSON object.
     */
    static Map<String, String> parseFlatJson(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        if (!trimmed.startsWith("{") || !trimmed.endsWith("}")) {
            return null;
        }
        Map<String, String> map = new HashMap<>();
        Matcher matcher = JSON_STRING_FIELD.matcher(trimmed);
        while (matcher.find()) {
            String key = matcher.group(1);
            String val = matcher.group(2)
                    .replace("\\\"", "\"")
                    .replace("\\\\", "\\");
            map.put(key, val);
        }
        return map;
    }

    private static String buildApduJson(ApduResult result, String cardStatus) {
        return "{"
                + "\"success\":" + result.success() + ","
                + "\"commandHex\":\"" + escapeJson(result.commandHex()) + "\","
                + "\"responseData\":\"" + escapeJson(result.responseData()) + "\","
                + "\"sw\":" + result.sw() + ","
                + "\"swHex\":\"" + escapeJson(result.swHex()) + "\","
                + "\"swMeaning\":\"" + escapeJson(result.swMeaning()) + "\","
                + "\"cardStatus\":\"" + escapeJson(cardStatus) + "\""
                + "}";
    }

    private static String escapeJson(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r");
    }

    private void sendErrorJson(HttpExchange ex, int httpStatus, String message) throws IOException {
        String payload = "{\"success\":false,\"error\":\"" + escapeJson(message) + "\"}";
        sendJson(ex, httpStatus, payload);
    }

    private void sendJson(HttpExchange ex, int httpStatus, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
        ex.getResponseHeaders().set("Cache-Control", "no-store");
        ex.sendResponseHeaders(httpStatus, bytes.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(bytes);
        }
    }

    public static void main(String[] args) throws IOException {
        int port = DEFAULT_PORT;
        String envPort = System.getenv("PORT");
        if (envPort != null && !envPort.isBlank()) {
            port = Integer.parseInt(envPort.trim());
        } else if (args.length > 0) {
            port = Integer.parseInt(args[0].trim());
        }

        WebDemoServer webServer = new WebDemoServer(port);
        webServer.start();
        System.out.println("==================================================================");
        System.out.println(" TP7 Smart Card Web Demo Server listening on port " + webServer.getPort());
        System.out.println(" Open via Codespaces Forwarded Port " + webServer.getPort() + " (or localhost:" + webServer.getPort() + ")");
        System.out.println(" Connected to real jCardSim StudentCardApplet (AID " + StudentCardApplet.AID_HEX + ")");
        System.out.println(" Press Ctrl+C to stop.");
        System.out.println("==================================================================");
    }
}
