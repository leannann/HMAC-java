package ru.yandex.practicum.http;

public enum ApiError {
    INVALID_JSON(400, "invalid_json"),
    INVALID_MSG(400, "invalid_msg"),
    INVALID_SIGNATURE_FORMAT(400, "invalid_signature_format"),

    PAYLOAD_TOO_LARGE(413, "payload_too_large"),
    UNSUPPORTED_MEDIA_TYPE(415, "unsupported_media_type"),
    METHOD_NOT_ALLOWED(405, "method_not_allowed"),

    CONFIG_ERROR(500, "config_error"),
    INTERNAL(500, "internal");

    public final int httpStatus;
    public final String code;

    ApiError(int httpStatus, String code) {
        this.httpStatus = httpStatus;
        this.code = code;
    }
}
