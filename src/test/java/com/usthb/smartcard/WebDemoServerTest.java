package com.usthb.smartcard;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Stage 4 automated HTTP integration tests for WebDemoServer backed by real jCardSim.
 */
class WebDemoServerTest {

    private WebDemoServer server;
    private HttpClient client;

    @BeforeEach
    void setUp() throws Exception {
        server = new WebDemoServer(0);
        server.start();
        client = HttpClient.newHttpClient();
    }

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop();
        }
    }

    private URI uri(String path) throws Exception {
        return new URI("http", null, "localhost", server.getPort(), path, null, null);
    }

    private HttpResponse<String> get(String path) throws Exception {
        HttpRequest req = HttpRequest.newBuilder()
                .uri(uri(path))
                .GET()
                .build();
        return client.send(req, HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> post(String path, String jsonBody) throws Exception {
        HttpRequest req = HttpRequest.newBuilder()
                .uri(uri(path))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(jsonBody))
                .build();
        return client.send(req, HttpResponse.BodyHandlers.ofString());
    }

    @Test
    @DisplayName("WebServer [1]: Serves HTML, CSS, and JS browser dashboard assets")
    void testServesStaticAssets() throws Exception {
        HttpResponse<String> html = get("/");
        assertEquals(200, html.statusCode());
        assertTrue(html.body().contains("USTHB Smart Card Terminal"));

        HttpResponse<String> css = get("/style.css");
        assertEquals(200, css.statusCode());
        assertTrue(css.body().contains(".smartcard-visual"));

        HttpResponse<String> js = get("/app.js");
        assertEquals(200, js.statusCode());
        assertTrue(js.body().contains("/api/verify-pin"));
    }

    @Test
    @DisplayName("WebServer [2]: GET /api/status returns real applet status")
    void testGetStatusEndpoint() throws Exception {
        HttpResponse<String> res = get("/api/status");
        assertEquals(200, res.statusCode());
        assertTrue(res.body().contains("\"swHex\":\"9000\""));
        assertTrue(res.body().contains("STATUS=ACTIVE;AUTH=0;TRIES=3"));
    }

    @Test
    @DisplayName("WebServer [3]: GET /api/student before authentication returns 6982 and no student data")
    void testStudentBeforeAuthRejected() throws Exception {
        HttpResponse<String> res = get("/api/student");
        assertEquals(200, res.statusCode());
        assertTrue(res.body().contains("\"success\":false"));
        assertTrue(res.body().contains("\"swHex\":\"6982\""));
        assertFalse(res.body().contains("USTHB-2026-0001"));
    }

    @Test
    @DisplayName("WebServer [4]: POST /api/verify-pin authenticates (masking PIN) and unlocks /api/student")
    void testVerifyPinAndStudentIdentification() throws Exception {
        HttpResponse<String> auth = post("/api/verify-pin", "{\"pin\":\"1234\"}");
        assertEquals(200, auth.statusCode());
        assertTrue(auth.body().contains("\"success\":true"));
        assertTrue(auth.body().contains("\"swHex\":\"9000\""));
        assertTrue(auth.body().contains("80 20 00 00 04 ** ** ** **"));
        assertFalse(auth.body().contains("1234"));

        HttpResponse<String> student = get("/api/student");
        assertEquals(200, student.statusCode());
        assertTrue(student.body().contains("\"swHex\":\"9000\""));
        assertTrue(student.body().contains("ID=USTHB-2026-0001;NAME=Demo Student;TYPE=UNIVERSITY_STUDENT;STATUS=ACTIVE"));
    }

    @Test
    @DisplayName("WebServer [5]: POST /api/access enforces all four university areas via applet")
    void testAccessControlEndpoints() throws Exception {
        post("/api/verify-pin", "{\"pin\":\"1234\"}");

        assertTrue(post("/api/access", "{\"area\":\"LIBRARY\"}").body().contains("\"responseData\":\"ALLOWED\""));
        assertTrue(post("/api/access", "{\"area\":\"CLASSROOM\"}").body().contains("\"responseData\":\"ALLOWED\""));
        assertTrue(post("/api/access", "{\"area\":\"SERVER_ROOM\"}").body().contains("\"responseData\":\"DENIED\""));
        assertTrue(post("/api/access", "{\"area\":\"ADMINISTRATION_ROOM\"}").body().contains("\"responseData\":\"DENIED\""));
        assertTrue(post("/api/access", "{\"area\":\"UNKNOWN\"}").body().contains("\"swHex\":\"6A80\""));
    }

    @Test
    @DisplayName("WebServer [6]: POST /api/change-pin updates PIN and POST /api/logout revokes session")
    void testChangePinAndLogoutEndpoints() throws Exception {
        post("/api/verify-pin", "{\"pin\":\"1234\"}");

        HttpResponse<String> changed = post("/api/change-pin", "{\"oldPin\":\"1234\",\"newPin\":\"5678\"}");
        assertEquals(200, changed.statusCode());
        assertTrue(changed.body().contains("\"swHex\":\"9000\""));
        assertTrue(changed.body().contains("80 24 00 00 08 ** ** ** ** ** ** ** **"));

        assertTrue(post("/api/verify-pin", "{\"pin\":\"1234\"}").body().contains("\"swHex\":\"63C2\""));
        assertTrue(post("/api/verify-pin", "{\"pin\":\"5678\"}").body().contains("\"swHex\":\"9000\""));

        HttpResponse<String> logout = post("/api/logout", "{}");
        assertEquals(200, logout.statusCode());
        assertTrue(logout.body().contains("\"swHex\":\"9000\""));
        assertTrue(get("/api/student").body().contains("\"swHex\":\"6982\""));
    }

    @Test
    @DisplayName("WebServer [7]: Three failed PIN attempts block card (6983) and /api/card/reset restores fresh card")
    void testBlockingAndResetEndpoints() throws Exception {
        assertTrue(post("/api/verify-pin", "{\"pin\":\"0000\"}").body().contains("\"swHex\":\"63C2\""));
        assertTrue(post("/api/verify-pin", "{\"pin\":\"1111\"}").body().contains("\"swHex\":\"63C1\""));
        assertTrue(post("/api/verify-pin", "{\"pin\":\"2222\"}").body().contains("\"swHex\":\"6983\""));
        assertTrue(post("/api/verify-pin", "{\"pin\":\"1234\"}").body().contains("\"swHex\":\"6983\""));

        HttpResponse<String> reset = post("/api/card/reset", "{}");
        assertEquals(200, reset.statusCode());
        assertTrue(reset.body().contains("STATUS=ACTIVE;AUTH=0;TRIES=3"));
    }

    @Test
    @DisplayName("WebServer [8]: Invalid HTTP methods, missing JSON fields, and unknown paths return 405/400/404")
    void testInvalidRequests() throws Exception {
        assertEquals(405, get("/api/verify-pin").statusCode());
        assertEquals(400, post("/api/verify-pin", "{}").statusCode());
        assertEquals(400, post("/api/change-pin", "{\"oldPin\":\"1234\"}").statusCode());
        assertEquals(400, post("/api/access", "not-json").statusCode());
        assertEquals(404, get("/api/does-not-exist").statusCode());
        assertEquals(404, get("/missing.html").statusCode());
    }
}
