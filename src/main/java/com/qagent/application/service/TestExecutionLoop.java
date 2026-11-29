/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.application.service;

import com.qagent.application.port.out.LlmAgentPort;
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
import java.util.List;
import java.util.Map;

/**
 * Boucle executer -> corriger d'un test genere.
 *
 * <ol>
 *   <li>Le test est compile et execute dans la copie isolee du projet.</li>
 *   <li>S'il passe : PASSED.</li>
 *   <li>Sinon le FIXER recoit les erreurs reelles et renvoie un test corrige, plus un verdict par test en echec :
 *       BUG (le code viole sa specification) ou TEST_ERROR (le test est faux).</li>
 *   <li>Si tous les tests encore en echec sont des BUG : SUSPECTED_BUG (l'assertion est conservee).</li>
 *   <li>Apres maxFixAttempts corrections : COMPILE_ERROR ou FAILED.</li>
 * </ol>
 */
public class TestExecutionLoop {

    private static final Logger log = LoggerFactory.getLogger(TestExecutionLoop.class);

    private final LlmAgentPort llm;
    private final TestRunnerPort runner;
    private final int maxFixAttempts;

    public TestExecutionLoop(LlmAgentPort llm, TestRunnerPort runner, int maxFixAttempts) {
        this.llm = llm;
        this.runner = runner;
        this.maxFixAttempts = Math.max(0, maxFixAttempts);
    }

    public GeneratedTest validate(TestWorkspace workspace, SourceUnit source, GeneratedTest initial) {
        GeneratedTest test = initial;
        List<AgentRole> agents = new ArrayList<>(initial.agents());
        Map<String, SuspectedBug> bugs = new LinkedHashMap<>();
        int fixes = 0;

        while (true) {
            TestRunResult result = runner.run(workspace, test);
            log.info("{} attempt {}: {} ({} tests, failing {})", test.testClassName(), fixes + 1,
                    result.outcome(), result.testsRun(), result.failingTests());
            if (!result.feedback().isBlank()) {
                log.debug("{} feedback:\n{}", test.testClassName(), result.feedback());
            }

            if (result.outcome() == RunOutcome.PASSED) {
                return test.withExecution(TestStatus.PASSED, fixes, List.of(), "", agents);
            }
            if (result.outcome() == RunOutcome.ERROR) {
                return test.withExecution(TestStatus.NOT_RUN, fixes, List.of(), result.feedback(), agents);
            }
            List<SuspectedBug> stillFailingBugs = bugsAmong(bugs, result);
            if (result.outcome() == RunOutcome.TESTS_FAILED && !result.failingTests().isEmpty()
                    && stillFailingBugs.size() == result.failingTests().size()) {
                return test.withExecution(TestStatus.SUSPECTED_BUG, fixes, stillFailingBugs, result.feedback(), agents);
            }
            if (fixes >= maxFixAttempts) {
                return giveUp(test, result, fixes, stillFailingBugs, agents);
            }

            String response;
            try {
                response = llm.chat(AgentRole.FIXER, PromptCatalog.systemPrompt(AgentRole.FIXER),
                        PromptCatalog.fixPrompt(source, test, result, fixes + 1, maxFixAttempts));
            } catch (RuntimeException e) {
                log.warn("FIXER unavailable for {}: {}", test.testClassName(), e.getMessage());
                return giveUp(test, result, fixes, stillFailingBugs, agents);
            }
            fixes++;
            if (!agents.contains(AgentRole.FIXER)) {
                agents.add(AgentRole.FIXER);
            }

            if (result.outcome() == RunOutcome.TESTS_FAILED) {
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
            String fixed = TestCodeSanitizer.clean(response);
            boolean unchanged = !fixed.contains("class ") || fixed.strip().equals(test.content().strip());
            if (unchanged && result.outcome() == RunOutcome.COMPILE_ERROR) {
                // Le FIXER n'a rien change : la meme erreur reviendrait, inutile de relancer.
                log.info("{}: FIXER made no change, giving up", test.testClassName());
                return giveUp(test, result, fixes, stillFailingBugs, agents);
            }
            if (!unchanged) {
                test = test.withContent(fixed);
            }
        }
    }

    private static List<SuspectedBug> bugsAmong(Map<String, SuspectedBug> bugs, TestRunResult result) {
        return result.failingTests().stream().filter(bugs::containsKey).map(bugs::get).toList();
    }

    private static GeneratedTest giveUp(GeneratedTest test, TestRunResult result, int fixes,
                                        List<SuspectedBug> bugs, List<AgentRole> agents) {
        TestStatus status = result.outcome() == RunOutcome.COMPILE_ERROR ? TestStatus.COMPILE_ERROR : TestStatus.FAILED;
        return test.withExecution(status, fixes, bugs, result.feedback(), agents);
    }
}
