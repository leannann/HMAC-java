package ru.yandex.practicum.http;

import com.google.gson.JsonObject;
import com.sun.net.httpserver.HttpExchange;
import ru.yandex.practicum.config.Config;
import ru.yandex.practicum.crypto.Codec;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

public final class ErrorUtil {
    private ErrorUtil() {}

    public static void sendError(HttpExchange exchange, ApiError err) throws IOException {
        JsonObject obj = new JsonObject();
        obj.addProperty("error", err.code);
        sendJson(exchange, err.httpStatus, obj.toString());
    }

    public static void sendJson(HttpExchange exchange, int status, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    public static ApiError mapThrowable(Throwable t) {
        if (t instanceof ApiException) {
            return ((ApiException) t).error;
        }
        if (t instanceof Codec.InvalidSignatureFormatException) {
            return ApiError.INVALID_SIGNATURE_FORMAT;
        }
        if (t instanceof Config.ConfigException) {
            return ApiError.CONFIG_ERROR;
        }
        return ApiError.INTERNAL;
    }
}
