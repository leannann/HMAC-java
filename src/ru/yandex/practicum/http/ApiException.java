package ru.yandex.practicum.http;

public final class ApiException extends RuntimeException {
    public final ApiError error;

    public ApiException(ApiError error) {
        super(error.code);
        this.error = error;
    }

    public ApiException(ApiError error, Throwable cause) {
        super(error.code, cause);
        this.error = error;
    }
}