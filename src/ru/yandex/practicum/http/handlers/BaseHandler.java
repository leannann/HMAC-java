package ru.yandex.practicum.http.handlers;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import ru.yandex.practicum.config.Config;
import ru.yandex.practicum.http.ApiError;
import ru.yandex.practicum.http.ApiException;
import ru.yandex.practicum.http.ErrorUtil;
import ru.yandex.practicum.logging.AppLogger;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.logging.Level;

public abstract class BaseHandler implements HttpHandler {
    protected static final Gson GSON = new Gson();

    protected final Config config;

    protected BaseHandler(Config config) {
        this.config = config;
    }

    @Override
    public final void handle(HttpExchange exchange) throws IOException {
        try {
            handleImpl(exchange);
        } catch (Throwable t) {
            ApiError err = ErrorUtil.mapThrowable(t);

            String path = exchange.getRequestURI() != null ? exchange.getRequestURI().getPath() : "?";
            String method = exchange.getRequestMethod();
            String line = "error=" + err.code + " status=" + err.httpStatus + " path=" + path + " method=" + method;

            if (err.httpStatus >= 500) {
                AppLogger.LOG.log(Level.SEVERE, line);
            } else {
                AppLogger.LOG.info(line);
            }

            ErrorUtil.sendError(exchange, err);
        } finally {
            exchange.close();
        }
    }

    protected abstract void handleImpl(HttpExchange exchange) throws Exception;

    protected void requirePost(HttpExchange exchange) {
        if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            throw new ApiException(ApiError.METHOD_NOT_ALLOWED);
        }
    }

    protected void requireApplicationJson(Headers headers) {
        String ct = headers.getFirst("Content-Type");
        if (ct == null) ct = headers.getFirst("content-type");
        if (ct == null || !ct.toLowerCase().startsWith("application/json")) {
            throw new ApiException(ApiError.UNSUPPORTED_MEDIA_TYPE);
        }
    }

    protected JsonObject parseJsonObjectOrThrow(String body) {
        try {
            JsonObject obj = GSON.fromJson(body, JsonObject.class);
            if (obj == null) throw new ApiException(ApiError.INVALID_JSON);
            return obj;
        } catch (JsonParseException e) {
            throw new ApiException(ApiError.INVALID_JSON, e);
        }
    }

    protected String requireNonEmptyString(JsonObject obj, String field, ApiError errorIfInvalid) {
        if (obj == null || !obj.has(field) || obj.get(field).isJsonNull()) {
            throw new ApiException(errorIfInvalid);
        }
        if (!obj.get(field).isJsonPrimitive() || !obj.get(field).getAsJsonPrimitive().isString()) {
            throw new ApiException(errorIfInvalid);
        }
        String val = obj.get(field).getAsString();
        if (val == null || val.isEmpty()) {
            throw new ApiException(errorIfInvalid);
        }
        return val;
    }

    protected int utf8Size(String s) {
        return s.getBytes(StandardCharsets.UTF_8).length;
    }

    protected String readBodyAsStringLimited(HttpExchange exchange) throws IOException {
        int maxBytes = config.maxMsgSizeBytes;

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
}


