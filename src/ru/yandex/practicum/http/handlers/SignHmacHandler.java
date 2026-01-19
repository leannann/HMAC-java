package ru.yandex.practicum.http.handlers;

import com.google.gson.JsonObject;
import com.sun.net.httpserver.HttpExchange;
import ru.yandex.practicum.config.Config;
import ru.yandex.practicum.crypto.HmacService;
import ru.yandex.practicum.http.ApiError;
import ru.yandex.practicum.http.ApiException;
import ru.yandex.practicum.http.ErrorUtil;
import ru.yandex.practicum.logging.AppLogger;

public final class SignHmacHandler extends BaseHandler {

    private final HmacService hmacService;

    public SignHmacHandler(Config config, HmacService hmacService) {
        super(config);
        this.hmacService = hmacService;
    }

    @Override
    protected void handleImpl(HttpExchange exchange) throws Exception {
        requirePost(exchange);
        requireApplicationJson(exchange.getRequestHeaders());

        String body = readBodyAsStringLimited(exchange);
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
}


