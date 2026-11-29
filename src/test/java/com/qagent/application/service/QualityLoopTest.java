/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.application.service;

import com.qagent.application.port.out.LlmAgentPort;
import com.qagent.application.port.out.QualityAnalyzerPort;
import com.qagent.application.support.TestCodeSanitizer;
import com.qagent.domain.exception.QAgentException;
import com.qagent.domain.model.AgentRole;
import com.qagent.domain.model.CoverageResult;
import com.qagent.domain.model.GeneratedTest;
import com.qagent.domain.model.MutationResult;
import com.qagent.domain.model.SourceKind;
import com.qagent.domain.model.SourceUnit;
import com.qagent.domain.model.SurvivingMutant;
import com.qagent.domain.model.TestStatus;
import com.qagent.domain.model.TestType;
import com.qagent.domain.model.TestWorkspace;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class QualityLoopTest {

    private static final TestWorkspace WS = new TestWorkspace(Path.of("ws"), "abc");
    private static final SourceUnit SOURCE = new SourceUnit("src/main/java/x/Fees.java", "x", "Fees",
            "class Fees {\n  int fee(int a) {\n    return a > 500 ? 5 : a / 100;\n  }\n}", SourceKind.OTHER, true);
    private static final CoverageResult COVERAGE = new CoverageResult(3, 4, 1, 2);
    private static final SurvivingMutant BOUNDARY = new SurvivingMutant("fee", 3, "org.pitest.ConditionalsBoundaryMutator",
            "changed conditional boundary", "SURVIVED");
    private static final MutationResult HALF = new MutationResult(2, 4, List.of(BOUNDARY,
            new SurvivingMutant("fee", 3, "org.pitest.MathMutator", "Replaced integer division with multiplication", "SURVIVED")));
    private static final MutationResult BETTER = new MutationResult(3, 4, List.of(BOUNDARY));

    @Mock LlmAgentPort llm;
    @Mock QualityAnalyzerPort analyzer;
    @Mock TestExecutionLoop executionLoop;

    private GeneratedTest passed;

    @BeforeEach
    void setUp() {
        passed = GeneratedTest.of(SOURCE, TestType.UNIT, TestCodeSanitizer.clean("class FeesTest { v1 }"),
                List.of(AgentRole.GENERALIST)).withExecution(TestStatus.PASSED, 0, List.of(), "", List.of(AgentRole.GENERALIST));
    }

    private QualityLoop loop(boolean enabled, boolean mutation, int rounds) {
        return new QualityLoop(llm, analyzer, executionLoop, enabled, mutation, rounds);
    }

    @Test
    void should_do_nothing_when_disabled() {
        GeneratedTest result = loop(false, true, 1).measureAndImprove(WS, SOURCE, passed);

        assertThat(result).isSameAs(passed);
        verifyNoInteractions(analyzer, llm);
    }

    @Test
    void should_not_measure_tests_that_do_not_pass() {
        GeneratedTest bug = passed.withExecution(TestStatus.SUSPECTED_BUG, 0, List.of(), "x", List.of());

        GeneratedTest result = loop(true, true, 1).measureAndImprove(WS, SOURCE, bug);

        assertThat(result.quality().measured()).isFalse();
        assertThat(result.quality().note()).contains("SUSPECTED_BUG");
        verifyNoInteractions(analyzer);
    }

    @Test
    void should_measure_coverage_only_when_mutation_is_disabled() {
        when(analyzer.coverage(WS, passed, SOURCE)).thenReturn(COVERAGE);

        GeneratedTest result = loop(true, false, 1).measureAndImprove(WS, SOURCE, passed);

        assertThat(result.quality().measured()).isTrue();
        assertThat(result.quality().coverage()).isEqualTo(COVERAGE);
        verify(analyzer, never()).mutation(any(), any(), any());
    }

    @Test
    void should_keep_a_new_version_that_kills_more_mutants() {
        when(analyzer.coverage(eq(WS), any(), eq(SOURCE))).thenReturn(COVERAGE, new CoverageResult(4, 4, 2, 2));
        when(analyzer.mutation(eq(WS), any(), eq(SOURCE))).thenReturn(HALF, BETTER);
        when(llm.chat(eq(AgentRole.UNIT_TEST_WRITER), anyString(), anyString()))
                .thenReturn("```java\nclass FeesTest { v1; boundary }\n```");
        when(executionLoop.validate(eq(WS), eq(SOURCE), any())).thenAnswer(inv -> inv.<GeneratedTest>getArgument(2)
                .withExecution(TestStatus.PASSED, 0, List.of(), "", List.of(AgentRole.GENERALIST)));

        GeneratedTest result = loop(true, true, 1).measureAndImprove(WS, SOURCE, passed);

        assertThat(result.content()).contains("boundary");
        assertThat(result.quality().mutation()).isEqualTo(BETTER);
        assertThat(result.quality().initialMutation()).isEqualTo(HALF);
        assertThat(result.quality().rounds()).isEqualTo(1);
        assertThat(result.quality().coverage().linesCovered()).isEqualTo(4);
        ArgumentCaptor<String> prompt = ArgumentCaptor.forClass(String.class);
        verify(llm).chat(eq(AgentRole.UNIT_TEST_WRITER), anyString(), prompt.capture());
        assertThat(prompt.getValue()).contains("line 3 in fee(): changed conditional boundary")
                .contains("code: return a > 500 ? 5 : a / 100;");
    }

    @Test
    void should_keep_the_original_when_the_new_version_does_not_kill_more_mutants() {
        when(analyzer.coverage(WS, passed, SOURCE)).thenReturn(COVERAGE);
        when(analyzer.mutation(eq(WS), any(), eq(SOURCE))).thenReturn(HALF, HALF);
        when(llm.chat(eq(AgentRole.UNIT_TEST_WRITER), anyString(), anyString())).thenReturn("```java\nclass FeesTest { v2 }\n```");
        when(executionLoop.validate(eq(WS), eq(SOURCE), any())).thenAnswer(inv -> inv.<GeneratedTest>getArgument(2)
                .withExecution(TestStatus.PASSED, 0, List.of(), "", List.of()));

        GeneratedTest result = loop(true, true, 1).measureAndImprove(WS, SOURCE, passed);

        assertThat(result.content()).contains("v1");
        assertThat(result.quality().rounds()).isZero();
        assertThat(result.quality().mutation()).isEqualTo(HALF);
    }

    @Test
    void should_keep_the_original_when_the_new_version_fails() {
        when(analyzer.coverage(WS, passed, SOURCE)).thenReturn(COVERAGE);
        when(analyzer.mutation(WS, passed, SOURCE)).thenReturn(HALF);
        when(llm.chat(eq(AgentRole.UNIT_TEST_WRITER), anyString(), anyString())).thenReturn("```java\nclass FeesTest { v2 }\n```");
        when(executionLoop.validate(eq(WS), eq(SOURCE), any())).thenAnswer(inv -> inv.<GeneratedTest>getArgument(2)
                .withExecution(TestStatus.COMPILE_ERROR, 3, List.of(), "boom", List.of()));

        GeneratedTest result = loop(true, true, 1).measureAndImprove(WS, SOURCE, passed);

        assertThat(result.content()).contains("v1");
        assertThat(result.status()).isEqualTo(TestStatus.PASSED);
        assertThat(result.quality().mutation()).isEqualTo(HALF);
    }

    @Test
    void should_not_call_the_writer_when_every_mutant_is_killed() {
        when(analyzer.coverage(WS, passed, SOURCE)).thenReturn(COVERAGE);
        when(analyzer.mutation(WS, passed, SOURCE)).thenReturn(new MutationResult(4, 4, List.of()));

        GeneratedTest result = loop(true, true, 2).measureAndImprove(WS, SOURCE, passed);

        assertThat(result.quality().mutation().score()).isEqualTo(100.0);
        verifyNoInteractions(llm);
    }

    @Test
    void should_report_why_quality_was_not_measured() {
        when(analyzer.coverage(WS, passed, SOURCE)).thenThrow(new QAgentException("JaCoCo report not produced"));

        GeneratedTest result = loop(true, true, 1).measureAndImprove(WS, SOURCE, passed);

        assertThat(result.quality().measured()).isFalse();
        assertThat(result.quality().note()).contains("JaCoCo report not produced");
        assertThat(result.status()).isEqualTo(TestStatus.PASSED);
    }
}
