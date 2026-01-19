package ru.yandex.practicum.config;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;

public final class Config {
    private static final Gson GSON = new Gson();

    public final String hmacAlg;
    public final byte[] secretKeyBytes;
    public final int listenPort;
    public final int maxMsgSizeBytes;

    private Config(String hmacAlg, byte[] secretKeyBytes, int listenPort, int maxMsgSizeBytes) {
        this.hmacAlg = hmacAlg;
        this.secretKeyBytes = secretKeyBytes;
        this.listenPort = listenPort;
        this.maxMsgSizeBytes = maxMsgSizeBytes;
    }

    public static Config load(Path path) {
        String json = readFile(path);
        RawConfig raw = parseJson(json);
        return validateAndBuild(raw);
    }

    private static String readFile(Path path) {
        try {
            if (!Files.exists(path)) {
                throw new FileNotFoundException("config.json not found: " + path.toAbsolutePath());
            }
            return Files.readString(path, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new ConfigException("config_error: cannot read config.json: " + e.getMessage(), e);
        }
    }

    private static RawConfig parseJson(String json) {
        try {
            RawConfig raw = GSON.fromJson(json, RawConfig.class);
            if (raw == null) {
                throw new ConfigException("config_error: config.json is empty or invalid");
            }
            return raw;
        } catch (JsonParseException e) {
            throw new ConfigException("config_error: invalid JSON in config.json", e);
        }
    }

    private static Config validateAndBuild(RawConfig raw) {
        String alg = safeTrim(raw.hmacAlg);
        if (alg == null || alg.isEmpty()) {
            throw new ConfigException("config_error: field 'hmacAlg' is required (expected: \"SHA256\")");
        }
        if (!"SHA256".equalsIgnoreCase(alg)) {
            throw new ConfigException("config_error: unsupported hmacAlg='" + alg + "' (only SHA256 is allowed)");
        }

        int port = (raw.listenPort == null) ? 8080 : raw.listenPort;
        if (port < 1 || port > 65535) {
            throw new ConfigException("config_error: invalid listenPort=" + port + " (must be 1..65535)");
        }

        int maxSize = (raw.maxMsgSizeBytes == null) ? (1024 * 1024) : raw.maxMsgSizeBytes;
        if (maxSize <= 0) {
            throw new ConfigException("config_error: invalid maxMsgSizeBytes=" + maxSize + " (must be > 0)");
        }
        if (maxSize > 50 * 1024 * 1024) {
            throw new ConfigException("config_error: maxMsgSizeBytes too large (" + maxSize + "), refuse to start");
        }

        String secretB64 = safeTrim(raw.secret);
        if (secretB64 == null || secretB64.isEmpty()) {
            throw new ConfigException("config_error: field 'secret' is required (base64)");
        }

        byte[] keyBytes = decodeBase64Strict(secretB64);

        if (keyBytes.length < 16) {
            throw new ConfigException("config_error: secret is too short (" + keyBytes.length + " bytes). Use >= 16 bytes");
        }

        return new Config("SHA256", keyBytes, port, maxSize);
    }

    private static byte[] decodeBase64Strict(String b64) {
        try {
            return Base64.getDecoder().decode(b64);
        } catch (IllegalArgumentException e) {
            throw new ConfigException("config_error: invalid base64 in field 'secret'", e);
        }
    }

    private static String safeTrim(String s) {
        return s == null ? null : s.trim();
    }

    private static final class RawConfig {
        String hmacAlg;
        String secret;
        Integer listenPort;
        Integer maxMsgSizeBytes;
    }

    public static final class ConfigException extends RuntimeException {
        public ConfigException(String message) {
            super(message);
        }
        public ConfigException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    public static Config createForTests(byte[] secretKeyBytes, int listenPort, int maxMsgSizeBytes) {
        if (secretKeyBytes == null || secretKeyBytes.length == 0) {
            throw new ConfigException("config_error: secret is empty");
        }
        if (listenPort < 1 || listenPort > 65535) {
            throw new ConfigException("config_error: invalid listenPort=" + listenPort);
        }
        if (maxMsgSizeBytes <= 0) {
            throw new ConfigException("config_error: invalid maxMsgSizeBytes=" + maxMsgSizeBytes);
        }
        return new Config("SHA256", secretKeyBytes.clone(), listenPort, maxMsgSizeBytes);
    }
}

