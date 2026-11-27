/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.application.service.strategy;

import com.qagent.domain.model.AgentMode;
import com.qagent.domain.model.GeneratedTest;
import com.qagent.domain.model.SourceUnit;
import com.qagent.domain.model.TestType;

import java.util.List;
import java.util.Set;

public interface TestGenerationStrategy {

    AgentMode mode();

    List<GeneratedTest> generate(SourceUnit source, Set<TestType> types, String changeContext);
}
