package ru.yandex.practicum;

import com.sun.net.httpserver.HttpServer;
import ru.yandex.practicum.cli.RotateSecretCli;
import ru.yandex.practicum.config.Config;
import ru.yandex.practicum.crypto.HmacService;
import ru.yandex.practicum.http.handlers.SignHmacHandler;
import ru.yandex.practicum.http.handlers.VerifyHmacHandler;
import ru.yandex.practicum.logging.AppLogger;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.file.Path;
import java.util.concurrent.Executors;

public class ServerHMAC {

    private static final Path CONFIG_PATH = Path.of("config.json");

    public static void main(String[] args) throws Exception {
        if (args != null && args.length > 0 && "rotate-secret".equalsIgnoreCase(args[0])) {
            RotateSecretCli.run(CONFIG_PATH);
            return;
        }

        AppLogger.initFileLogging();

        Config config;
        try {
            config = Config.load(CONFIG_PATH);
        } catch (Config.ConfigException e) {
            System.err.println(e.getMessage());
            System.exit(1);
            return;
        }

        startServer(config);

        System.out.println("HMAC server started on http://localhost:" + config.listenPort);
        System.out.println("Endpoints: POST /sign, POST /verify");
        AppLogger.LOG.info("server_started port=" + config.listenPort);
    }

    public static HttpServer startForTests(Config config) throws IOException {
        return startServer(config);
    }

    private static HttpServer startServer(Config config) throws IOException {
        HmacService hmacService = new HmacService(config.secretKeyBytes);

        HttpServer server = HttpServer.create(new InetSocketAddress(config.listenPort), 0);

        server.createContext("/sign", new SignHmacHandler(config, hmacService));
        server.createContext("/verify", new VerifyHmacHandler(config, hmacService));

        server.setExecutor(Executors.newFixedThreadPool(Math.max(4, Runtime.getRuntime().availableProcessors())));
        server.start();

        return server;
    }
}




