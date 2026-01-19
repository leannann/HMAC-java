package ru.yandex.practicum.logging;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.logging.*;

public final class AppLogger {
    private AppLogger() {}

    public static final Logger LOG = Logger.getLogger("ru.yandex.practicum.hmac");

    public static void initFileLogging() {
        try {
            LOG.setUseParentHandlers(false); // не дублировать в консоль стандартными хендлерами
            LOG.setLevel(Level.INFO);

            Path dir = Path.of("logs");
            Files.createDirectories(dir);

            FileHandler fh = getFileHandler(dir);

            LOG.addHandler(fh);
        } catch (IOException e) {
            System.err.println("WARN: cannot init file logging: " + e.getMessage());
        }
    }

    private static FileHandler getFileHandler(Path dir) throws IOException {
        Path file = dir.resolve("server.log");
        FileHandler fh = new FileHandler(file.toString(), true);
        fh.setEncoding("UTF-8");
        fh.setLevel(Level.INFO);
        fh.setFormatter(new SimpleFormatter() {
            private static final String FMT = "%1$tF %1$tT %2$-7s %3$s%n";
            @Override
            public synchronized String format(LogRecord r) {
                return String.format(FMT, r.getMillis(), r.getLevel().getName(), r.getMessage());
            }
        });
        return fh;
    }
}