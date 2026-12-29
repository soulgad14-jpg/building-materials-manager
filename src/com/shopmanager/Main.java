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

        boolean isCloudRun = System.getenv("K_SERVICE") != null;
        String host = isCloudRun ? "0.0.0.0" : "127.0.0.1";
        Path baseDir = Paths.get("").toAbsolutePath();
        Path dbFile = isCloudRun
            ? Paths.get("/tmp", "shop.db")
            : baseDir.resolve("database").resolve("shop.db");
        Path schemaFile = baseDir.resolve("database").resolve("schema.sql");
        Path webRoot = baseDir.resolve("web");

        DataStore store = new DataStore(dbFile, schemaFile);
        HttpServer server = HttpServer.create(new InetSocketAddress(host, port), 0);
        server.createContext("/api", new ApiHandler(store));
        server.createContext("/", new StaticFileHandler(webRoot));
        server.setExecutor(Executors.newFixedThreadPool(8));
        server.start();

        System.out.println("============================================================");
        System.out.println("  نظام إدارة محل مواد البناء والأدوات الصحية والكهربائية (Java + SQL)");
        System.out.println("  URL: http://localhost:" + port);
        System.out.println("  SQL Database: " + dbFile);
        System.out.println("============================================================");
    }
}
