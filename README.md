# HMAC: подпись и проверка сообщений (HMAC-SHA256)

Минимальный REST-сервис на Java (без Maven/Gradle), который:
- **POST `/sign`** — вычисляет HMAC-SHA256 подпись сообщения
- **POST `/verify`** — проверяет подпись сообщения

Секретный ключ хранится в `config.json` в **base64**.

> Важно: это **не** шифрование и **не** юридически значимая электронная подпись. Это HMAC (симметричный MAC) для проверки целостности и “кто знает секрет”.

---

## Требования

- JDK 11+
- macOS / Linux / Windows
- Папка `lib/` с jar-зависимостями (Gson, JUnit 5)

---

## Архитектура и структура пакетов

Код разделён по зонам ответственности:

```
src/
  ru/yandex/practicum/
    ServerHMAC.java              // entrypoint, wiring
  ru/yandex/practicum/config/
    Config.java                  // загрузка и валидация config.json
  ru/yandex/practicum/crypto/
    HmacService.java             // HMAC-SHA256
    Codec.java                   // base64url encode/decode
  ru/yandex/practicum/http/
    ApiError.java
    ApiException.java
    ErrorUtil.java               // единый механизм ошибок
  ru/yandex/practicum/http/handlers/
    BaseHandler.java             // общая HTTP-логика
    SignHmacHandler.java         // POST /sign
    VerifyHmacHandler.java       // POST /verify
  ru/yandex/practicum/logging/
    AppLogger.java               // file logging
  ru/yandex/practicum/cli/
    RotateSecretCli.java         // CLI rotate-secret
```

---

## Конфигурация `config.json`

Файл должен лежать в **корне проекта**.

```json
{
  "hmacAlg": "SHA256",
  "secret": "REPLACE_WITH_BASE64_SECRET",
  "listenPort": 8080,
  "maxMsgSizeBytes": 1048576
}
```

Поля:
- `hmacAlg`: `"SHA256"` (допустимо только это значение)
- `secret`: секретный ключ **в base64**
- `listenPort`: порт сервера
- `maxMsgSizeBytes`: лимит на размер тела запроса и на размер `msg`/`signature` в байтах (UTF-8)

---

## Генерация секрета

### macOS / Linux
```bash
openssl rand -base64 32
```

### Windows (PowerShell)
```powershell
$bytes = New-Object byte[] 32
[Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
[Convert]::ToBase64String($bytes)
```

---

## Сборка и запуск (без Maven/Gradle)

### Скомпилировать (рекурсивно по всем .java)

macOS/Linux:
```bash
mkdir -p out
find src -name "*.java" > sources.txt
javac -cp "lib/*" -d out @sources.txt
```

Windows (PowerShell):
```powershell
mkdir out
Get-ChildItem -Recurse -Filter *.java src | ForEach-Object { $_.FullName } | Out-File sources.txt
javac -cp "lib/*" -d out @sources.txt
```

### Запустить сервер

macOS/Linux:
```bash
java -cp "out:lib/*" ru.yandex.practicum.ServerHMAC
```

Windows:
```powershell
java -cp "out;lib/*" ru.yandex.practicum.ServerHMAC
```

Логи пишутся в `logs/server.log`.

---

## API

### Общие правила
- `Content-Type: application/json` обязателен, иначе **415**
- JSON — UTF-8
- Подпись — `base64url` **без padding**
- Есть лимит `maxMsgSizeBytes`:
    - если тело запроса больше — **413**
    - если `msg` или `signature` больше лимита — **413**

---

### POST `/sign`

Запрос:
```json
{ "msg": "string" }
```

Ответ 200:
```json
{ "signature": "base64url" }
```

---

### POST `/verify`

Запрос:
```json
{ "msg": "string", "signature": "base64url" }
```

Ответ 200 (валидно):
```json
{ "ok": true }
```

Ответ 200 (невалидно):
```json
{ "ok": false }
```

---

## Примеры curl

### Подписать
```bash
curl -sS -X POST http://localhost:8080/sign   -H 'Content-Type: application/json'   -d '{"msg":"hello"}'
```

### Проверить
```bash
curl -sS -X POST http://localhost:8080/verify   -H 'Content-Type: application/json'   -d '{"msg":"hello","signature":"<вставить signature из /sign>"}'
```

---

## Ошибки и коды

Все ошибки возвращаются JSON-ом вида:

```json
{ "error": "error_code" }
```

Коды:
- `invalid_json` — тело не JSON или не парсится (**400**)
- `invalid_msg` — `msg` отсутствует/не строка/пустая (**400**)
- `invalid_signature_format` — `signature` отсутствует/не строка/пустая или не base64url (**400**)
- `payload_too_large` — превышен лимит (**413**)
- `unsupported_media_type` — нет `application/json` (**415**)
- `method_not_allowed` — не POST (**405**)
- `internal` — непредвиденная ошибка (**500**)

---

## CLI: rotate-secret (дополнительный функционал)

Утилита для безопасной ротации секрета без ручного редактирования `config.json`.

### Что делает
- Генерирует новый случайный секрет (32 байта)
- Кодирует его в base64
- Обновляет **только поле `secret`** в `config.json`
- Обновление выполняется **атомарно** (`temp` файл → `rename`)
- Не выводит секрет в stdout или логи

### Использование

macOS/Linux:
```bash
java -cp "out:lib/*" ru.yandex.practicum.ServerHMAC rotate-secret
```

Windows:
```powershell
java -cp "out;lib/*" ru.yandex.practicum.ServerHMAC rotate-secret
```

После выполнения сервер при следующем старте автоматически использует новый секрет.

---

## Логирование

- Успешные операции:
    - `op=sign msgBytes=<len>`
    - `op=verify msgBytes=<len> ok=<true|false>`
- Ошибки:
    - `error=<code> status=<http> path=<path> method=<method>`

В логах **НЕ пишется**:
- содержимое `msg`
- содержимое `signature`
- секрет `secret`

---

## Тесты

Есть:
- юнит-тесты для `Codec` и `HmacService`
- интеграционные HTTP-тесты для `/sign` и `/verify`
- тесты для CLI `rotate-secret`

Запускаются кнопкой **Run** в IDE (IntelliJ IDEA).

---

## Ограничения учебной реализации

- HMAC — симметричный MAC (один общий секрет)
- Не асимметричная электронная подпись, нет сертификатов и неотказуемости
- Нет шифрования данных
- Без БД
- Ротация секрета требует рестарта сервера
