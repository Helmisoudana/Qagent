/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.infrastructure.config;

import com.qagent.application.port.in.GenerateTestsUseCase;
import com.qagent.application.port.out.GitHistoryPort;
import com.qagent.application.port.out.LlmAgentPort;
import com.qagent.application.port.out.SourceCodeReaderPort;
import com.qagent.application.port.out.TestCodeEditorPort;
import com.qagent.application.port.out.QualityAnalyzerPort;
import com.qagent.application.port.out.TestOutputPort;
import com.qagent.application.port.out.TestRepairPort;
import com.qagent.application.port.out.TestRunnerPort;
import com.qagent.application.service.QualityLoop;
import com.qagent.application.service.TestExecutionLoop;
import com.qagent.application.service.TestGenerationService;
import com.qagent.application.service.strategy.MultiAgentStrategy;
import com.qagent.application.service.strategy.SingleAgentStrategy;
import com.qagent.application.service.strategy.TestGenerationStrategy;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/** Seul endroit qui relie Spring a la couche application (qui reste du Java pur). */
@Configuration
@EnableConfigurationProperties(QAgentProperties.class)
public class BeanConfig {

    @Bean
    public TestGenerationStrategy singleAgentStrategy(LlmAgentPort llm) {
        return new SingleAgentStrategy(llm);
    }

    @Bean
    public TestGenerationStrategy multiAgentStrategy(LlmAgentPort llm) {
        return new MultiAgentStrategy(llm);
    }

    @Bean
    public TestExecutionLoop testExecutionLoop(LlmAgentPort llm, TestRunnerPort runner, TestCodeEditorPort editor,
                                               TestRepairPort repairer, QAgentProperties properties) {
        return new TestExecutionLoop(llm, runner, editor, repairer, properties.execution().maxFixAttempts());
    }

    @Bean
    public QualityLoop qualityLoop(LlmAgentPort llm, QualityAnalyzerPort analyzer, TestExecutionLoop executionLoop,
                                   TestCodeEditorPort editor, TestRunnerPort runner,
                                   QAgentProperties properties) {
        QAgentProperties.Quality quality = properties.quality();
        return new QualityLoop(llm, analyzer, executionLoop, quality.enabled(), quality.mutationEnabled(),
                quality.maxMutationRounds(), quality.maxLocalizedMutants(), editor, runner);
    }

    @Bean
    public GenerateTestsUseCase generateTestsUseCase(GitHistoryPort gitHistory,
                                                     SourceCodeReaderPort sourceReader,
                                                     TestOutputPort output,
                                                     List<TestGenerationStrategy> strategies,
                                                     TestRunnerPort runner,
                                                     TestExecutionLoop executionLoop,
                                                     QualityLoop qualityLoop) {
        return new TestGenerationService(gitHistory, sourceReader, output, strategies, runner, executionLoop,
                qualityLoop);
    }
}
