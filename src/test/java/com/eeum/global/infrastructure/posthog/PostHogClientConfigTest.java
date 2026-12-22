package com.eeum.global.infrastructure.posthog;

import static org.assertj.core.api.Assertions.assertThat;

import com.eeum.global.analytics.AnalyticsSender;
import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.zip.GZIPInputStream;
import org.junit.jupiter.api.Test;

class PostHogClientConfigTest {

    private final PostHogClientConfig config = new PostHogClientConfig();

    @Test
    void 토큰이_없으면_PostHog_클라이언트를_만들지_않는다() {
        AnalyticsSender sender = config.analyticsSender("", PostHogClientConfig.DEFAULT_HOST);

        assertThat(sender).isNotInstanceOf(PostHogAnalyticsSender.class);
        sender.send("1", "post created", Map.of());
    }

    @Test
    void 종료할_때_큐에_남은_이벤트를_전송한다() throws IOException {
        List<String> bodies = new CopyOnWriteArrayList<>();
        HttpServer server = HttpServer.create(
            new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            byte[] body = exchange.getRequestBody().readAllBytes();
            boolean gzip = "gzip".equals(exchange.getRequestHeaders().getFirst("Content-Encoding"));
            bodies.add(gzip ? unzip(body) : new String(body, StandardCharsets.UTF_8));
            byte[] ok = "{\"status\":1}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, ok.length);
            exchange.getResponseBody().write(ok);
            exchange.close();
        });
        server.start();
        try {
            PostHogAnalyticsSender sender = (PostHogAnalyticsSender) config.analyticsSender(
                "phc_test", "http://localhost:" + server.getAddress().getPort());
            sender.send("850040857869472723", "post created", Map.of("post_id", "1"));
            sender.close();

            assertThat(String.join("\n", bodies))
                .contains("post created", "850040857869472723", "\"post_id\":\"1\"",
                    "\"$geoip_disable\":true");
        } finally {
            server.stop(0);
        }
    }

    private static String unzip(byte[] body) throws IOException {
        try (GZIPInputStream in = new GZIPInputStream(new ByteArrayInputStream(body))) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
