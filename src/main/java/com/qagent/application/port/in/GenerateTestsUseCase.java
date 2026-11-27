/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.application.port.in;

import com.qagent.domain.model.GenerationCommand;
import com.qagent.domain.model.GenerationReport;

public interface GenerateTestsUseCase {

    GenerationReport generate(GenerationCommand command);
}
