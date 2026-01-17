package ru.yandex.practicum;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.*;
import ru.yandex.practicum.config.Config;
import ru.yandex.practicum.crypto.Codec;
import ru.yandex.practicum.logging.AppLogger;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.ServerSocket;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.logging.Level;
import java.net.URI;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("HTTP API: /sign и /verify - интеграционные тесты по ТЗ")
class HttpApiTest {

    private static final Gson GSON = new Gson();

    private static HttpServer server;
    private static int port;

    private static final byte[] KEY = Base64.getDecoder().decode(
            "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY="
    );

    @BeforeAll
    static void startServer() throws Exception {
        AppLogger.LOG.setLevel(Level.OFF);
        port = findFreePort();
        Config cfg = Config.createForTests(KEY, port, 256);

        server = ServerHMAC.startForTests(cfg);
    }

    @AfterAll
    static void stopServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    @DisplayName("Успех: /sign -> signature, затем /verify -> ok=true")
    void signThenVerify_success() throws Exception {
        JsonObject signResp = postJson("/sign", "{\"msg\":\"hello\"}", "application/json");
        assertEquals(200, signResp.get("status").getAsInt());

        String signature = signResp.getAsJsonObject("json").get("signature").getAsString();
        assertNotNull(signature);
        assertTrue(Codec.isBase64UrlNoPadding(signature));

        JsonObject verifyResp = postJson("/verify",
                "{\"msg\":\"hello\",\"signature\":\"" + signature + "\"}",
                "application/json");

        assertEquals(200, verifyResp.get("status").getAsInt());
        assertTrue(verifyResp.getAsJsonObject("json").get("ok").getAsBoolean());
    }

    @Test
    @DisplayName("Неверная подпись: меняем 1 байт в signature -> /verify ok=false")
    void verify_wrongSignature_okFalse() throws Exception {
        String signature = extractSignature(postJson("/sign", "{\"msg\":\"hello\"}", "application/json"));
        byte[] sigBytes = Codec.fromBase64UrlNoPaddingStrict(signature);
        sigBytes[0] = (byte) (sigBytes[0] ^ 0x01); // flip 1 bit
        String tampered = Codec.toBase64UrlNoPadding(sigBytes);

        JsonObject verifyResp = postJson("/verify",
                "{\"msg\":\"hello\",\"signature\":\"" + tampered + "\"}",
                "application/json");

        assertEquals(200, verifyResp.get("status").getAsInt());
        assertFalse(verifyResp.getAsJsonObject("json").get("ok").getAsBoolean());
    }

    @Test
    @DisplayName("Изменённое сообщение: signature(\"hello\") для \"hello!\" -> /verify ok=false")
    void verify_changedMessage_okFalse() throws Exception {
        String signature = extractSignature(postJson("/sign", "{\"msg\":\"hello\"}", "application/json"));

        JsonObject verifyResp = postJson("/verify",
                "{\"msg\":\"hello!\",\"signature\":\"" + signature + "\"}",
                "application/json");

        assertEquals(200, verifyResp.get("status").getAsInt());
        assertFalse(verifyResp.getAsJsonObject("json").get("ok").getAsBoolean());
    }

    @Test
    @DisplayName("Невалидная подпись: signature='@@@' -> 400 invalid_signature_format")
    void verify_invalidSignatureFormat_400() throws Exception {
        JsonObject resp = postJson("/verify",
                "{\"msg\":\"hello\",\"signature\":\"@@@\"}",
                "application/json");

        assertEquals(400, resp.get("status").getAsInt());
        assertEquals("invalid_signature_format", resp.getAsJsonObject("json").get("error").getAsString());
    }

    @Test
    @DisplayName("Пустой msg: msg='' -> 400 invalid_msg")
    void sign_emptyMsg_400() throws Exception {
        JsonObject resp = postJson("/sign", "{\"msg\":\"\"}", "application/json");

        assertEquals(400, resp.get("status").getAsInt());
        assertEquals("invalid_msg", resp.getAsJsonObject("json").get("error").getAsString());
    }

    @Test
    @DisplayName("Большое сообщение: msg > maxMsgSizeBytes -> 413 payload_too_large")
    void sign_bigMsg_413() throws Exception {
        String big = "a".repeat(300);

        JsonObject resp = postJson("/sign", "{\"msg\":\"" + big + "\"}", "application/json");

        assertEquals(413, resp.get("status").getAsInt());
        assertEquals("payload_too_large", resp.getAsJsonObject("json").get("error").getAsString());
    }

    @Test
    @DisplayName("Неверный Content-Type: text/plain -> 415 unsupported_media_type")
    void sign_wrongContentType_415() throws Exception {
        JsonObject resp = postJson("/sign", "{\"msg\":\"hello\"}", "text/plain");

        assertEquals(415, resp.get("status").getAsInt());
        assertEquals("unsupported_media_type", resp.getAsJsonObject("json").get("error").getAsString());
    }

    private static int findFreePort() throws IOException {
        try (ServerSocket socket = new ServerSocket(0)) {
            socket.setReuseAddress(true);
            return socket.getLocalPort();
        }
    }

    private static JsonObject postJson(String path, String body, String contentType) throws IOException {
        URI uri = URI.create("http://localhost:" + port + path);
        URL url = uri.toURL();
        HttpURLConnection con = (HttpURLConnection) url.openConnection();
        con.setRequestMethod("POST");
        con.setDoOutput(true);
        con.setRequestProperty("Content-Type", contentType);

        byte[] out = body.getBytes(StandardCharsets.UTF_8);
        con.setFixedLengthStreamingMode(out.length);

        try (OutputStream os = con.getOutputStream()) {
            os.write(out);
        }

        int status = con.getResponseCode();
        String respBody = readResponseBody(con, status);

        JsonObject result = new JsonObject();
        result.addProperty("status", status);

        JsonObject json;
        try {
            json = GSON.fromJson(respBody, JsonObject.class);
        } catch (Exception e) {
            json = new JsonObject();
            json.addProperty("raw", respBody);
        }
        result.add("json", json);
        return result;
    }

    private static String readResponseBody(HttpURLConnection con, int status) throws IOException {
        InputStream is = (status >= 400) ? con.getErrorStream() : con.getInputStream();
        if (is == null) return "";
        try (InputStream in = is) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static String extractSignature(JsonObject resp) {
        assertEquals(200, resp.get("status").getAsInt());
        return resp.getAsJsonObject("json").get("signature").getAsString();
    }
}

