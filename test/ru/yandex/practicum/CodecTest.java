package ru.yandex.practicum;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import ru.yandex.practicum.crypto.Codec;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Codec: base64url без padding - кодирование и валидация подписи")
class CodecTest {

    @Test
    @DisplayName("Round-trip: encode → decode возвращает исходные байты")
    void encodeDecode_roundTrip_ok() {
        byte[] original = "hello".getBytes(StandardCharsets.UTF_8);

        String b64url = Codec.toBase64UrlNoPadding(original);

        assertNotNull(b64url, "Подпись не должна быть null");
        assertFalse(b64url.isEmpty(), "Подпись не должна быть пустой");
        assertFalse(b64url.contains("="), "base64url не должен содержать padding '='");

        byte[] decoded = Codec.fromBase64UrlNoPaddingStrict(b64url);
        assertArrayEquals(original, decoded, "После decode должны получиться исходные байты");
    }

    @Test
    @DisplayName("isBase64UrlNoPadding: принимает допустимый base64url-алфавит")
    void isBase64UrlNoPadding_acceptsUrlAlphabet() {
        assertTrue(
                Codec.isBase64UrlNoPadding("AZaz09-_"),
                "Допустимы символы A-Z a-z 0-9 - _"
        );
    }

    @Test
    @DisplayName("Padding '=' запрещен и должен приводить к invalid_signature_format")
    void isBase64UrlNoPadding_rejectsPadding() {
        assertFalse(
                Codec.isBase64UrlNoPadding("abcd="),
                "Padding '=' запрещен по ТЗ"
        );

        assertThrows(
                Codec.InvalidSignatureFormatException.class,
                () -> Codec.fromBase64UrlNoPaddingStrict("abcd="),
                "decode должен выбрасывать InvalidSignatureFormatException"
        );
    }

    @Test
    @DisplayName("Недопустимые символы (например '@') отвергаются")
    void isBase64UrlNoPadding_rejectsNonUrlChars() {
        assertFalse(
                Codec.isBase64UrlNoPadding("@@@"),
                "Символ '@' не входит в base64url"
        );

        assertThrows(
                Codec.InvalidSignatureFormatException.class,
                () -> Codec.fromBase64UrlNoPaddingStrict("@@@"),
                "decode должен выбрасывать InvalidSignatureFormatException"
        );
    }

    @Test
    @DisplayName("Пустая строка подписи считается невалидной")
    void decode_rejectsEmpty() {
        assertFalse(
                Codec.isBase64UrlNoPadding(""),
                "Пустая строка не является валидной подписью"
        );

        assertThrows(
                Codec.InvalidSignatureFormatException.class,
                () -> Codec.fromBase64UrlNoPaddingStrict(""),
                "Пустая подпись должна приводить к ошибке формата"
        );
    }

    @Test
    @DisplayName("Null подпись считается невалидной")
    void decode_rejectsNull() {
        assertFalse(
                Codec.isBase64UrlNoPadding(null),
                "null не является валидной подписью"
        );

        assertThrows(
                Codec.InvalidSignatureFormatException.class,
                () -> Codec.fromBase64UrlNoPaddingStrict(null),
                "null подпись должна приводить к ошибке формата"
        );
    }
}


