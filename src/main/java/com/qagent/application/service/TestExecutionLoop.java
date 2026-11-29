/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.application.service;

import com.qagent.application.port.out.LlmAgentPort;
import com.qagent.application.port.out.TestCodeEditorPort;
import com.qagent.application.port.out.TestRepairPort;
import com.qagent.application.port.out.TestRunnerPort;
import com.qagent.application.prompt.PromptCatalog;
import com.qagent.application.support.FixerVerdicts;
import com.qagent.application.support.TestCodeSanitizer;
import com.qagent.domain.model.AgentRole;
import com.qagent.domain.model.GeneratedTest;
import com.qagent.domain.model.RunOutcome;
import com.qagent.domain.model.SourceUnit;
import com.qagent.domain.model.SuspectedBug;
import com.qagent.domain.model.TestRunResult;
import com.qagent.domain.model.TestStatus;
import com.qagent.domain.model.TestWorkspace;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Boucle executer -> corriger d'un test genere.
 *
 * <ol>
 *   <li>Le test est compile et execute dans la copie isolee du projet.</li>
 *   <li>S'il passe : PASSED.</li>
 *   <li>Erreur de compilation : d'abord des reparations sans IA (imports, constantes), sans compter de tentative.</li>
 *   <li>Sinon le FIXER recoit les erreurs reelles et renvoie un test corrige, plus un verdict par test en echec :
 *       BUG (le code viole sa specification) ou TEST_ERROR (le test est faux).</li>
 *   <li>Si tous les tests encore en echec sont des BUG : SUSPECTED_BUG (l'assertion est conservee).</li>
 *   <li>Apres maxFixAttempts corrections, ou si le FIXER ne change plus rien : les methodes encore fausses
 *       (hors BUG) sont retirees automatiquement et le reste est re-execute pour ne pas perdre les bons tests.
 *       Si cela ne suffit pas : COMPILE_ERROR ou FAILED.</li>
 * </ol>
 */
public class TestExecutionLoop {

    private static final Logger log = LoggerFactory.getLogger(TestExecutionLoop.class);
    private static final int MAX_REPAIR_PASSES = 3;

    private final LlmAgentPort llm;
    private final TestRunnerPort runner;
    private final TestCodeEditorPort editor;
    private final TestRepairPort repairer;
    private final int maxFixAttempts;

    public TestExecutionLoop(LlmAgentPort llm, TestRunnerPort runner, TestCodeEditorPort editor,
                             TestRepairPort repairer, int maxFixAttempts) {
        this.llm = llm;
        this.runner = runner;
        this.editor = editor;
        this.repairer = repairer;
        this.maxFixAttempts = Math.max(0, maxFixAttempts);
    }

    public GeneratedTest validate(TestWorkspace workspace, SourceUnit source, GeneratedTest initial) {
        GeneratedTest test = initial;
        List<AgentRole> agents = new ArrayList<>(initial.agents());
        Map<String, SuspectedBug> bugs = new LinkedHashMap<>();
        int fixes = 0;
        int repairPasses = 0;

        while (true) {
            TestRunResult result = run(workspace, test, fixes + 1);

            if (result.outcome() == RunOutcome.PASSED) {
                return test.withExecution(TestStatus.PASSED, fixes, List.of(), "", agents);
            }
            if (result.outcome() == RunOutcome.ERROR) {
                return test.withExecution(TestStatus.NOT_RUN, fixes, List.of(), result.feedback(), agents);
            }
            if (result.outcome() == RunOutcome.COMPILE_ERROR && repairPasses < MAX_REPAIR_PASSES) {
                Optional<GeneratedTest> repaired = autoRepair(test, result, source);
                if (repaired.isPresent()) {
                    repairPasses++;
                    test = repaired.get();
                    continue;
                }
            }
            if (allFailuresAreBugs(result, bugs)) {
                return test.withExecution(TestStatus.SUSPECTED_BUG, fixes, bugsAmong(bugs, result), result.feedback(), agents);
            }
            if (fixes >= maxFixAttempts) {
                return finish(workspace, test, result, fixes, bugs, agents);
            }

            String response;
            try {
                response = llm.chat(AgentRole.FIXER, PromptCatalog.systemPrompt(AgentRole.FIXER),
                        PromptCatalog.fixPrompt(source, test, result, fixes + 1, maxFixAttempts));
            } catch (RuntimeException e) {
                log.warn("FIXER unavailable for {}: {}", test.testClassName(), e.getMessage());
                return finish(workspace, test, result, fixes, bugs, agents);
            }
            fixes++;
            if (!agents.contains(AgentRole.FIXER)) {
                agents.add(AgentRole.FIXER);
            }
            if (result.outcome() == RunOutcome.TESTS_FAILED) {
                applyVerdicts(response, result, bugs);
            }

            String fixed = TestCodeSanitizer.clean(response);
            boolean unchanged = !fixed.contains("class ") || fixed.strip().equals(test.content().strip());
            if (!unchanged) {
                test = test.withContent(fixed);
            } else if (!allFailuresAreBugs(result, bugs)) {
                // Le FIXER ne change plus rien : relancer le meme code redonnerait le meme resultat.
                log.info("{}: FIXER made no change", test.testClassName());
                return finish(workspace, test, result, fixes, bugs, agents);
            }
        }
    }

    /** Derniere chance sans IA : retirer les methodes encore fausses (jamais celles classees BUG). */
    private GeneratedTest finish(TestWorkspace workspace, GeneratedTest test, TestRunResult result, int fixes,
                                 Map<String, SuspectedBug> bugs, List<AgentRole> agents) {
        if (result.outcome() == RunOutcome.COMPILE_ERROR) {
            return test.withExecution(TestStatus.COMPILE_ERROR, fixes, List.of(), result.feedback(), agents);
        }
        Set<String> wrong = new LinkedHashSet<>(result.failingTests());
        wrong.removeAll(bugs.keySet());
        Optional<String> pruned = wrong.isEmpty() ? Optional.empty() : editor.removeTestMethods(test.content(), wrong);
        if (pruned.isEmpty()) {
            return test.withExecution(TestStatus.FAILED, fixes, bugsAmong(bugs, result), result.feedback(), agents);
        }

        GeneratedTest prunedTest = test.withContent(pruned.get());
        TestRunResult rerun = run(workspace, prunedTest, fixes + 1);
        List<String> removed = List.copyOf(wrong);
        log.info("{}: removed failing tests {} -> {}", test.testClassName(), removed, rerun.outcome());
        if (rerun.outcome() == RunOutcome.PASSED) {
            return prunedTest.withExecution(TestStatus.PASSED, fixes, List.of(), "", agents, removed);
        }
        if (allFailuresAreBugs(rerun, bugs)) {
            return prunedTest.withExecution(TestStatus.SUSPECTED_BUG, fixes, bugsAmong(bugs, rerun),
                    rerun.feedback(), agents, removed);
        }
        return test.withExecution(TestStatus.FAILED, fixes, bugsAmong(bugs, result), result.feedback(), agents);
    }

    /** Reparations sans IA ; vide si aucune regle ne s'applique ou si le code ne change pas. */
    private Optional<GeneratedTest> autoRepair(GeneratedTest test, TestRunResult result, SourceUnit source) {
        Optional<TestRepairPort.Repair> repair = repairer.repair(test.content(), result.compileErrors(), source);
        if (repair.isEmpty() || repair.get().code().strip().equals(test.content().strip())) {
            return Optional.empty();
        }
        log.info("{}: auto-repaired without LLM {}", test.testClassName(), repair.get().repairs());
        List<String> all = new ArrayList<>(test.autoRepairs());
        all.addAll(repair.get().repairs());
        return Optional.of(test.withContent(repair.get().code()).withAutoRepairs(all));
    }

    private TestRunResult run(TestWorkspace workspace, GeneratedTest test, int attempt) {
        TestRunResult result = runner.run(workspace, test);
        log.info("{} run {}: {} ({} tests, failing {})", test.testClassName(), attempt,
                result.outcome(), result.testsRun(), result.failingTests());
        if (!result.feedback().isBlank()) {
            log.debug("{} feedback:\n{}", test.testClassName(), result.feedback());
        }
        return result;
    }

    private static void applyVerdicts(String response, TestRunResult result, Map<String, SuspectedBug> bugs) {
        FixerVerdicts.parse(response).forEach((method, entry) -> {
            if (!result.failingTests().contains(method)) {
                return;
            }
            if (entry.verdict() == FixerVerdicts.Verdict.BUG) {
                bugs.put(method, new SuspectedBug(method, entry.reason()));
            } else {
                bugs.remove(method);
            }
        });
    }

    private static boolean allFailuresAreBugs(TestRunResult result, Map<String, SuspectedBug> bugs) {
        return result.outcome() == RunOutcome.TESTS_FAILED && !result.failingTests().isEmpty()
                && bugs.keySet().containsAll(result.failingTests());
    }

    private static List<SuspectedBug> bugsAmong(Map<String, SuspectedBug> bugs, TestRunResult result) {
        return result.failingTests().stream().filter(bugs::containsKey).map(bugs::get).toList();
    }
}
