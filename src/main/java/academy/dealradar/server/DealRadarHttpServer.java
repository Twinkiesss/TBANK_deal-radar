package academy.dealradar.server;

import academy.dealradar.config.AppConfig;
import academy.dealradar.report.RunReport;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

public final class DealRadarHttpServer {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final int HTTP_OK = 200;
    private static final int HTTP_BAD_REQUEST = 400;
    private static final int HTTP_INTERNAL_ERROR = 500;

    private DealRadarHttpServer() {}

    public static HttpServer start(int port, AppConfig config, Function<@Nullable String, RunReport> checkExecutor)
            throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/health", exchange -> writeJson(exchange, HTTP_OK, "{\"status\":\"UP\"}"));
        server.createContext("/check", exchange -> handleCheck(exchange, config, checkExecutor));
        server.setExecutor(Executors.newCachedThreadPool());
        server.start();
        return server;
    }

    private static void handleCheck(
            HttpExchange exchange, AppConfig config, Function<@Nullable String, RunReport> checkExecutor)
            throws IOException {
        try {
            Map<String, String> query = parseQuery(exchange.getRequestURI().getRawQuery());
            String productId = query.get("product");
            if (productId != null && config.products().stream().noneMatch(p -> p.id().equals(productId))) {
                writeJson(exchange, HTTP_BAD_REQUEST, "{\"error\":\"unknown product\"}");
                return;
            }
            RunReport report = checkExecutor.apply(productId);
            writeJson(exchange, HTTP_OK, MAPPER.writeValueAsString(report));
        } catch (IllegalArgumentException | IllegalStateException exception) {
            writeJson(
                    exchange,
                    HTTP_INTERNAL_ERROR,
                    MAPPER.writeValueAsString(Map.of("error", String.valueOf(exception.getMessage()))));
        }
    }

    private static Map<String, String> parseQuery(@Nullable String rawQuery) {
        if (rawQuery == null || rawQuery.isBlank()) {
            return Map.of();
        }
        Map<String, String> result = new HashMap<>();
        for (String pair : rawQuery.split("&")) {
            int sep = pair.indexOf('=');
            if (sep > 0) {
                result.put(pair.substring(0, sep), pair.substring(sep + 1));
            }
        }
        return result;
    }

    private static void writeJson(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json; charset=utf-8");
        exchange.sendResponseHeaders(status, bytes.length);
        try (var out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }
}
