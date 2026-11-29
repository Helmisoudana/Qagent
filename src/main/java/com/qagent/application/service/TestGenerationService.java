/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.application.service;

import com.qagent.application.port.in.GenerateTestsUseCase;
import com.qagent.application.port.out.GitHistoryPort;
import com.qagent.application.port.out.SourceCodeReaderPort;
import com.qagent.application.port.out.TestOutputPort;
import com.qagent.application.port.out.TestRunnerPort;
import com.qagent.application.service.strategy.TestGenerationStrategy;
import com.qagent.domain.model.AgentMode;
import com.qagent.domain.model.ChangeType;
import com.qagent.domain.model.ChangedFile;
import com.qagent.domain.model.CommitInfo;
import com.qagent.domain.model.GeneratedTest;
import com.qagent.domain.model.GenerationCommand;
import com.qagent.domain.model.GenerationReport;
import com.qagent.domain.model.GitHistory;
import com.qagent.domain.model.OutputContext;
import com.qagent.domain.model.SourceUnit;
import com.qagent.domain.model.TestWorkspace;
import com.qagent.domain.service.SourceClassifier;
import com.qagent.domain.service.SourceFileFilter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/** Orchestre : historique git -> lecture du code -> agents Ollama -> execution et correction -> ecriture. */
public class TestGenerationService implements GenerateTestsUseCase {

    private static final Logger log = LoggerFactory.getLogger(TestGenerationService.class);
    private static final DateTimeFormatter RUN_ID =
            DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(ZoneId.systemDefault());

    private final GitHistoryPort gitHistory;
    private final SourceCodeReaderPort sourceReader;
    private final TestOutputPort output;
    private final TestRunnerPort runner;
    private final TestExecutionLoop executionLoop;
    private final QualityLoop qualityLoop;
    private final Map<AgentMode, TestGenerationStrategy> strategies = new EnumMap<>(AgentMode.class);

    public TestGenerationService(GitHistoryPort gitHistory,
                                 SourceCodeReaderPort sourceReader,
                                 TestOutputPort output,
                                 List<TestGenerationStrategy> strategyList,
                                 TestRunnerPort runner,
                                 TestExecutionLoop executionLoop,
                                 QualityLoop qualityLoop) {
        this.gitHistory = gitHistory;
        this.sourceReader = sourceReader;
        this.output = output;
        this.runner = runner;
        this.executionLoop = executionLoop;
        this.qualityLoop = qualityLoop;
        strategyList.forEach(s -> strategies.put(s.mode(), s));
    }

    @Override
    public GenerationReport generate(GenerationCommand command) {
        if (!Files.isDirectory(command.repositoryPath())) {
            throw new IllegalArgumentException("Repository path not found: " + command.repositoryPath());
        }
        TestGenerationStrategy strategy = strategies.get(command.mode());
        if (strategy == null) {
            throw new IllegalArgumentException("Unsupported mode: " + command.mode());
        }

        Instant now = Instant.now();
        GitHistory history = gitHistory.readHistory(command);
        Path root = history.workTree().toAbsolutePath().normalize();
        String projectName = root.getFileName() == null ? "project" : root.getFileName().toString();
        OutputContext context = new OutputContext(projectName, RUN_ID.format(now));

        List<CommitInfo> commits = history.commits();
        Map<String, List<CommitInfo>> touched = collectTouchedSources(commits, command.includePatterns());
        log.info("{} commits analysed at {}, {} source files to process",
                commits.size(), history.commitId(), touched.size());

        List<GeneratedTest> generated = new ArrayList<>();
        List<String> failures = new ArrayList<>();
        int processed = 0;
        Workspace workspace = new Workspace(command.execute(), history, failures);

        try {
            for (Map.Entry<String, List<CommitInfo>> entry : touched.entrySet()) {
                String path = entry.getKey();
                try {
                    Optional<SourceUnit> maybeSource = sourceReader.read(history.workTree(), history.commitId(), path);
                    if (maybeSource.isEmpty() || !maybeSource.get().testable()) {
                        log.debug("Skipping {} (absent at {} or nothing to test)", path, history.commitId());
                        continue;
                    }
                    SourceUnit source = maybeSource.get();
                    processed++;
                    log.info("Generating tests for {}", path);
                    List<GeneratedTest> tests = strategy.generate(source, command.testTypes(), changeContext(entry.getValue()));
                    for (GeneratedTest test : tests) {
                        GeneratedTest checked = workspace.get()
                                .map(ws -> qualityLoop.measureAndImprove(ws, source, executionLoop.validate(ws, source, test)))
                                .orElse(test);
                        output.writeTest(context, checked);
                        generated.add(checked);
                    }
                } catch (RuntimeException e) {
                    log.warn("Generation failed for {}: {}", path, e.getMessage());
                    failures.add(path + " : " + e.getMessage());
                }
            }
        } finally {
            workspace.release();
        }

        GenerationReport report = new GenerationReport(
                projectName, now, command.mode(), commits.size(), processed,
                List.copyOf(generated), List.copyOf(failures), output.resolveOutputDirectory(context));
        output.writeReport(context, report);
        return report;
    }

    /** Fichiers Java de production encore presents a la fin de l'historique analyse, avec leurs commits. */
    private Map<String, List<CommitInfo>> collectTouchedSources(List<CommitInfo> commitsNewestFirst,
                                                                List<String> includePatterns) {
        Map<String, List<CommitInfo>> touched = new LinkedHashMap<>();
        Set<String> seen = new HashSet<>();
        Set<String> deleted = new HashSet<>();

        for (CommitInfo commit : commitsNewestFirst) {
            for (ChangedFile file : commit.files()) {
                if (!SourceFileFilter.isCandidate(file.path()) || SourceClassifier.isIgnoredFile(file.path())
                        || !SourceFileFilter.matchesAny(file.path(), includePatterns)) {
                    continue;
                }
                if (seen.add(file.path()) && file.changeType() == ChangeType.DELETED) {
                    deleted.add(file.path());
                }
                if (deleted.contains(file.path())) {
                    continue;
                }
                touched.computeIfAbsent(file.path(), k -> new ArrayList<>()).add(commit);
            }
        }
        return touched;
    }

    /** Copie isolee du projet, creee au premier test a executer et partagee par tous les tests. */
    private final class Workspace {
        private final boolean enabled;
        private final GitHistory history;
        private final List<String> failures;
        private TestWorkspace workspace;
        private boolean attempted;

        Workspace(boolean enabled, GitHistory history, List<String> failures) {
            this.enabled = enabled;
            this.history = history;
            this.failures = failures;
        }

        Optional<TestWorkspace> get() {
            if (enabled && !attempted) {
                attempted = true;
                try {
                    workspace = runner.prepare(history.workTree(), history.commitId());
                } catch (RuntimeException e) {
                    log.warn("Test execution disabled: {}", e.getMessage());
                    failures.add("execution : " + e.getMessage() + " (tests generated but not run)");
                }
            }
            return Optional.ofNullable(workspace);
        }

        void release() {
            if (workspace != null) {
                runner.release(workspace);
            }
        }
    }

    private String changeContext(List<CommitInfo> commits) {
        return commits.stream()
                .limit(3)
                .map(c -> "- %s (%s, %s): %s".formatted(c.shortId(), c.author(), c.date(), c.message()))
                .collect(Collectors.joining("\n"));
    }
}
