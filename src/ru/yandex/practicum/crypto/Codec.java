package ru.yandex.practicum.crypto;

import java.util.Base64;

public final class Codec {
    private Codec() {}

    public static String toBase64UrlNoPadding(byte[] bytes) {
        if (bytes == null) {
            throw new IllegalArgumentException("bytes is null");
        }
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public static byte[] fromBase64UrlNoPaddingStrict(String s) {
        if (s == null) {
            throw new InvalidSignatureFormatException("signature is null");
        }
        if (s.isEmpty()) {
            throw new InvalidSignatureFormatException("signature is empty");
        }
        if (!isBase64UrlNoPadding(s)) {
            throw new InvalidSignatureFormatException("signature is not base64url (no padding)");
        }

        try {
            return Base64.getUrlDecoder().decode(s);
        } catch (IllegalArgumentException e) {
            throw new InvalidSignatureFormatException("signature cannot be decoded", e);
        }
    }

    public static boolean isBase64UrlNoPadding(String s) {
        if (s == null || s.isEmpty()) return false;

        if (s.indexOf('=') >= 0) return false;

        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            boolean ok =
                    (c >= 'A' && c <= 'Z') ||
                            (c >= 'a' && c <= 'z') ||
                            (c >= '0' && c <= '9') ||
                            c == '-' || c == '_';
            if (!ok) return false;
        }
        return true;
    }

    public static final class InvalidSignatureFormatException extends RuntimeException {
        public InvalidSignatureFormatException(String message) {
            super(message);
        }

        public InvalidSignatureFormatException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}

