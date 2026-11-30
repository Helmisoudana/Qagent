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
import com.qagent.application.support.JudgeVerdict;
import com.qagent.application.support.SpecificationEvidence;
import com.qagent.application.support.TestCodeSanitizer;
import com.qagent.domain.model.AgentRole;
import com.qagent.domain.model.GeneratedTest;
import com.qagent.domain.model.RunOutcome;
import com.qagent.domain.model.SourceUnit;
import com.qagent.domain.model.SuspectedBug;
import com.qagent.domain.model.TestFailure;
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
import java.util.stream.Collectors;

/**
 * Boucle executer -> juger -> corriger d'un test genere.
 *
 * <ol>
 *   <li>Le test est compile et execute dans la copie isolee du projet. S'il passe : PASSED.</li>
 *   <li>Avant chaque execution, sans IA : pas de {@code @Mock} sur un objet valeur, pas de {@code when(variable)}.</li>
 *   <li>Erreur de compilation : d'abord des reparations sans IA (imports, constantes), sans compter de tentative.</li>
 *   <li>Tests en echec : le JUGE recoit, pour chaque methode, la specification seule (Javadoc, sans le code)
 *       et l'echec observe, et dit qui a tort : le CODE (bug) ou le TEST. Si tous les echecs sont des bugs :
 *       SUSPECTED_BUG, les assertions sont conservees.</li>
 *   <li>Sinon le FIXER recoit les erreurs reelles et les verdicts du JUGE, et renvoie un test corrige.</li>
 *   <li>Apres maxFixAttempts corrections, ou si le FIXER ne change plus rien : les methodes encore en echec
 *       (hors bugs) sont retirees de la version livree, qui est re-executee ; la version complete est gardee
 *       pour revue. Si cela ne suffit pas : COMPILE_ERROR ou FAILED.</li>
 * </ol>
 */
public class TestExecutionLoop {

    private static final Logger log = LoggerFactory.getLogger(TestExecutionLoop.class);
    private static final int MAX_REPAIR_PASSES = 3;
    private static final int MAX_JUDGED_PER_RUN = 6;
    /** Erreurs qui viennent forcement du test (mauvais usage de JUnit ou Mockito) : inutile de demander au JUGE. */
    private static final List<String> TEST_SIDE_ERRORS = List.of(
            "org.junit.jupiter.api.extension.ParameterResolutionException",
            "org.junit.jupiter.params.converter.ArgumentConversionException",
            "org.junit.platform.commons.PreconditionViolationException",
            "org.mockito.exceptions.");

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
        Session session = new Session(workspace, source, initial);
        while (true) {
            normalize(session);
            TestRunResult result = run(workspace, session.test, session.fixes + 1);

            if (result.outcome() == RunOutcome.PASSED) {
                return session.test.withExecution(TestStatus.PASSED, session.fixes, List.of(), "", session.agents);
            }
            if (result.outcome() == RunOutcome.ERROR) {
                return session.test.withExecution(TestStatus.NOT_RUN, session.fixes, List.of(), result.feedback(),
                        session.agents);
            }
            if (result.outcome() == RunOutcome.COMPILE_ERROR && session.repairPasses < MAX_REPAIR_PASSES) {
                Optional<GeneratedTest> repaired = autoRepair(session.test, result, source);
                if (repaired.isPresent()) {
                    session.repairPasses++;
                    session.test = repaired.get();
                    continue;
                }
            }
            if (result.outcome() == RunOutcome.TESTS_FAILED) {
                judge(session, result);
            }
            if (session.allFailuresAreBugs(result)) {
                return session.test.withExecution(TestStatus.SUSPECTED_BUG, session.fixes, session.bugsAmong(result),
                        result.feedback(), session.agents);
            }
            if (session.fixes >= maxFixAttempts) {
                return finish(session, result);
            }

            String response;
            try {
                response = llm.chat(AgentRole.FIXER, PromptCatalog.systemPrompt(AgentRole.FIXER),
                        PromptCatalog.fixPrompt(source, session.test, result, session.fixes + 1, maxFixAttempts,
                                session.judgedAmong(result)));
            } catch (RuntimeException e) {
                log.warn("FIXER unavailable for {}: {}", session.test.testClassName(), e.getMessage());
                return finish(session, result);
            }
            session.fixes++;
            session.use(AgentRole.FIXER);
            if (result.outcome() == RunOutcome.TESTS_FAILED) {
                applyFixerVerdicts(session, response, result);
            }

            String fixed = TestCodeSanitizer.clean(response);
            boolean unchanged = !fixed.contains("class ") || fixed.strip().equals(session.test.content().strip());
            if (!unchanged) {
                session.test = session.test.withContent(fixed);
                // Le FIXER reecrit tout le fichier et perd souvent les imports ajoutes : nouvelle version,
                // nouvelles passes de reparation sans IA (essai 19 : ExtendWith manquait dans la version livree).
                session.repairPasses = 0;
            } else if (!session.allFailuresAreBugs(result)) {
                // Le FIXER ne change plus rien : relancer le meme code redonnerait le meme resultat.
                log.info("{}: FIXER made no change", session.test.testClassName());
                return finish(session, result);
            }
        }
    }

    /** Demande au JUGE un verdict pour chaque methode en echec pas encore jugee. */
    private void judge(Session session, TestRunResult result) {
        int asked = 0;
        for (String method : result.failingTests()) {
            if (session.judged.containsKey(method) || asked >= MAX_JUDGED_PER_RUN) {
                continue;
            }
            List<TestFailure> failures = result.failuresOf(method);
            if (!failures.isEmpty() && failures.stream().allMatch(TestExecutionLoop::isTestSideError)) {
                session.judged.put(method, false);
                continue;
            }
            asked++;
            String code = editor.methodSource(session.test.content(), method).orElse("");
            try {
                String answer = llm.chat(AgentRole.JUDGE, PromptCatalog.systemPrompt(AgentRole.JUDGE),
                        PromptCatalog.judgePrompt(session.source, method, code, failures));
                session.use(AgentRole.JUDGE);
                JudgeVerdict.parse(answer).ifPresent(verdict -> record(session, method, code, verdict));
            } catch (RuntimeException e) {
                log.warn("JUDGE unavailable for {}.{}: {}", session.test.testClassName(), method, e.getMessage());
            }
        }
    }

    /**
     * Verifie le verdict du JUGE sans IA avant de l'appliquer :
     * <ul>
     *   <li>CODE n'est accepte que si la citation existe vraiment dans la specification ;</li>
     *   <li>TEST est renverse si le test utilise une valeur que la specification cite mot pour mot.</li>
     * </ul>
     */
    private static void record(Session session, String method, String methodCode, JudgeVerdict verdict) {
        String spec = session.source.specification().isBlank() ? session.source.content() : session.source.specification();
        String test = session.test.testClassName() + "." + method;
        Optional<String> literal = SpecificationEvidence.literalInSpecification(methodCode, spec);
        boolean quoted = verdict.codeIsWrong() && SpecificationEvidence.quoteFound(verdict.quote(), spec);
        boolean codeIsWrong = quoted || literal.isPresent();
        String reason;
        if (quoted) {
            reason = "\"" + verdict.quote() + "\" - " + verdict.reason();
        } else if (literal.isPresent()) {
            reason = "the specification explicitly cites \"" + literal.get() + "\", used by this test";
        } else {
            reason = verdict.reason();
        }
        if (verdict.codeIsWrong()) {
            log.info("{}: JUDGE says CODE is wrong, quote {}{} -> {}", test,
                    quoted ? "found in the specification" : "NOT found",
                    !quoted && literal.isPresent() ? " but the test uses an example of the specification" : "",
                    reason);
        } else {
            log.info("{}: JUDGE says TEST is wrong{} ({})", test,
                    codeIsWrong ? ", OVERRULED: the test uses an example quoted by the specification" : "", reason);
        }
        session.judged.put(method, codeIsWrong);
        if (codeIsWrong) {
            session.bugs.put(method, new SuspectedBug(method, reason));
        }
    }

    /** Verdicts du FIXER, utilises seulement pour les methodes que le JUGE n'a pas tranchees. */
    private static void applyFixerVerdicts(Session session, String response, TestRunResult result) {
        FixerVerdicts.parse(response).forEach((method, entry) -> {
            if (!result.failingTests().contains(method) || session.judged.containsKey(method)) {
                return;
            }
            if (entry.verdict() == FixerVerdicts.Verdict.BUG) {
                session.bugs.put(method, new SuspectedBug(method, entry.reason()));
            } else {
                session.bugs.remove(method);
            }
        });
    }

    /**
     * Derniere chance sans IA : retirer de la version livree les methodes encore en echec (jamais les bugs)
     * et re-executer. La version complete est conservee pour revue.
     */
    private GeneratedTest finish(Session session, TestRunResult result) {
        GeneratedTest test = session.test;
        if (result.outcome() == RunOutcome.COMPILE_ERROR) {
            return test.withExecution(TestStatus.COMPILE_ERROR, session.fixes, List.of(), result.feedback(), session.agents);
        }
        Set<String> toRemove = new LinkedHashSet<>(result.failingTests());
        toRemove.removeAll(session.bugs.keySet());
        Optional<String> pruned = toRemove.isEmpty() ? Optional.empty() : editor.removeTestMethods(test.content(), toRemove);
        if (pruned.isEmpty()) {
            return test.withExecution(TestStatus.FAILED, session.fixes, session.bugsAmong(result), result.feedback(),
                    session.agents);
        }

        GeneratedTest prunedTest = test.withContent(pruned.get());
        TestRunResult rerun = run(session.workspace, prunedTest, session.fixes + 1);
        List<String> removed = List.copyOf(toRemove);
        String removedErrors = result.failures().stream()
                .filter(f -> toRemove.contains(f.method()))
                .map(f -> "- " + f.method() + " : " + f.message() + (f.location().isBlank() ? "" : "\n" + f.location()))
                .collect(Collectors.joining("\n"));
        log.info("{}: removed failing tests {} (kept for review) -> {}", test.testClassName(), removed, rerun.outcome());

        TestStatus status;
        if (rerun.outcome() == RunOutcome.PASSED) {
            status = TestStatus.PASSED;
        } else if (session.allFailuresAreBugs(rerun)) {
            status = TestStatus.SUSPECTED_BUG;
        } else {
            return test.withExecution(TestStatus.FAILED, session.fixes, session.bugsAmong(result), result.feedback(),
                    session.agents);
        }
        List<SuspectedBug> bugs = status == TestStatus.SUSPECTED_BUG ? session.bugsAmong(rerun) : List.of();
        return prunedTest.withExecution(status, session.fixes, bugs, "", session.agents)
                .withRemovedTests(removed, test.content(), removedErrors);
    }

    /** Avant chaque execution d'un nouveau code : corrections sans IA des constructions toujours fausses. */
    private void normalize(Session session) {
        if (session.test.content().equals(session.lastNormalized)) {
            return;
        }
        repairer.normalize(session.test.content(), session.source)
                .filter(r -> !r.code().strip().equals(session.test.content().strip()))
                .ifPresent(r -> {
                    log.info("{}: normalized without LLM {}", session.test.testClassName(), r.repairs());
                    List<String> all = new ArrayList<>(session.test.autoRepairs());
                    all.addAll(r.repairs());
                    session.test = session.test.withContent(r.code()).withAutoRepairs(all);
                });
        session.lastNormalized = session.test.content();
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

    private static boolean isTestSideError(TestFailure failure) {
        return TEST_SIDE_ERRORS.stream().anyMatch(failure.message()::startsWith);
    }

    /** Etat de la validation d'un test. */
    private static final class Session {
        final TestWorkspace workspace;
        final SourceUnit source;
        final List<AgentRole> agents;
        final Map<String, SuspectedBug> bugs = new LinkedHashMap<>();
        /** Verdicts du JUGE (ou evidents) : methode -> true si le code a tort. */
        final Map<String, Boolean> judged = new LinkedHashMap<>();
        GeneratedTest test;
        int fixes;
        /** Passes de reparation sans IA sur la version courante du code (remis a 0 a chaque version du FIXER). */
        int repairPasses;
        /** Dernier code deja normalise : on ne refait pas le travail si le code n'a pas change. */
        String lastNormalized = "";

        Session(TestWorkspace workspace, SourceUnit source, GeneratedTest initial) {
            this.workspace = workspace;
            this.source = source;
            this.test = initial;
            this.agents = new ArrayList<>(initial.agents());
        }

        void use(AgentRole role) {
            if (!agents.contains(role)) {
                agents.add(role);
            }
        }

        boolean allFailuresAreBugs(TestRunResult result) {
            return result.outcome() == RunOutcome.TESTS_FAILED && !result.failingTests().isEmpty()
                    && bugs.keySet().containsAll(result.failingTests());
        }

        List<SuspectedBug> bugsAmong(TestRunResult result) {
            return result.failingTests().stream().filter(bugs::containsKey).map(bugs::get).toList();
        }

        Map<String, Boolean> judgedAmong(TestRunResult result) {
            Map<String, Boolean> among = new LinkedHashMap<>();
            result.failingTests().stream().filter(judged::containsKey).forEach(m -> among.put(m, judged.get(m)));
            return among;
        }
    }
}
