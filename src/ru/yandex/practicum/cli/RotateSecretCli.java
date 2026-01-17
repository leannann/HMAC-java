package ru.yandex.practicum.cli;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.SecureRandom;
import java.util.Base64;

public final class RotateSecretCli {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final SecureRandom RNG = new SecureRandom();

    private RotateSecretCli() {}

    public static void run(Path configPath) {
        run(configPath, 32);
    }

    public static void run(Path configPath, int secretBytesLen) {
        try {
            rotateSecret(configPath, secretBytesLen);
            System.out.println("Secret rotated successfully.");
            System.out.println("New secret (base64) written to config.json.");
        } catch (Exception e) {
            System.err.println("rotate-secret failed: " + e.getMessage());
            System.exit(2);
        }
    }

    public static String rotateSecret(Path configPath, int secretBytesLen) throws IOException {
        if (secretBytesLen <= 0) {
            throw new IllegalArgumentException("secretBytesLen must be > 0");
        }
        if (!Files.exists(configPath)) {
            throw new IOException("config.json not found: " + configPath.toAbsolutePath());
        }

        String json = Files.readString(configPath, StandardCharsets.UTF_8);
        JsonObject obj;
        try {
            obj = GSON.fromJson(json, JsonObject.class);
        } catch (Exception e) {
            throw new IOException("invalid JSON in config.json", e);
        }
        if (obj == null || !obj.isJsonObject()) {
            throw new IOException("invalid JSON object in config.json");
        }

        byte[] secretBytes = new byte[secretBytesLen];
        RNG.nextBytes(secretBytes);
        String newSecretB64 = Base64.getEncoder().encodeToString(secretBytes);

        obj.addProperty("secret", newSecretB64);

        Path dir = configPath.toAbsolutePath().getParent();
        if (dir == null) dir = Path.of(".").toAbsolutePath();

        Path tmp = Files.createTempFile(dir, "config.json.", ".tmp");
        try {
            Files.writeString(tmp, GSON.toJson(obj), StandardCharsets.UTF_8,
                    StandardOpenOption.TRUNCATE_EXISTING);

            Files.move(tmp, configPath,
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE);
        } finally {
            try { Files.deleteIfExists(tmp); } catch (Exception ignored) {}
        }

        return newSecretB64;
    }
}

