/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.infrastructure.adapter.out.ollama;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;
import java.util.Map;

final class OllamaDtos {

    private OllamaDtos() {
    }

    record Message(String role, String content) {
    }

    record ChatRequest(String model, List<Message> messages, boolean stream, Map<String, Object> options) {
    }

    /** done_reason vaut "length" quand la reponse a ete coupee par num_predict. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    record ChatResponse(Message message, @JsonProperty("done_reason") String doneReason) {
    }
}
