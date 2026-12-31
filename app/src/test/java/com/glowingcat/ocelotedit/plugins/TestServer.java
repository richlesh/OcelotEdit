/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.plugins;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** A small web server on the loopback address, for testing downloads. */
public final class TestServer implements AutoCloseable {

    private final HttpServer server;
    private final Map<String, byte[]> files = new ConcurrentHashMap<>();
    private final Map<String, String> redirects = new ConcurrentHashMap<>();
    private final Map<String, Integer> statuses = new ConcurrentHashMap<>();
    public final java.util.List<String> requests = new java.util.concurrent.CopyOnWriteArrayList<>();
    public final java.util.List<String> userAgents = new java.util.concurrent.CopyOnWriteArrayList<>();

    public TestServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            String path = exchange.getRequestURI().getPath();
            requests.add(path);
            String ua = exchange.getRequestHeaders().getFirst("User-Agent");
            if (ua != null) userAgents.add(ua);
            try (exchange) {
                if (redirects.containsKey(path)) {
                    exchange.getResponseHeaders().add("Location", redirects.get(path));
                    exchange.sendResponseHeaders(302, -1);
                } else if (statuses.containsKey(path)) {
                    exchange.sendResponseHeaders(statuses.get(path), -1);
                } else if (files.containsKey(path)) {
                    byte[] body = files.get(path);
                    exchange.sendResponseHeaders(200, body.length);
                    try (OutputStream out = exchange.getResponseBody()) {
                        out.write(body);
                    }
                } else {
                    exchange.sendResponseHeaders(404, -1);
                }
            }
        });
        server.start();
    }

    public String url(String path) {
        return "http://127.0.0.1:" + server.getAddress().getPort() + path;
    }

    public TestServer file(String path, byte[] body) {
        files.put(path, body);
        return this;
    }

    public TestServer file(String path, String body) {
        return file(path, body.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    public TestServer redirect(String path, String to) {
        redirects.put(path, to);
        return this;
    }

    public TestServer status(String path, int status) {
        statuses.put(path, status);
        return this;
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
