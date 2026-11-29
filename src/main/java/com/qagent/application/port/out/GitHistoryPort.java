/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.application.port.out;

import com.qagent.domain.model.GenerationCommand;
import com.qagent.domain.model.GitHistory;

public interface GitHistoryPort {

    /** Resout le ref, retourne la racine du depot et les commits du plus recent au plus ancien. */
    GitHistory readHistory(GenerationCommand command);
}
