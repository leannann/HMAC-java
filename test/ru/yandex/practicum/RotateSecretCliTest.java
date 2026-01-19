package ru.yandex.practicum;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.yandex.practicum.cli.RotateSecretCli;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("CLI rotate-secret: атомарное обновление config.json и генерация нового секрета")
class RotateSecretCliTest {

    private static final Gson GSON = new Gson();

    @TempDir
    Path tmpDir;

    @Test
    @DisplayName("rotateSecret: меняет secret, сохраняет остальные поля, секрет валиден base64")
    void rotateSecret_changesOnlySecret_andIsBase64() throws Exception {
        Path cfg = tmpDir.resolve("config.json");
        String initialSecret = Base64.getEncoder().encodeToString(new byte[32]); // валидный base64

        String initial = "{\n" +
                "  \"hmacAlg\": \"SHA256\",\n" +
                "  \"secret\": \"" + initialSecret + "\",\n" +
                "  \"listenPort\": 8080,\n" +
                "  \"maxMsgSizeBytes\": 1048576\n" +
                "}\n";
        Files.writeString(cfg, initial, StandardCharsets.UTF_8);

        String newSecret = RotateSecretCli.rotateSecret(cfg, 32);

        assertNotNull(newSecret);
        assertNotEquals(initialSecret, newSecret, "Секрет должен измениться");

        String updated = Files.readString(cfg, StandardCharsets.UTF_8);
        JsonObject obj = GSON.fromJson(updated, JsonObject.class);

        assertEquals("SHA256", obj.get("hmacAlg").getAsString());
        assertEquals(8080, obj.get("listenPort").getAsInt());
        assertEquals(1048576, obj.get("maxMsgSizeBytes").getAsInt());
        assertEquals(newSecret, obj.get("secret").getAsString());

        byte[] decoded = Base64.getDecoder().decode(newSecret);
        assertEquals(32, decoded.length);
    }

    @Test
    @DisplayName("rotateSecret: пишет через temp+rename (после выполнения временные файлы не остаются)")
    void rotateSecret_noTempLeftovers() throws Exception {
        Path cfg = tmpDir.resolve("config.json");
        String initialSecret = Base64.getEncoder().encodeToString(new byte[32]);

        Files.writeString(cfg,
                "{ \"hmacAlg\":\"SHA256\", \"secret\":\"" + initialSecret + "\", \"listenPort\":8080, \"maxMsgSizeBytes\":1000 }",
                StandardCharsets.UTF_8);

        RotateSecretCli.rotateSecret(cfg, 32);

        long leftovers;
        try (var paths = Files.list(tmpDir)) {
            leftovers = paths
                    .filter(p -> p.getFileName().toString().startsWith("config.json.") &&
                            p.getFileName().toString().endsWith(".tmp"))
                    .count();
        }

        assertEquals(0, leftovers, "Временные файлы не должны оставаться");
    }
}

