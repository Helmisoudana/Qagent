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
    void should_localize_a_bug_when_the_surviving_mutant_follows_the_specification() {
        SourceUnit iban = new SourceUnit("src/main/java/x/ValidateurIban.java", "x", "ValidateurIban",
                "class ValidateurIban {\n  boolean estValide(String s) {\n    if (s.length() <= 15) {\n      return false;\n    }\n  }\n}",
                SourceKind.OTHER, true, "", "/** Longueur comprise entre 15 (Norvege) et 34 caracteres inclus. */");
        SurvivingMutant boundary = new SurvivingMutant("estValide", 3, "org.pitest.ConditionalsBoundaryMutator",
                "changed conditional boundary", "SURVIVED");
        SurvivingMutant notCovered = new SurvivingMutant("estValide", 4, "org.pitest.BooleanFalseReturnValsMutator",
                "replaced boolean return with true", "NO_COVERAGE");
        GeneratedTest ibanTest = GeneratedTest.of(iban, TestType.UNIT, "class ValidateurIbanTest {}", List.of())
                .withExecution(TestStatus.PASSED, 0, List.of(), "", List.of());
        when(analyzer.coverage(WS, ibanTest, iban)).thenReturn(COVERAGE);
        when(analyzer.mutation(WS, ibanTest, iban)).thenReturn(new MutationResult(3, 5, List.of(boundary, notCovered)));
        when(llm.chat(eq(AgentRole.UNIT_TEST_WRITER), anyString(), anyString())).thenReturn("no code");
        when(llm.chat(eq(AgentRole.LOCALIZER), anyString(), anyString())).thenReturn(
                "MUTANT\nQUOTE: \"Longueur comprise entre 15 (Norvege) et 34 caracteres inclus.\"\n15 must be accepted.");

        GeneratedTest result = new QualityLoop(llm, analyzer, executionLoop, true, true, 1, 5)
                .measureAndImprove(WS, iban, ibanTest);

        assertThat(result.quality().bugLocations()).singleElement().satisfies(b -> {
            assertThat(b.line()).isEqualTo(3);
            assertThat(b.original()).isEqualTo("if (s.length() <= 15) {");
            assertThat(b.suggested()).isEqualTo("if (s.length() < 15) {");
            assertThat(b.quote()).contains("15 (Norvege)");
        });
        ArgumentCaptor<String> prompt = ArgumentCaptor.forClass(String.class);
        verify(llm).chat(eq(AgentRole.LOCALIZER), anyString(), prompt.capture());
        assertThat(prompt.getValue()).contains(">> 3:").contains("if (s.length() < 15) {");
    }

    @Test
    void should_reject_every_change_of_a_line_when_the_localizer_approves_contradictory_changes() {
        // Cas reel de l'essai 17 : MUTANT approuve pour "< 0" et pour "> 0" sur la meme ligne.
        SourceUnit interets = new SourceUnit("src/main/java/x/CalculateurInterets.java", "x", "CalculateurInterets",
                "class CalculateurInterets {\n  BigDecimal interets(BigDecimal solde) {\n    if (solde == null || solde.signum() <= 0) {\n      return ZERO;\n    }\n  }\n}",
                SourceKind.OTHER, true, "", "/** Un solde nul ou negatif ne rapporte rien : resultat 0.00. */");
        SurvivingMutant boundary = new SurvivingMutant("interets", 3, "org.pitest.ConditionalsBoundaryMutator",
                "changed conditional boundary", "SURVIVED");
        SurvivingMutant negated = new SurvivingMutant("interets", 3, "org.pitest.NegateConditionalsMutator",
                "negated conditional", "SURVIVED");
        GeneratedTest test = GeneratedTest.of(interets, TestType.UNIT, "class CalculateurInteretsTest {}", List.of())
                .withExecution(TestStatus.PASSED, 0, List.of(), "", List.of());
        when(analyzer.coverage(WS, test, interets)).thenReturn(COVERAGE);
        when(analyzer.mutation(WS, test, interets)).thenReturn(new MutationResult(1, 3, List.of(boundary, negated)));
        when(llm.chat(eq(AgentRole.LOCALIZER), anyString(), anyString())).thenReturn(
                "MUTANT\nQUOTE: \"Un solde nul ou negatif ne rapporte rien : resultat 0.00.\"\nbecause.");

        GeneratedTest result = new QualityLoop(llm, analyzer, executionLoop, true, true, 0, 5)
                .measureAndImprove(WS, interets, test);

        assertThat(result.quality().bugLocations()).isEmpty();
    }

    @Test
    void should_reject_a_localization_whose_quote_is_invented() {
        SourceUnit fees = new SourceUnit("src/main/java/x/Fees.java", "x", "Fees",
                "class Fees {\n  int fee(int a) {\n    return a / 100;\n  }\n}", SourceKind.OTHER, true, "",
                "/** Fees are 1 % of the amount. */");
        SurvivingMutant math = new SurvivingMutant("fee", 3, "org.pitest.MathMutator",
                "Replaced integer division with multiplication", "SURVIVED");
        GeneratedTest feesTest = GeneratedTest.of(fees, TestType.UNIT, "class FeesTest {}", List.of())
                .withExecution(TestStatus.PASSED, 0, List.of(), "", List.of());
        when(analyzer.coverage(WS, feesTest, fees)).thenReturn(COVERAGE);
        when(analyzer.mutation(WS, feesTest, fees)).thenReturn(new MutationResult(1, 2, List.of(math)));
        when(llm.chat(eq(AgentRole.LOCALIZER), anyString(), anyString()))
                .thenReturn("MUTANT\nQUOTE: \"Fees are multiplied by one hundred.\"\nbecause.");

        GeneratedTest result = new QualityLoop(llm, analyzer, executionLoop, true, true, 0, 5)
                .measureAndImprove(WS, fees, feesTest);

        assertThat(result.quality().bugLocations()).isEmpty();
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
