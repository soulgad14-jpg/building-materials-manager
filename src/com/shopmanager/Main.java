package com.shopmanager;

import com.shopmanager.api.ApiHandler;
import com.shopmanager.store.DataStore;
import com.shopmanager.web.StaticFileHandler;
import com.sun.net.httpserver.HttpServer;

import java.net.InetSocketAddress;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.concurrent.Executors;

/**
 * Main entry point for the Building Materials, Sanitary Ware & Electrical Shop Management System.
 */
public class Main {
    public static void main(String[] args) throws Exception {
        int port = 8080;
        String envPort = System.getenv("PORT");
        if (envPort != null && !envPort.isBlank()) {
            try {
                port = Integer.parseInt(envPort.trim());
            } catch (NumberFormatException ignored) {}
        }

        String host = System.getenv("K_SERVICE") != null ? "0.0.0.0" : "127.0.0.1";
        Path baseDir = Paths.get("").toAbsolutePath();
        Path dataFile = baseDir.resolve("data").resolve("store.json");
        Path webRoot = baseDir.resolve("web");

        DataStore store = new DataStore(dataFile);
        HttpServer server = HttpServer.create(new InetSocketAddress(host, port), 0);
        server.createContext("/api", new ApiHandler(store));
        server.createContext("/", new StaticFileHandler(webRoot));
        server.setExecutor(Executors.newFixedThreadPool(8));
        server.start();

        System.out.println("============================================================");
        System.out.println("  نظام إدارة محل مواد البناء والأدوات الصحية والكهربائية (Java)");
        System.out.println("  URL: http://localhost:" + port);
        System.out.println("  Data file: " + dataFile);
        System.out.println("============================================================");
    }
}
