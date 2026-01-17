package ru.yandex.practicum;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import ru.yandex.practicum.crypto.Codec;
import ru.yandex.practicum.crypto.HmacService;

import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("HmacService: HMAC-SHA256 подпись и проверка + constant-time compare")
class HmacServiceTest {

    private static final byte[] KEY = Base64.getDecoder().decode("MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=");

    @Test
    @DisplayName("Детерминизм: одинаковый msg при одном ключе -> одинаковая signature")
    void sign_isDeterministic() {
        HmacService svc = new HmacService(KEY);

        String s1 = svc.sign("hello");
        String s2 = svc.sign("hello");

        assertEquals(s1, s2, "Подпись должна быть детерминированной при неизменном ключе");
        assertTrue(Codec.isBase64UrlNoPadding(s1), "Подпись должна быть в base64url без padding");
        assertFalse(s1.contains("="), "Padding '=' запрещен");
    }

    @Test
    @DisplayName("Успех: подпись для msg проходит verify(msg, signature) -> true")
    void verify_success() {
        HmacService svc = new HmacService(KEY);

        String sig = svc.sign("hello");
        assertTrue(svc.verify("hello", sig), "Подпись должна валидироваться для исходного сообщения");
    }

    @Test
    @DisplayName("Неверная подпись: меняем 1 байт в подписи -> verify возвращает false")
    void verify_wrongSignature_false() {
        HmacService svc = new HmacService(KEY);

        String sig = svc.sign("hello");

        byte[] sigBytes = Codec.fromBase64UrlNoPaddingStrict(sig);

        sigBytes[0] = (byte) (sigBytes[0] ^ 0x01);

        String tampered = Codec.toBase64UrlNoPadding(sigBytes);

        assertTrue(Codec.isBase64UrlNoPadding(tampered), "После подмены строка все еще base64url");
        assertFalse(svc.verify("hello", tampered), "Изменённая подпись не должна валидироваться");
    }

    @Test
    @DisplayName("Измененное сообщение: signature(\"hello\") не валидируется для \"hello!\" -> false")
    void verify_changedMessage_false() {
        HmacService svc = new HmacService(KEY);

        String sig = svc.sign("hello");
        assertFalse(svc.verify("hello!", sig), "Подпись другого сообщения должна быть невалидной");
    }

    @Test
    @DisplayName("Невалидный формат signature: '@@@' -> выбрасывается InvalidSignatureFormatException")
    void verify_invalidSignatureFormat_throws() {
        HmacService svc = new HmacService(KEY);

        assertThrows(
                Codec.InvalidSignatureFormatException.class,
                () -> svc.verify("hello", "@@@"),
                "Невалидная base64url подпись должна приводить к ошибке формата"
        );
    }
}

