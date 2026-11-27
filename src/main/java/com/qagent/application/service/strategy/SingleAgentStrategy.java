/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.application.service.strategy;

import com.qagent.application.port.out.LlmAgentPort;
import com.qagent.application.prompt.PromptCatalog;
import com.qagent.application.support.TestCodeSanitizer;
import com.qagent.domain.model.AgentMode;
import com.qagent.domain.model.AgentRole;
import com.qagent.domain.model.GeneratedTest;
import com.qagent.domain.model.SourceUnit;
import com.qagent.domain.model.TestType;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Un seul agent generaliste produit directement chaque test. */
public class SingleAgentStrategy implements TestGenerationStrategy {

    private final LlmAgentPort llm;

    public SingleAgentStrategy(LlmAgentPort llm) {
        this.llm = llm;
    }

    @Override
    public AgentMode mode() {
        return AgentMode.SINGLE;
    }

    @Override
    public List<GeneratedTest> generate(SourceUnit source, Set<TestType> types, String changeContext) {
        List<GeneratedTest> result = new ArrayList<>();
        for (TestType type : types) {
            String raw = llm.chat(
                    AgentRole.GENERALIST,
                    PromptCatalog.systemPrompt(AgentRole.GENERALIST),
                    PromptCatalog.testPrompt(source, type, null, changeContext));
            result.add(GeneratedTest.of(source, type, TestCodeSanitizer.clean(raw), List.of(AgentRole.GENERALIST)));
        }
        return result;
    }
}
