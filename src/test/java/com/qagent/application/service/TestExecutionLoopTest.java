/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.application.service;

import com.qagent.application.port.out.LlmAgentPort;
import com.qagent.application.port.out.TestCodeEditorPort;
import com.qagent.application.port.out.TestRepairPort;
import com.qagent.application.port.out.TestRunnerPort;
import com.qagent.application.support.TestCodeSanitizer;
import com.qagent.domain.exception.QAgentException;
import com.qagent.domain.model.AgentRole;
import com.qagent.domain.model.CompileError;
import com.qagent.domain.model.GeneratedTest;
import com.qagent.domain.model.RunOutcome;
import com.qagent.domain.model.SourceKind;
import com.qagent.domain.model.SourceUnit;
import com.qagent.domain.model.SuspectedBug;
import com.qagent.domain.model.TestFailure;
import com.qagent.domain.model.TestRunResult;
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
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TestExecutionLoopTest {

    private static final TestWorkspace WS = new TestWorkspace(Path.of("ws"), "abc");
    private static final SourceUnit SOURCE = new SourceUnit("src/main/java/com/x/Fees.java", "com.x", "Fees",
            "/** Fees are capped at 5.00. */ class Fees {}", SourceKind.OTHER, true);

    @Mock LlmAgentPort llm;
    @Mock TestRunnerPort runner;
    @Mock TestCodeEditorPort editor;
    @Mock TestRepairPort repairer;

    private TestExecutionLoop loop;
    private GeneratedTest initial;

    @BeforeEach
    void setUp() {
        loop = new TestExecutionLoop(llm, runner, editor, repairer, 3);
        // Comme en production : le code initial sort du nettoyeur (avec l'en-tete auteur).
        initial = GeneratedTest.of(SOURCE, TestType.UNIT, TestCodeSanitizer.clean("class FeesTest { v1 }"),
                List.of(AgentRole.GENERALIST));
    }

    private static TestRunResult passed() {
        return new TestRunResult(RunOutcome.PASSED, 3, List.of(), "", 10);
    }

    private static TestRunResult compileError(String message) {
        return new TestRunResult(RunOutcome.COMPILE_ERROR, 0, List.of(), message, 10);
    }

    private static TestRunResult failing(String... methods) {
        return new TestRunResult(RunOutcome.TESTS_FAILED, 3, List.of(methods), "expected 5.00 but was 10.00", 10);
    }

    private static String fixer(String verdict, String code) {
        return verdict + "\n```java\n" + code + "\n```";
    }

    @Test
    void should_pass_without_calling_the_fixer_when_test_passes_first_time() {
        when(runner.run(WS, initial)).thenReturn(passed());

        GeneratedTest result = loop.validate(WS, SOURCE, initial);

        assertThat(result.status()).isEqualTo(TestStatus.PASSED);
        assertThat(result.fixAttempts()).isZero();
        assertThat(result.agents()).containsExactly(AgentRole.GENERALIST);
        verify(llm, never()).chat(any(), anyString(), anyString());
    }

    private static TestRunResult failingWith(String method, String message) {
        return new TestRunResult(RunOutcome.TESTS_FAILED, 3, List.of(method), "- " + method + " : " + message, 10,
                List.of(), List.of(new TestFailure(method, message, "at FeesTest line 9: assertEquals(...)")));
    }

    @Test
    void should_report_suspected_bug_without_fixer_when_judge_blames_the_code() {
        TestRunResult b4 = failingWith("should_compute_example", "AssertionFailedError: expected: <6.00> but was: <0.00>");
        when(runner.run(eq(WS), any())).thenReturn(b4);
        when(editor.methodSource(anyString(), eq("should_compute_example"))).thenReturn(Optional.of("@Test void should_compute_example() {}"));
        when(llm.chat(eq(AgentRole.JUDGE), anyString(), anyString()))
                .thenReturn("CODE\nQUOTE: \"Fees are capped at 5.00.\"\nThe code does not apply the cap.");

        GeneratedTest result = loop.validate(WS, SOURCE, initial);

        assertThat(result.status()).isEqualTo(TestStatus.SUSPECTED_BUG);
        assertThat(result.suspectedBugs()).containsExactly(new SuspectedBug("should_compute_example",
                "\"Fees are capped at 5.00.\" - The code does not apply the cap."));
        assertThat(result.agents()).contains(AgentRole.JUDGE).doesNotContain(AgentRole.FIXER);
        verify(llm, never()).chat(eq(AgentRole.FIXER), anyString(), anyString());
        ArgumentCaptor<String> prompt = ArgumentCaptor.forClass(String.class);
        verify(llm).chat(eq(AgentRole.JUDGE), anyString(), prompt.capture());
        assertThat(prompt.getValue()).contains("expected: <6.00> but was: <0.00>").contains("should_compute_example() {}");
    }

    @Test
    void should_reject_a_code_verdict_whose_quote_is_not_in_the_specification() {
        TestRunResult wrong = failingWith("should_x", "AssertionFailedError: expected: <0> but was: <null>");
        when(runner.run(eq(WS), any())).thenReturn(wrong);
        when(llm.chat(eq(AgentRole.JUDGE), anyString(), anyString()))
                .thenReturn("CODE\nQUOTE: \"Fees must never be null.\"\nThe code returns null.");
        when(llm.chat(eq(AgentRole.FIXER), anyString(), anyString())).thenReturn("no code");

        GeneratedTest result = loop.validate(WS, SOURCE, initial);

        assertThat(result.status()).isEqualTo(TestStatus.FAILED);
        assertThat(result.suspectedBugs()).isEmpty();
        ArgumentCaptor<String> prompt = ArgumentCaptor.forClass(String.class);
        verify(llm).chat(eq(AgentRole.FIXER), anyString(), prompt.capture());
        assertThat(prompt.getValue()).contains("should_x: TEST_ERROR");
    }

    @Test
    void should_overrule_a_test_verdict_when_the_test_uses_an_example_quoted_by_the_specification() {
        SourceUnit iban = new SourceUnit("src/main/java/x/ValidateurIban.java", "x", "ValidateurIban", "class ValidateurIban {}",
                SourceKind.OTHER, true, "", "/** Exemples valides : FR76 3000 6000 0112 3456 7890 189, NO93 8601 1117 947. */");
        GeneratedTest ibanTest = GeneratedTest.of(iban, TestType.UNIT, TestCodeSanitizer.clean("class ValidateurIbanTest { v1 }"),
                List.of(AgentRole.GENERALIST));
        when(runner.run(eq(WS), any())).thenReturn(failingWith("estValide_validNorway",
                "AssertionFailedError: Expecting value to be true but was false"));
        when(editor.methodSource(anyString(), eq("estValide_validNorway"))).thenReturn(Optional.of(
                "@Test void estValide_validNorway() { assertThat(v.estValide(\"NO93 8601 1117 947\")).isTrue(); }"));
        when(llm.chat(eq(AgentRole.JUDGE), anyString(), anyString()))
                .thenReturn("TEST\nQUOTE: \"Longueur comprise entre 15 et 34\"\nNo Norwegian example in the specification.");

        GeneratedTest result = loop.validate(WS, iban, ibanTest);

        assertThat(result.status()).isEqualTo(TestStatus.SUSPECTED_BUG);
        assertThat(result.suspectedBugs()).singleElement().extracting(SuspectedBug::reason).asString()
                .contains("NO93 8601 1117 947");
        verify(llm, never()).chat(eq(AgentRole.FIXER), anyString(), anyString());
    }

    @Test
    void should_pass_judge_verdicts_to_the_fixer_and_ignore_a_contrary_fixer_verdict() {
        TestRunResult wrong = failingWith("should_x", "AssertionFailedError: expected: <0.10> but was: <1.00>");
        when(runner.run(eq(WS), any())).thenReturn(wrong, passed());
        when(llm.chat(eq(AgentRole.JUDGE), anyString(), anyString())).thenReturn("TEST - the minimum fee is 1.00");
        when(llm.chat(eq(AgentRole.FIXER), anyString(), anyString()))
                .thenReturn(fixer("VERDICT\n- should_x: BUG - contrary opinion", "class FeesTest { v2 }"));

        GeneratedTest result = loop.validate(WS, SOURCE, initial);

        assertThat(result.status()).isEqualTo(TestStatus.PASSED);
        ArgumentCaptor<String> prompt = ArgumentCaptor.forClass(String.class);
        verify(llm).chat(eq(AgentRole.FIXER), anyString(), prompt.capture());
        assertThat(prompt.getValue()).contains("should_x: TEST_ERROR - fix this test");
    }

    @Test
    void should_not_ask_the_judge_about_errors_that_come_from_the_test_itself() {
        TestRunResult conversion = failingWith("should_reject",
                "org.junit.jupiter.api.extension.ParameterResolutionException: No ParameterResolver registered");
        when(runner.run(eq(WS), any())).thenReturn(conversion, passed());
        when(llm.chat(eq(AgentRole.FIXER), anyString(), anyString())).thenReturn(fixer("", "class FeesTest { v2 }"));

        GeneratedTest result = loop.validate(WS, SOURCE, initial);

        assertThat(result.status()).isEqualTo(TestStatus.PASSED);
        verify(llm, never()).chat(eq(AgentRole.JUDGE), anyString(), anyString());
    }

    @Test
    void should_keep_the_full_test_for_review_when_failing_methods_are_removed() {
        TestRunResult wrong = failingWith("should_x", "AssertionFailedError: expected: <1> but was: <2>");
        when(runner.run(eq(WS), any())).thenReturn(wrong, passed());
        when(llm.chat(eq(AgentRole.FIXER), anyString(), anyString())).thenReturn("no code");
        when(editor.removeTestMethods(anyString(), eq(Set.of("should_x")))).thenReturn(Optional.of("class FeesTest { kept }"));

        GeneratedTest result = loop.validate(WS, SOURCE, initial);

        assertThat(result.status()).isEqualTo(TestStatus.PASSED);
        assertThat(result.content()).contains("kept");
        assertThat(result.reviewContent()).contains("v1");
        assertThat(result.removedTests()).containsExactly("should_x");
        assertThat(result.lastError()).contains("should_x").contains("expected: <1> but was: <2>");
    }

    @Test
    void should_normalize_the_test_before_running_it() {
        when(repairer.normalize(anyString(), eq(SOURCE))).thenReturn(Optional.of(
                new TestRepairPort.Repair("class FeesTest { normalized }", List.of("no @Mock on value type CompteType"))));
        when(runner.run(eq(WS), any())).thenReturn(passed());

        GeneratedTest result = loop.validate(WS, SOURCE, initial);

        assertThat(result.status()).isEqualTo(TestStatus.PASSED);
        assertThat(result.content()).contains("normalized");
        assertThat(result.autoRepairs()).containsExactly("no @Mock on value type CompteType");
        ArgumentCaptor<GeneratedTest> ran = ArgumentCaptor.forClass(GeneratedTest.class);
        verify(runner).run(eq(WS), ran.capture());
        assertThat(ran.getValue().content()).contains("normalized");
    }

    @Test
    void should_repair_compile_errors_without_llm_before_calling_the_fixer() {
        TestRunResult missingImport = new TestRunResult(RunOutcome.COMPILE_ERROR, 0, List.of(), "cannot find symbol", 10,
                List.of(new CompileError(3, "cannot find symbol", "class BigDecimal")));
        when(runner.run(eq(WS), any())).thenReturn(missingImport, passed());
        when(repairer.repair(anyString(), eq(missingImport.compileErrors()), eq(SOURCE)))
                .thenReturn(Optional.of(new TestRepairPort.Repair("import java.math.BigDecimal; class FeesTest { v1 }",
                        List.of("import java.math.BigDecimal"))));

        GeneratedTest result = loop.validate(WS, SOURCE, initial);

        assertThat(result.status()).isEqualTo(TestStatus.PASSED);
        assertThat(result.fixAttempts()).isZero();
        assertThat(result.autoRepairs()).containsExactly("import java.math.BigDecimal");
        assertThat(result.content()).startsWith("import java.math.BigDecimal;");
        verify(llm, never()).chat(any(), anyString(), anyString());
    }

    @Test
    void should_repair_again_each_version_written_by_the_fixer() {
        // Essai 19 : le FIXER perdait l'import ajoute a chaque tour ; apres 3 passes au total, la version
        // livree n'etait plus reparee et ne compilait pas.
        TestRunResult missingImport = new TestRunResult(RunOutcome.COMPILE_ERROR, 0, List.of(), "cannot find symbol", 10,
                List.of(new CompileError(3, "cannot find symbol", "class ExtendWith")));
        TestRunResult otherError = compileError("incompatible types");
        when(runner.run(eq(WS), any())).thenAnswer(inv -> {
            String code = inv.<GeneratedTest>getArgument(1).content();
            if (!code.contains("import ExtendWith")) {
                return missingImport;
            }
            return code.contains("v4") ? passed() : otherError;
        });
        when(repairer.repair(anyString(), eq(missingImport.compileErrors()), eq(SOURCE))).thenAnswer(inv ->
                Optional.of(new TestRepairPort.Repair("import ExtendWith; " + inv.<String>getArgument(0),
                        List.of("import ExtendWith"))));
        when(llm.chat(eq(AgentRole.FIXER), anyString(), anyString())).thenReturn(
                fixer("", "class FeesTest { v2 }"), fixer("", "class FeesTest { v3 }"), fixer("", "class FeesTest { v4 }"));

        GeneratedTest result = loop.validate(WS, SOURCE, initial);

        assertThat(result.status()).isEqualTo(TestStatus.PASSED);
        assertThat(result.content()).startsWith("import ExtendWith;").contains("v4");
        assertThat(result.fixAttempts()).isEqualTo(3);
    }

    @Test
    void should_call_the_fixer_when_auto_repair_does_not_apply() {
        when(runner.run(eq(WS), any())).thenReturn(compileError("incompatible types"), passed());
        when(llm.chat(eq(AgentRole.FIXER), anyString(), anyString())).thenReturn(fixer("", "class FeesTest { v2 }"));

        GeneratedTest result = loop.validate(WS, SOURCE, initial);

        assertThat(result.status()).isEqualTo(TestStatus.PASSED);
        assertThat(result.fixAttempts()).isEqualTo(1);
        assertThat(result.autoRepairs()).isEmpty();
    }

    @Test
    void should_send_compiler_errors_to_fixer_and_pass_after_fix() {
        when(runner.run(eq(WS), any())).thenReturn(compileError("Line 3: cannot find symbol CompteType"), passed());
        when(llm.chat(eq(AgentRole.FIXER), anyString(), anyString()))
                .thenReturn(fixer("", "import x.CompteType;\nclass FeesTest { v2 }"));

        GeneratedTest result = loop.validate(WS, SOURCE, initial);

        assertThat(result.status()).isEqualTo(TestStatus.PASSED);
        assertThat(result.fixAttempts()).isEqualTo(1);
        assertThat(result.content()).contains("v2");
        assertThat(result.agents()).containsExactly(AgentRole.GENERALIST, AgentRole.FIXER);
        ArgumentCaptor<String> prompt = ArgumentCaptor.forClass(String.class);
        verify(llm).chat(eq(AgentRole.FIXER), anyString(), prompt.capture());
        assertThat(prompt.getValue()).contains("does NOT compile").contains("cannot find symbol CompteType")
                .contains("Fees are capped at 5.00");
    }

    @Test
    void should_report_suspected_bug_when_fixer_keeps_an_assertion_that_matches_the_specification() {
        when(runner.run(eq(WS), any())).thenReturn(failing("should_cap_fees"), failing("should_cap_fees"));
        when(llm.chat(eq(AgentRole.FIXER), anyString(), anyString())).thenReturn(fixer(
                "VERDICT\n- should_cap_fees: BUG - fees are not capped at 5.00", "class FeesTest { v1 }"));

        GeneratedTest result = loop.validate(WS, SOURCE, initial);

        assertThat(result.status()).isEqualTo(TestStatus.SUSPECTED_BUG);
        assertThat(result.suspectedBugs()).containsExactly(new SuspectedBug("should_cap_fees", "fees are not capped at 5.00"));
        assertThat(result.lastError()).contains("expected 5.00");
        verify(runner, times(2)).run(eq(WS), any());
    }

    @Test
    void should_fix_wrong_tests_and_keep_bug_revealing_ones() {
        when(runner.run(eq(WS), any())).thenReturn(failing("should_cap_fees", "should_reject_null"),
                failing("should_cap_fees"));
        when(llm.chat(eq(AgentRole.FIXER), anyString(), anyString())).thenReturn(fixer("""
                VERDICT
                - should_cap_fees: BUG - not capped
                - should_reject_null: TEST_ERROR - "null" is not converted to null""", "class FeesTest { v2 }"));

        GeneratedTest result = loop.validate(WS, SOURCE, initial);

        assertThat(result.status()).isEqualTo(TestStatus.SUSPECTED_BUG);
        assertThat(result.suspectedBugs()).extracting(SuspectedBug::testMethod).containsExactly("should_cap_fees");
        assertThat(result.content()).contains("v2");
    }

    @Test
    void should_stop_with_compile_error_after_max_fix_attempts() {
        when(runner.run(eq(WS), any())).thenReturn(compileError("boom"));
        when(llm.chat(eq(AgentRole.FIXER), anyString(), anyString())).thenReturn(
                fixer("", "class FeesTest { try 1 }"), fixer("", "class FeesTest { try 2 }"),
                fixer("", "class FeesTest { try 3 }"));

        GeneratedTest result = loop.validate(WS, SOURCE, initial);

        assertThat(result.status()).isEqualTo(TestStatus.COMPILE_ERROR);
        assertThat(result.fixAttempts()).isEqualTo(3);
        assertThat(result.lastError()).isEqualTo("boom");
        verify(runner, times(4)).run(eq(WS), any());
    }

    @Test
    void should_be_failed_when_tests_still_fail_without_bug_verdict() {
        when(runner.run(eq(WS), any())).thenReturn(failing("should_x"));
        when(llm.chat(eq(AgentRole.FIXER), anyString(), anyString())).thenReturn(fixer(
                "VERDICT\n- should_x: TEST_ERROR - wrong expectation", "class FeesTest { v2 }"));

        GeneratedTest result = loop.validate(WS, SOURCE, initial);

        assertThat(result.status()).isEqualTo(TestStatus.FAILED);
        assertThat(result.suspectedBugs()).isEmpty();
    }

    @Test
    void should_drop_a_bug_verdict_when_fixer_later_says_test_error() {
        when(runner.run(eq(WS), any())).thenReturn(failing("should_x"), failing("should_x", "should_y"),
                failing("should_x"));
        when(llm.chat(eq(AgentRole.FIXER), anyString(), anyString())).thenReturn(
                fixer("VERDICT\n- should_x: BUG - first opinion", "class FeesTest { v2 }"),
                fixer("VERDICT\n- should_x: TEST_ERROR - actually wrong\n- should_y: TEST_ERROR - typo", "class FeesTest { v3 }"),
                fixer("", "class FeesTest { v4 }"));

        GeneratedTest result = loop.validate(WS, SOURCE, initial);

        assertThat(result.status()).isEqualTo(TestStatus.FAILED);
        assertThat(result.suspectedBugs()).isEmpty();
    }

    @Test
    void should_not_treat_no_executed_test_as_a_bug() {
        TestRunResult noTests = new TestRunResult(RunOutcome.TESTS_FAILED, 0, List.of(), "No test was executed", 10);
        when(runner.run(eq(WS), any())).thenReturn(noTests, passed());
        when(llm.chat(eq(AgentRole.FIXER), anyString(), anyString())).thenReturn(fixer("", "class FeesTest { @Test v2 }"));

        GeneratedTest result = loop.validate(WS, SOURCE, initial);

        assertThat(result.status()).isEqualTo(TestStatus.PASSED);
        assertThat(result.fixAttempts()).isEqualTo(1);
    }

    @Test
    void should_mark_not_run_without_fixing_when_tooling_fails() {
        when(runner.run(WS, initial)).thenReturn(new TestRunResult(RunOutcome.ERROR, 0, List.of(), "Timeout", 10));

        GeneratedTest result = loop.validate(WS, SOURCE, initial);

        assertThat(result.status()).isEqualTo(TestStatus.NOT_RUN);
        assertThat(result.lastError()).isEqualTo("Timeout");
        verify(llm, never()).chat(any(), anyString(), anyString());
    }

    @Test
    void should_give_up_with_current_status_when_fixer_is_unavailable() {
        when(runner.run(WS, initial)).thenReturn(compileError("boom"));
        when(llm.chat(eq(AgentRole.FIXER), anyString(), anyString())).thenThrow(new QAgentException("Ollama down"));

        GeneratedTest result = loop.validate(WS, SOURCE, initial);

        assertThat(result.status()).isEqualTo(TestStatus.COMPILE_ERROR);
        assertThat(result.fixAttempts()).isZero();
    }

    @Test
    void should_give_up_early_when_fixer_returns_the_same_code_for_a_compile_error() {
        when(runner.run(eq(WS), any())).thenReturn(compileError("boom"));
        when(llm.chat(eq(AgentRole.FIXER), anyString(), anyString())).thenReturn(fixer("", "class FeesTest { v1 }"));

        GeneratedTest result = loop.validate(WS, SOURCE, initial);

        assertThat(result.status()).isEqualTo(TestStatus.COMPILE_ERROR);
        assertThat(result.fixAttempts()).isEqualTo(1);
        verify(runner, times(1)).run(eq(WS), any());
    }

    @Test
    void should_give_up_early_when_fixer_answer_contains_no_class_for_a_compile_error() {
        when(runner.run(eq(WS), any())).thenReturn(compileError("boom"));
        when(llm.chat(eq(AgentRole.FIXER), anyString(), anyString())).thenReturn("Sorry, I cannot help.");

        GeneratedTest result = loop.validate(WS, SOURCE, initial);

        assertThat(result.status()).isEqualTo(TestStatus.COMPILE_ERROR);
        assertThat(result.content()).contains("v1");
        verify(runner, times(1)).run(eq(WS), any());
    }

    @Test
    void should_stop_calling_fixer_when_it_returns_no_new_code_for_failing_tests() {
        when(runner.run(eq(WS), any())).thenReturn(failing("should_x"));
        when(llm.chat(eq(AgentRole.FIXER), anyString(), anyString())).thenReturn("Sorry, I cannot help.");

        GeneratedTest result = loop.validate(WS, SOURCE, initial);

        assertThat(result.status()).isEqualTo(TestStatus.FAILED);
        assertThat(result.fixAttempts()).isEqualTo(1);
        verify(runner, times(1)).run(eq(WS), any());
    }

    @Test
    void should_remove_wrong_test_methods_and_deliver_the_rest_when_fixes_are_exhausted() {
        when(runner.run(eq(WS), any())).thenReturn(failing("should_x"), failing("should_x"), failing("should_x"),
                failing("should_x"), passed());
        when(llm.chat(eq(AgentRole.FIXER), anyString(), anyString())).thenReturn(
                fixer("", "class FeesTest { a }"), fixer("", "class FeesTest { b }"), fixer("", "class FeesTest { c }"));
        when(editor.removeTestMethods(anyString(), eq(Set.of("should_x")))).thenReturn(Optional.of("class FeesTest { pruned }"));

        GeneratedTest result = loop.validate(WS, SOURCE, initial);

        assertThat(result.status()).isEqualTo(TestStatus.PASSED);
        assertThat(result.removedTests()).containsExactly("should_x");
        assertThat(result.content()).contains("pruned");
        assertThat(result.fixAttempts()).isEqualTo(3);
    }

    @Test
    void should_never_remove_bug_revealing_tests_when_pruning() {
        when(runner.run(eq(WS), any())).thenReturn(failing("should_cap", "should_x"), failing("should_cap", "should_x"),
                failing("should_cap"));
        when(llm.chat(eq(AgentRole.FIXER), anyString(), anyString())).thenReturn(
                fixer("VERDICT\n- should_cap: BUG - not capped\n- should_x: TEST_ERROR - wrong", "class FeesTest { v2 }"),
                fixer("", "class FeesTest { v2 }"));
        when(editor.removeTestMethods(anyString(), eq(Set.of("should_x")))).thenReturn(Optional.of("class FeesTest { pruned }"));

        GeneratedTest result = loop.validate(WS, SOURCE, initial);

        assertThat(result.status()).isEqualTo(TestStatus.SUSPECTED_BUG);
        assertThat(result.suspectedBugs()).extracting(SuspectedBug::testMethod).containsExactly("should_cap");
        assertThat(result.removedTests()).containsExactly("should_x");
        verify(editor).removeTestMethods(anyString(), eq(Set.of("should_x")));
    }

    @Test
    void should_keep_original_code_and_fail_when_pruned_test_still_fails() {
        when(runner.run(eq(WS), any())).thenReturn(failing("should_x"), failing("should_y"));
        when(llm.chat(eq(AgentRole.FIXER), anyString(), anyString())).thenReturn("no code");
        when(editor.removeTestMethods(anyString(), eq(Set.of("should_x")))).thenReturn(Optional.of("class FeesTest { pruned }"));

        GeneratedTest result = loop.validate(WS, SOURCE, initial);

        assertThat(result.status()).isEqualTo(TestStatus.FAILED);
        assertThat(result.content()).contains("v1");
        assertThat(result.removedTests()).isEmpty();
    }
}
