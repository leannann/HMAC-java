package ru.yandex.practicum.crypto;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

public final class HmacService {
    private static final String MAC_ALG = "HmacSHA256";

    private final byte[] key;

    public HmacService(byte[] key) {
        if (key == null || key.length == 0) {
            throw new IllegalArgumentException("key is empty");
        }
        this.key = key.clone();
    }

    public String sign(String msg) {
        byte[] msgBytes = toUtf8Bytes(msg);
        byte[] sig = hmacSha256(msgBytes);
        return Codec.toBase64UrlNoPadding(sig);
    }

    public boolean verify(String msg, String signature) {
        byte[] msgBytes = toUtf8Bytes(msg);
        byte[] expectedSig = hmacSha256(msgBytes);

        byte[] providedSig = Codec.fromBase64UrlNoPaddingStrict(signature);

        return MessageDigest.isEqual(expectedSig, providedSig);
    }

    private static byte[] toUtf8Bytes(String msg) {
        if (msg == null) {
            throw new IllegalArgumentException("msg is null");
        }
        return msg.getBytes(StandardCharsets.UTF_8);
    }

    private byte[] hmacSha256(byte[] msgBytes) {
        try {
            Mac mac = Mac.getInstance(MAC_ALG);
            mac.init(new SecretKeySpec(key, MAC_ALG));
            return mac.doFinal(msgBytes);
        } catch (Exception e) {
            throw new RuntimeException("internal: cannot compute HMAC-SHA256", e);
        }
    }
}

