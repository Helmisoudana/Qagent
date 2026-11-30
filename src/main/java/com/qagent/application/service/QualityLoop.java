/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.application.service;

import com.qagent.application.port.out.LlmAgentPort;
import com.qagent.application.port.out.QualityAnalyzerPort;
import com.qagent.application.port.out.TestCodeEditorPort;
import com.qagent.application.port.out.TestRunnerPort;
import com.qagent.application.prompt.PromptCatalog;
import com.qagent.application.support.LocalizerVerdict;
import com.qagent.application.support.MutantLineRewriter;
import com.qagent.application.support.SpecificationEvidence;
import com.qagent.application.support.TestCodeSanitizer;
import com.qagent.domain.model.AgentRole;
import com.qagent.domain.model.BugLocation;
import com.qagent.domain.model.CoverageResult;
import com.qagent.domain.model.GeneratedTest;
import com.qagent.domain.model.MutationResult;
import com.qagent.domain.model.QualityReport;
import com.qagent.domain.model.RunOutcome;
import com.qagent.domain.model.SourceUnit;
import com.qagent.domain.model.SuspectedBug;
import com.qagent.domain.model.SurvivingMutant;
import com.qagent.domain.model.TestRunResult;
import com.qagent.domain.model.TestStatus;
import com.qagent.domain.model.TestType;
import com.qagent.domain.model.TestWorkspace;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Mesure la qualite d'un test valide et l'ameliore avec l'analyse de mutation.
 *
 * <ol>
 *   <li>Couverture de la classe testee (lignes, branches).</li>
 *   <li>Analyse de mutation : de petits bugs sont injectes dans la classe ; un mutant "survit" si aucun test
 *       n'echoue.</li>
 *   <li>Pour chaque tour : l'ecrivain recoit les mutants survivants et ajoute des tests ; le nouveau test repasse
 *       par la boucle executer -> juger -> corriger ; il n'est garde que s'il passe et tue plus de mutants.</li>
 * </ol>
 * L'analyse de mutation exige une suite de tests verte : un test PASSED est analyse tel quel ; un test
 * SUSPECTED_BUG est analyse sans ses methodes qui revelent un bug (le reste de la classe passe), sans tour
 * d'amelioration, pour localiser le bug quand meme. Les autres statuts ne sont pas mesures.
 *
 * <p>Localisation des bugs : un mutant qui survit a des tests forts peut etre la correction d'un bug (le test
 * conforme a la specification ne peut pas le tuer tant qu'il doit passer sur le code bugge). Pour chaque mutant
 * survivant, la ligne mutee est reconstruite sans IA et le LOCALISATEUR dit, d'apres la specification seule,
 * laquelle des deux lignes est correcte ; "MUTANT" n'est retenu que si sa citation existe dans la specification.
 * Pour un test SUSPECTED_BUG, chaque correction approuvee est ensuite appliquee dans la copie du projet : elle
 * n'est confirmee que si elle fait passer des cas en echec des methodes qui revelent le bug.
 */
public class QualityLoop {

    private static final Logger log = LoggerFactory.getLogger(QualityLoop.class);

    private final LlmAgentPort llm;
    private final QualityAnalyzerPort analyzer;
    private final TestExecutionLoop executionLoop;
    private final boolean enabled;
    private final boolean mutationEnabled;
    private final int maxRounds;
    private final int maxLocalized;
    private final TestCodeEditorPort editor;
    private final TestRunnerPort runner;

    public QualityLoop(LlmAgentPort llm, QualityAnalyzerPort analyzer, TestExecutionLoop executionLoop,
                       boolean enabled, boolean mutationEnabled, int maxRounds) {
        this(llm, analyzer, executionLoop, enabled, mutationEnabled, maxRounds, 0, null, null);
    }

    /**
     * @param maxLocalized nombre maximal de mutants survivants soumis au LOCALISATEUR (0 = pas de localisation)
     * @param editor       retire les methodes qui revelent un bug pour analyser un test SUSPECTED_BUG
     *                     (null = ces tests ne sont pas analyses)
     * @param runner       relance un test SUSPECTED_BUG avec chaque correction proposee pour la confirmer
     *                     (null = pas de controle par l'execution)
     */
    public QualityLoop(LlmAgentPort llm, QualityAnalyzerPort analyzer, TestExecutionLoop executionLoop,
                       boolean enabled, boolean mutationEnabled, int maxRounds, int maxLocalized,
                       TestCodeEditorPort editor, TestRunnerPort runner) {
        this.maxLocalized = Math.max(0, maxLocalized);
        this.editor = editor;
        this.runner = runner;
        this.llm = llm;
        this.analyzer = analyzer;
        this.executionLoop = executionLoop;
        this.enabled = enabled;
        this.mutationEnabled = mutationEnabled;
        this.maxRounds = Math.max(0, maxRounds);
    }

    public GeneratedTest measureAndImprove(TestWorkspace workspace, SourceUnit source, GeneratedTest test) {
        if (!enabled) {
            return test;
        }
        if (test.status() == TestStatus.SUSPECTED_BUG && editor != null) {
            return measureWithoutBugs(workspace, source, test);
        }
        if (test.status() != TestStatus.PASSED) {
            return test.withQuality(QualityReport.notMeasured("only PASSED tests are measured (status " + test.status() + ")"));
        }
        CoverageResult coverage;
        try {
            coverage = analyzer.coverage(workspace, test, source);
        } catch (RuntimeException e) {
            log.warn("{}: coverage not measured: {}", test.testClassName(), e.getMessage());
            return test.withQuality(QualityReport.notMeasured("coverage failed: " + e.getMessage()));
        }
        if (!mutationEnabled) {
            return test.withQuality(new QualityReport(true, coverage, MutationResult.NONE, MutationResult.NONE, 0, ""));
        }

        MutationResult initial;
        try {
            initial = analyzer.mutation(workspace, test, source);
        } catch (RuntimeException e) {
            log.warn("{}: mutation analysis failed: {}", test.testClassName(), e.getMessage());
            return test.withQuality(new QualityReport(true, coverage, MutationResult.NONE, MutationResult.NONE, 0,
                    "mutation analysis failed: " + e.getMessage()));
        }

        GeneratedTest best = test;
        MutationResult bestMutation = initial;
        CoverageResult bestCoverage = coverage;
        int rounds = 0;
        for (int round = 1; round <= maxRounds && !bestMutation.survivors().isEmpty(); round++) {
            AgentRole writer = test.type() == TestType.UNIT ? AgentRole.UNIT_TEST_WRITER : AgentRole.INTEGRATION_TEST_WRITER;
            GeneratedTest candidate;
            try {
                String response = llm.chat(writer, PromptCatalog.systemPrompt(writer),
                        PromptCatalog.mutantPrompt(source, best, bestMutation.survivors()));
                String code = TestCodeSanitizer.clean(response);
                if (!code.contains("class ")) {
                    break;
                }
                candidate = executionLoop.validate(workspace, source, best.withContent(code));
            } catch (RuntimeException e) {
                log.warn("{}: mutation round {} failed: {}", test.testClassName(), round, e.getMessage());
                break;
            }
            if (candidate.status() != TestStatus.PASSED) {
                log.info("{}: mutation round {} rejected ({})", test.testClassName(), round, candidate.status());
                break;
            }
            MutationResult mutation;
            try {
                mutation = analyzer.mutation(workspace, candidate, source);
            } catch (RuntimeException e) {
                log.warn("{}: mutation analysis failed in round {}: {}", test.testClassName(), round, e.getMessage());
                break;
            }
            if (mutation.killed() <= bestMutation.killed()) {
                log.info("{}: mutation round {} kills no more mutants ({} -> {}), not kept", test.testClassName(),
                        round, bestMutation.killed(), mutation.killed());
                break;
            }
            log.info("{}: mutation round {} kept, killed {} -> {}", test.testClassName(), round,
                    bestMutation.killed(), mutation.killed());
            best = candidate;
            bestMutation = mutation;
            rounds++;
            try {
                bestCoverage = analyzer.coverage(workspace, best, source);
            } catch (RuntimeException e) {
                log.warn("{}: coverage not re-measured: {}", test.testClassName(), e.getMessage());
            }
        }
        QualityReport report = new QualityReport(true, bestCoverage, bestMutation, initial, rounds, "");
        return best.withQuality(report.withBugLocations(localizeBugs(source, bestMutation)));
    }

    /**
     * Test SUSPECTED_BUG : la couverture et la mutation sont mesurees sur la classe privee de ses methodes qui
     * revelent un bug, puis les mutants survivants sont soumis au LOCALISATEUR. Le test livre reste complet
     * (les methodes qui revelent le bug ne sont jamais retirees) et aucun tour d'amelioration n'est fait.
     */
    private GeneratedTest measureWithoutBugs(TestWorkspace workspace, SourceUnit source, GeneratedTest test) {
        Set<String> bugMethods = test.suspectedBugs().stream().map(SuspectedBug::testMethod)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        Optional<String> green = bugMethods.isEmpty() ? Optional.empty() : editor.removeTestMethods(test.content(), bugMethods);
        if (green.isEmpty()) {
            return test.withQuality(QualityReport.notMeasured(
                    "SUSPECTED_BUG: no test method left once the bug-revealing methods are removed"));
        }
        GeneratedTest greenTest = test.withContent(green.get())
                .withExecution(TestStatus.PASSED, test.fixAttempts(), List.of(), "", test.agents());
        String note = "measured without the bug-revealing methods " + bugMethods;
        CoverageResult coverage;
        try {
            coverage = analyzer.coverage(workspace, greenTest, source);
        } catch (RuntimeException e) {
            log.warn("{}: coverage not measured: {}", test.testClassName(), e.getMessage());
            return test.withQuality(QualityReport.notMeasured("coverage failed (" + note + "): " + e.getMessage()));
        }
        if (!mutationEnabled) {
            return test.withQuality(new QualityReport(true, coverage, MutationResult.NONE, MutationResult.NONE, 0, note));
        }
        MutationResult mutation;
        try {
            mutation = analyzer.mutation(workspace, greenTest, source);
        } catch (RuntimeException e) {
            log.warn("{}: mutation analysis failed: {}", test.testClassName(), e.getMessage());
            return test.withQuality(new QualityReport(true, coverage, MutationResult.NONE, MutationResult.NONE, 0,
                    "mutation analysis failed (" + note + "): " + e.getMessage()));
        }
        log.info("{}: {} -> {}/{} mutants killed", test.testClassName(), note, mutation.killed(), mutation.total());
        QualityReport report = new QualityReport(true, coverage, mutation, mutation, 0, note);
        List<BugLocation> candidates = candidates(source, mutation);
        return test.withQuality(report.withBugLocations(
                consistent(source, confirmByExecution(workspace, source, test, bugMethods, candidates))));
    }

    /**
     * Controle sans IA d'une correction proposee : la ligne corrigee est ecrite dans la copie du projet et le
     * test complet est relance. Une vraie correction fait passer au moins un cas en echec des methodes qui
     * revelent le bug, sans en faire echouer d'autres ; une variante fausse est ecartee. Si l'execution de
     * reference n'echoue pas comme attendu, le controle est impossible et les emplacements restent non confirmes.
     */
    private List<BugLocation> confirmByExecution(TestWorkspace workspace, SourceUnit source, GeneratedTest test,
                                                 Set<String> bugMethods, List<BugLocation> candidates) {
        if (runner == null || candidates.isEmpty()) {
            return candidates;
        }
        TestRunResult baseline = runner.run(workspace, test);
        if (baseline.outcome() != RunOutcome.TESTS_FAILED || !bugMethods.containsAll(baseline.failingTests())) {
            log.info("{}: reference run {} (failing {}), fixes not checked by execution", test.testClassName(),
                    baseline.outcome(), baseline.failingTests());
            return candidates;
        }
        int failuresBefore = Math.max(baseline.failures().size(), baseline.failingTests().size());
        String[] lines = source.content().split("\\R", -1);
        List<BugLocation> confirmed = new ArrayList<>();
        for (BugLocation candidate : candidates) {
            String[] patched = lines.clone();
            String current = lines[candidate.line() - 1];
            patched[candidate.line() - 1] = current.substring(0, current.length() - current.stripLeading().length())
                    + candidate.suggested();
            TestRunResult run = runner.runWithPatchedSource(workspace, test, source.relativePath(),
                    String.join("\n", patched));
            int failuresAfter = Math.max(run.failures().size(), run.failingTests().size());
            boolean fixes = run.outcome() == RunOutcome.PASSED
                    || (run.outcome() == RunOutcome.TESTS_FAILED && bugMethods.containsAll(run.failingTests())
                    && failuresAfter < failuresBefore);
            log.info("{} line {} ({}): with the fix {} ({} -> {} failing cases) -> {}", source.className(),
                    candidate.line(), candidate.suggested(), run.outcome(), failuresBefore,
                    run.outcome() == RunOutcome.PASSED ? 0 : failuresAfter, fixes ? "CONFIRMED" : "rejected");
            if (fixes) {
                confirmed.add(candidate.asConfirmed());
            }
        }
        return confirmed;
    }

    /** Mutants survivants dont la version mutee respecte mieux la specification : emplacements de bugs probables. */
    List<BugLocation> localizeBugs(SourceUnit source, MutationResult mutation) {
        return consistent(source, candidates(source, mutation));
    }

    /** Emplacements approuves par le LOCALISATEUR (citation verifiee), avant le controle de coherence. */
    private List<BugLocation> candidates(SourceUnit source, MutationResult mutation) {
        List<BugLocation> locations = new ArrayList<>();
        if (maxLocalized == 0) {
            return locations;
        }
        String spec = source.specification().isBlank() ? source.content() : source.specification();
        String[] lines = source.content().split("\\R", -1);
        Set<String> seen = new HashSet<>();
        int asked = 0;
        for (SurvivingMutant mutant : mutation.survivors()) {
            if (asked >= maxLocalized) {
                break;
            }
            if (!"SURVIVED".equals(mutant.status()) || mutant.line() < 1 || mutant.line() > lines.length) {
                continue;
            }
            String original = lines[mutant.line() - 1];
            for (String mutated : MutantLineRewriter.rewriteAll(original, mutant)) {
                if (asked >= maxLocalized || !seen.add(mutant.line() + ":" + mutated.strip())) {
                    continue;
                }
                asked++;
                localize(source, spec, mutant, original, mutated).ifPresent(locations::add);
            }
        }
        return locations;
    }

    /**
     * Une ligne n'a qu'une seule correction : si le LOCALISATEUR approuve plusieurs variantes differentes de
     * la meme ligne (ex. "< 0" et "> 0"), il se contredit et toutes ses reponses pour cette ligne sont rejetees.
     */
    private static List<BugLocation> consistent(SourceUnit source, List<BugLocation> locations) {
        Map<Integer, Long> perLine = locations.stream()
                .collect(Collectors.groupingBy(BugLocation::line, Collectors.counting()));
        perLine.forEach((line, count) -> {
            if (count > 1) {
                log.info("{} line {}: LOCALIZER approved {} different changes, inconsistent -> all rejected",
                        source.className(), line, count);
            }
        });
        return locations.stream().filter(b -> perLine.get(b.line()) == 1).toList();
    }

    private Optional<BugLocation> localize(SourceUnit source, String spec, SurvivingMutant mutant, String original,
                                           String mutated) {
        try {
            String answer = llm.chat(AgentRole.LOCALIZER, PromptCatalog.systemPrompt(AgentRole.LOCALIZER),
                    PromptCatalog.localizePrompt(source, mutant, original, mutated));
            Optional<LocalizerVerdict> verdict = LocalizerVerdict.parse(answer);
            boolean accepted = verdict.isPresent() && verdict.get().mutantIsCorrect()
                    && SpecificationEvidence.quoteFound(verdict.get().quote(), spec);
            log.info("{} line {} ({} -> {}): LOCALIZER says {} -> {}", source.className(), mutant.line(),
                    original.strip(), mutated.strip(),
                    verdict.map(v -> v.mutantIsCorrect() ? "MUTANT" : "not mutant").orElse("?"),
                    accepted ? "BUG LOCATION" : "rejected");
            if (!accepted) {
                return Optional.empty();
            }
            return Optional.of(new BugLocation(mutant.method(), mutant.line(), original.strip(), mutated.strip(),
                    mutant.mutatorName(), verdict.get().quote(), verdict.get().reason()));
        } catch (RuntimeException e) {
            log.warn("{} line {}: LOCALIZER unavailable: {}", source.className(), mutant.line(), e.getMessage());
            return Optional.empty();
        }
    }
}
