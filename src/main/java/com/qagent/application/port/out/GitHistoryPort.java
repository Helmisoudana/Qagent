/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.application.port.out;

import com.qagent.domain.model.CommitInfo;
import com.qagent.domain.model.GenerationCommand;

import java.util.List;

public interface GitHistoryPort {

    /** Retourne les commits du plus recent au plus ancien, avec les fichiers modifies. */
    List<CommitInfo> readHistory(GenerationCommand command);
}
