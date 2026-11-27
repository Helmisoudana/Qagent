/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.application.port.out;

import com.qagent.domain.model.AgentRole;

public interface LlmAgentPort {

    /** Envoie une conversation a l'agent correspondant au role et retourne sa reponse texte. */
    String chat(AgentRole role, String systemPrompt, String userPrompt);
}
