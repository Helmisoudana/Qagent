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

/** Pipeline multi-agents : ANALYZER -> (UNIT|INTEGRATION)_TEST_WRITER -> REVIEWER. */
public class MultiAgentStrategy implements TestGenerationStrategy {

    private final LlmAgentPort llm;

    public MultiAgentStrategy(LlmAgentPort llm) {
        this.llm = llm;
    }

    @Override
    public AgentMode mode() {
        return AgentMode.MULTI;
    }

    @Override
    public List<GeneratedTest> generate(SourceUnit source, Set<TestType> types, String changeContext) {
        String analysis = llm.chat(
                AgentRole.ANALYZER,
                PromptCatalog.systemPrompt(AgentRole.ANALYZER),
                PromptCatalog.analysisPrompt(source, changeContext));

        List<GeneratedTest> result = new ArrayList<>();
        for (TestType type : types) {
            AgentRole writer = type == TestType.UNIT ? AgentRole.UNIT_TEST_WRITER : AgentRole.INTEGRATION_TEST_WRITER;

            String draftRaw = llm.chat(
                    writer,
                    PromptCatalog.systemPrompt(writer),
                    PromptCatalog.testPrompt(source, type, analysis, changeContext));
            String draft = TestCodeSanitizer.clean(draftRaw);

            String reviewedRaw = llm.chat(
                    AgentRole.REVIEWER,
                    PromptCatalog.systemPrompt(AgentRole.REVIEWER),
                    PromptCatalog.reviewPrompt(source, type, draft));
            String finalCode = reviewedRaw == null || reviewedRaw.isBlank() ? draft : TestCodeSanitizer.clean(reviewedRaw);

            result.add(GeneratedTest.of(source, type, finalCode,
                    List.of(AgentRole.ANALYZER, writer, AgentRole.REVIEWER)));
        }
        return result;
    }
}
