/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.infrastructure.config;

import com.qagent.domain.model.AgentMode;
import com.qagent.domain.model.AgentRole;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Verifie la lecture de la configuration qagent.* telle que Spring Boot la fait au demarrage. */
class QAgentPropertiesTest {

    private static QAgentProperties bind(Map<String, String> values) {
        return new Binder(new MapConfigurationPropertySource(values))
                .bindOrCreate("qagent", QAgentProperties.class);
    }

    @Test
    void should_bind_kebab_case_role_keys_and_fall_back_to_default_model() {
        QAgentProperties p = bind(Map.of(
                "qagent.ollama.default-model", "small:3b",
                "qagent.agents.unit-test-writer.temperature", "0.7",
                "qagent.agents.reviewer.model", "big:14b",
                "qagent.agents.reviewer.num-ctx", "4096",
                "qagent.agents.reviewer.max-tokens", "1000",
                "qagent.ollama.max-tokens", "2048"));

        QAgentProperties.Agent writer = p.agentFor(AgentRole.UNIT_TEST_WRITER);
        assertThat(writer.model()).isEqualTo("small:3b");
        assertThat(writer.temperature()).isEqualTo(0.7);
        assertThat(writer.numCtx()).isEqualTo(8192);
        assertThat(writer.maxTokens()).isEqualTo(2048);

        QAgentProperties.Agent reviewer = p.agentFor(AgentRole.REVIEWER);
        assertThat(reviewer.model()).isEqualTo("big:14b");
        assertThat(reviewer.numCtx()).isEqualTo(4096);
        assertThat(reviewer.maxTokens()).isEqualTo(1000);
    }

    @Test
    void should_use_defaults_when_nothing_is_configured() {
        QAgentProperties p = bind(Map.of());

        assertThat(p.defaultMode()).isEqualTo(AgentMode.MULTI);
        assertThat(p.ollama().baseUrl()).isEqualTo("http://localhost:11434");
        assertThat(p.ollama().maxRetries()).isEqualTo(2);
        assertThat(p.ollama().retryBackoffMillis()).isEqualTo(2000);
        assertThat(p.agentFor(AgentRole.ANALYZER).model()).isEqualTo("qwen2.5-coder:7b");
        assertThat(p.agentFor(AgentRole.ANALYZER).maxTokens()).isEqualTo(4096);
    }
}
