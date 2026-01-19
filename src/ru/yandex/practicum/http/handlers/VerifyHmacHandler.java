package ru.yandex.practicum.http.handlers;

import com.google.gson.JsonObject;
import com.sun.net.httpserver.HttpExchange;
import ru.yandex.practicum.config.Config;
import ru.yandex.practicum.crypto.Codec;
import ru.yandex.practicum.crypto.HmacService;
import ru.yandex.practicum.http.ApiError;
import ru.yandex.practicum.http.ApiException;
import ru.yandex.practicum.http.ErrorUtil;
import ru.yandex.practicum.logging.AppLogger;

public final class VerifyHmacHandler extends BaseHandler {

    private final HmacService hmacService;

    public VerifyHmacHandler(Config config, HmacService hmacService) {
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
}

