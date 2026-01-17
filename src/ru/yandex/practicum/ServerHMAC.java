package ru.yandex.practicum;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import ru.yandex.practicum.cli.RotateSecretCli;
import ru.yandex.practicum.config.Config;
import ru.yandex.practicum.crypto.Codec;
import ru.yandex.practicum.crypto.HmacService;
import ru.yandex.practicum.http.ApiError;
import ru.yandex.practicum.http.ApiException;
import ru.yandex.practicum.http.ErrorUtil;
import ru.yandex.practicum.logging.AppLogger;

import java.io.*;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.concurrent.Executors;
import java.util.logging.Level;

public class ServerHMAC {

    private static final Gson GSON = new Gson();

    public static void main(String[] args) throws Exception {

        Path configPath = Path.of("config.json");
        if (args != null && args.length > 0 && "rotate-secret".equalsIgnoreCase(args[0])) {
            RotateSecretCli.run(configPath);
            return;
        }
        AppLogger.initFileLogging();

        Config config;
        try {
            config = Config.load(configPath);
        } catch (Config.ConfigException e) {
            System.err.println(e.getMessage());
            if (e.getCause() != null) {
                System.err.println("Cause: " + e.getCause().getClass().getSimpleName());
            }
            AppLogger.LOG.log(Level.SEVERE, "error=config_error status=500 during_startup");
            System.exit(1);
            return;
        }

        HmacService hmacService = new HmacService(config.secretKeyBytes);

        int port = config.listenPort;
        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);

        server.createContext("/sign", exchange -> handleWithErrors(exchange, () -> handleSign(exchange, config, hmacService)));
        server.createContext("/verify", exchange -> handleWithErrors(exchange, () -> handleVerify(exchange, config, hmacService)));

        server.setExecutor(Executors.newFixedThreadPool(Math.max(4, Runtime.getRuntime().availableProcessors())));
        server.start();

        System.out.println("HMAC server started on http://localhost:" + port);
        System.out.println("Endpoints: POST /sign, POST /verify");
        AppLogger.LOG.info("server_started port=" + port);
    }

    public static HttpServer startForTests(Config config) throws IOException {
        HmacService hmacService = new HmacService(config.secretKeyBytes);

        HttpServer server = HttpServer.create(new InetSocketAddress(config.listenPort), 0);
        server.createContext("/sign", exchange -> handleWithErrors(exchange, () -> handleSign(exchange, config, hmacService)));
        server.createContext("/verify", exchange -> handleWithErrors(exchange, () -> handleVerify(exchange, config, hmacService)));

        server.setExecutor(Executors.newFixedThreadPool(Math.max(4, Runtime.getRuntime().availableProcessors())));
        server.start();
        return server;
    }

    private static void handleWithErrors(HttpExchange exchange, ExchangeHandler handler) throws IOException {
        try {
            handler.handle();
        } catch (Throwable t) {
            ApiError err = ErrorUtil.mapThrowable(t);

            String path = exchange.getRequestURI() != null ? exchange.getRequestURI().getPath() : "?";
            String method = exchange.getRequestMethod();
            String line = "error=" + err.code + " status=" + err.httpStatus + " path=" + path + " method=" + method;

            if (err.httpStatus >= 500) {
                AppLogger.LOG.severe(line);
            } else {
                AppLogger.LOG.info(line);
            }


            ErrorUtil.sendError(exchange, err);
        } finally {
            exchange.close();
        }
    }

    private static void handleSign(HttpExchange exchange, Config config, HmacService hmacService) throws IOException {
        requirePost(exchange);
        requireApplicationJson(exchange.getRequestHeaders());

        String body = readBodyAsStringLimited(exchange, config.maxMsgSizeBytes);

        JsonObject json = parseJsonObjectOrThrow(body);
        String msg = requireNonEmptyString(json, "msg", ApiError.INVALID_MSG);

        int msgBytes = utf8Size(msg);
        if (msgBytes > config.maxMsgSizeBytes) {
            throw new ApiException(ApiError.PAYLOAD_TOO_LARGE);
        }

        String signature = hmacService.sign(msg);

        JsonObject resp = new JsonObject();
        resp.addProperty("signature", signature);
        ErrorUtil.sendJson(exchange, 200, resp.toString());

        AppLogger.LOG.info("op=sign msgBytes=" + msgBytes);
    }

    private static void handleVerify(HttpExchange exchange, Config config, HmacService hmacService) throws IOException {
        requirePost(exchange);
        requireApplicationJson(exchange.getRequestHeaders());

        String body = readBodyAsStringLimited(exchange, config.maxMsgSizeBytes);

        JsonObject json = parseJsonObjectOrThrow(body);
        String msg = requireNonEmptyString(json, "msg", ApiError.INVALID_MSG);
        String signature = requireNonEmptyString(json, "signature", ApiError.INVALID_SIGNATURE_FORMAT);

        int msgBytes = utf8Size(msg);
        int sigBytes = utf8Size(signature);

        if (msgBytes > config.maxMsgSizeBytes || sigBytes > config.maxMsgSizeBytes) {
            throw new ApiException(ApiError.PAYLOAD_TOO_LARGE);
        }

        boolean ok;
        try {
            ok = hmacService.verify(msg, signature);
        } catch (Codec.InvalidSignatureFormatException ex) {
            throw new ApiException(ApiError.INVALID_SIGNATURE_FORMAT, ex);
        }

        JsonObject resp = new JsonObject();
        resp.addProperty("ok", ok);
        ErrorUtil.sendJson(exchange, 200, resp.toString());

        AppLogger.LOG.info("op=verify msgBytes=" + msgBytes + " ok=" + ok);
    }


    private static void requirePost(HttpExchange exchange) {
        if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            throw new ApiException(ApiError.METHOD_NOT_ALLOWED);
        }
    }

    private static void requireApplicationJson(Headers headers) {
        String ct = headers.getFirst("Content-Type");
        if (ct == null) ct = headers.getFirst("content-type");
        if (ct == null || !ct.toLowerCase().startsWith("application/json")) {
            throw new ApiException(ApiError.UNSUPPORTED_MEDIA_TYPE);
        }
    }

    private static JsonObject parseJsonObjectOrThrow(String body) {
        try {
            JsonObject obj = GSON.fromJson(body, JsonObject.class);
            if (obj == null) {
                throw new ApiException(ApiError.INVALID_JSON);
            }
            return obj;
        } catch (JsonParseException e) {
            throw new ApiException(ApiError.INVALID_JSON, e);
        }
    }

    private static String requireNonEmptyString(JsonObject obj, String field, ApiError errorIfMissingOrInvalid) {
        if (obj == null || !obj.has(field) || obj.get(field).isJsonNull()) {
            throw new ApiException(errorIfMissingOrInvalid);
        }
        if (!obj.get(field).isJsonPrimitive() || !obj.get(field).getAsJsonPrimitive().isString()) {
            throw new ApiException(errorIfMissingOrInvalid);
        }
        String val = obj.get(field).getAsString();
        if (val == null || val.isEmpty()) {
            throw new ApiException(errorIfMissingOrInvalid);
        }
        return val;
    }

    private static int utf8Size(String s) {
        return s.getBytes(StandardCharsets.UTF_8).length;
    }

    private static String readBodyAsStringLimited(HttpExchange exchange, int maxBytes) throws IOException {
        String cl = exchange.getRequestHeaders().getFirst("Content-Length");
        if (cl != null) {
            try {
                long len = Long.parseLong(cl.trim());
                if (len > maxBytes) throw new ApiException(ApiError.PAYLOAD_TOO_LARGE);
            } catch (NumberFormatException ignored) {
            }
        }

        try (InputStream is = exchange.getRequestBody()) {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int read;
            int total = 0;

            while ((read = is.read(buf)) != -1) {
                total += read;
                if (total > maxBytes) {
                    throw new ApiException(ApiError.PAYLOAD_TOO_LARGE);
                }
                baos.write(buf, 0, read);
            }

            return baos.toString(StandardCharsets.UTF_8);
        }
    }

    @FunctionalInterface
    private interface ExchangeHandler {
        void handle() throws Exception;
    }
}



