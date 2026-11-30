/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.infrastructure.adapter.out.ollama;

import com.qagent.domain.exception.QAgentException;
import com.qagent.domain.model.AgentMode;
import com.qagent.domain.model.AgentRole;
import com.qagent.infrastructure.config.QAgentProperties;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Adaptateur Ollama contre un faux serveur HTTP local qui rejoue des reponses programmees. */
class OllamaAgentAdapterIT {

    private HttpServer server;
    private final Deque<int[]> statuses = new ArrayDeque<>();
    private final Deque<String> bodies = new ArrayDeque<>();
    private final AtomicInteger calls = new AtomicInteger();
    private volatile String lastRequest = "";
    private OllamaAgentAdapter adapter;

    @BeforeEach
    void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/chat", exchange -> {
            calls.incrementAndGet();
            lastRequest = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            int status = statuses.isEmpty() ? 500 : statuses.poll()[0];
            byte[] body = (bodies.isEmpty() ? "{}" : bodies.poll()).getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();

        String url = "http://127.0.0.1:" + server.getAddress().getPort();
        QAgentProperties properties = new QAgentProperties(AgentMode.SINGLE,
                new QAgentProperties.Ollama(url, "test-model", 5, 2, 1, 4096),
                new QAgentProperties.Output("./qagent-output"),
                new QAgentProperties.Execution(false, 0, 60, null, null),
                new QAgentProperties.Quality(false, false, 0, 0, 600, "0.8.12", "1.17.0", "1.2.1"), Map.of(), null, null);
        adapter = new OllamaAgentAdapter(properties, RestClient.builder());
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private void respond(int status, String body) {
        statuses.add(new int[]{status});
        bodies.add(body);
    }

    private static String message(String content) {
        return "{\"message\":{\"role\":\"assistant\",\"content\":\"" + content + "\"}}";
    }

    @Test
    void should_return_content_when_ollama_answers() {
        respond(200, message("hello"));

        assertThat(adapter.chat(AgentRole.GENERALIST, "sys", "user")).isEqualTo("hello");
        assertThat(calls).hasValue(1);
    }

    @Test
    void should_send_model_and_generation_limits_to_ollama() {
        respond(200, message("ok"));

        adapter.chat(AgentRole.GENERALIST, "sys", "user");

        assertThat(lastRequest)
                .contains("\"model\":\"test-model\"")
                .contains("\"stream\":false")
                .contains("\"num_predict\":4096")
                .contains("\"num_ctx\":8192");
    }

    @Test
    void should_return_content_even_when_truncated_by_max_tokens() {
        respond(200, "{\"message\":{\"role\":\"assistant\",\"content\":\"class A {\"},\"done_reason\":\"length\"}");

        assertThat(adapter.chat(AgentRole.FIXER, "sys", "user")).isEqualTo("class A {");
        assertThat(calls).hasValue(1);
    }

    @Test
    void should_retry_when_response_is_empty() {
        respond(200, message(""));
        respond(200, message("second try"));

        assertThat(adapter.chat(AgentRole.GENERALIST, "sys", "user")).isEqualTo("second try");
        assertThat(calls).hasValue(2);
    }

    @Test
    void should_retry_on_server_error_then_give_up_after_max_retries() {
        respond(500, "{}");
        respond(500, "{}");
        respond(500, "{}");

        assertThatThrownBy(() -> adapter.chat(AgentRole.ANALYZER, "sys", "user"))
                .isInstanceOf(QAgentException.class)
                .hasMessageContaining("after 3 attempts");
        assertThat(calls).hasValue(3);
    }

    @Test
    void should_fail_fast_with_hint_when_model_is_not_installed() {
        respond(404, "{\"error\":\"model 'test-model' not found\"}");

        assertThatThrownBy(() -> adapter.chat(AgentRole.REVIEWER, "sys", "user"))
                .isInstanceOf(QAgentException.class)
                .hasMessageContaining("ollama pull test-model");
        assertThat(calls).hasValue(1);
    }
}
