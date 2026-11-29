/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.application.service;

import com.qagent.application.port.out.GitHistoryPort;
import com.qagent.application.port.out.SourceCodeReaderPort;
import com.qagent.application.port.out.TestOutputPort;
import com.qagent.application.port.out.TestRunnerPort;
import com.qagent.application.service.strategy.TestGenerationStrategy;
import com.qagent.domain.exception.QAgentException;
import com.qagent.domain.model.AgentMode;
import com.qagent.domain.model.AgentRole;
import com.qagent.domain.model.ChangeType;
import com.qagent.domain.model.ChangedFile;
import com.qagent.domain.model.CommitInfo;
import com.qagent.domain.model.GeneratedTest;
import com.qagent.domain.model.GenerationCommand;
import com.qagent.domain.model.GenerationReport;
import com.qagent.domain.model.GitHistory;
import com.qagent.domain.model.SourceKind;
import com.qagent.domain.model.SourceUnit;
import com.qagent.domain.model.TestType;
import com.qagent.domain.model.SuspectedBug;
import com.qagent.domain.model.TestWorkspace;
import com.qagent.domain.model.TestStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TestGenerationServiceTest {

    private static final String COMMIT = "abc1234def";
    private static final String A = "src/main/java/com/x/A.java";
    private static final String B = "src/main/java/com/x/B.java";
    private static final String GONE = "src/main/java/com/x/Gone.java";

    @TempDir
    Path repo;

    @Mock GitHistoryPort git;
    @Mock SourceCodeReaderPort reader;
    @Mock TestOutputPort output;
    @Mock TestGenerationStrategy strategy;
    @Mock TestRunnerPort runner;
    @Mock TestExecutionLoop loop;
    @Mock QualityLoop qualityLoop;

    private TestGenerationService service;

    @BeforeEach
    void setUp() {
        when(strategy.mode()).thenReturn(AgentMode.SINGLE);
        lenient().when(output.resolveOutputDirectory(any())).thenReturn("out");
        lenient().when(qualityLoop.measureAndImprove(any(), any(), any())).thenAnswer(inv -> inv.getArgument(2));
        service = new TestGenerationService(git, reader, output, List.of(strategy), runner, loop, qualityLoop);
    }

    private GenerationCommand command() {
        return new GenerationCommand(repo, "HEAD", 50, null, AgentMode.SINGLE, Set.of(TestType.UNIT), List.of(), false);
    }

    private static CommitInfo commit(String id, ChangedFile... files) {
        return new CommitInfo(id, "dev", Instant.EPOCH, "msg " + id, List.of(files));
    }

    private static SourceUnit unit(String path, String name, boolean testable) {
        return new SourceUnit(path, "com.x", name, "class " + name + " {}", SourceKind.OTHER, testable);
    }

    @Test
    void should_read_sources_at_resolved_commit_from_work_tree_root() {
        Path root = repo.resolve("root");
        when(git.readHistory(any())).thenReturn(new GitHistory(root, COMMIT,
                List.of(commit("c1", new ChangedFile(A, ChangeType.MODIFIED)))));
        SourceUnit a = unit(A, "A", true);
        when(reader.read(root, COMMIT, A)).thenReturn(Optional.of(a));
        when(strategy.generate(eq(a), any(), anyString())).thenReturn(
                List.of(GeneratedTest.of(a, TestType.UNIT, "code", List.of(AgentRole.GENERALIST))));

        GenerationReport report = service.generate(command());

        assertThat(report.projectName()).isEqualTo("root");
        assertThat(report.sourcesAnalyzed()).isEqualTo(1);
        assertThat(report.tests()).extracting(GeneratedTest::testClassName).containsExactly("ATest");
        verify(output).writeTest(any(), any());
    }

    @Test
    void should_skip_files_deleted_in_latest_commit_and_non_java_or_test_files() {
        when(git.readHistory(any())).thenReturn(new GitHistory(repo, COMMIT, List.of(
                commit("c2", new ChangedFile(GONE, ChangeType.DELETED),
                        new ChangedFile("README.md", ChangeType.MODIFIED),
                        new ChangedFile("src/test/java/com/x/ATest.java", ChangeType.ADDED)),
                commit("c1", new ChangedFile(GONE, ChangeType.ADDED)))));

        GenerationReport report = service.generate(command());

        verify(reader, never()).read(any(), anyString(), anyString());
        assertThat(report.sourcesAnalyzed()).isZero();
    }

    @Test
    void should_not_call_agents_for_non_testable_sources() {
        when(git.readHistory(any())).thenReturn(new GitHistory(repo, COMMIT,
                List.of(commit("c1", new ChangedFile(A, ChangeType.ADDED)))));
        when(reader.read(repo, COMMIT, A)).thenReturn(Optional.of(unit(A, "A", false)));

        GenerationReport report = service.generate(command());

        verify(strategy, never()).generate(any(), any(), anyString());
        assertThat(report.sourcesAnalyzed()).isZero();
    }

    @Test
    void should_record_failure_and_continue_when_reading_a_source_fails() {
        when(git.readHistory(any())).thenReturn(new GitHistory(repo, COMMIT, List.of(
                commit("c1", new ChangedFile(A, ChangeType.ADDED), new ChangedFile(B, ChangeType.ADDED)))));
        when(reader.read(repo, COMMIT, A)).thenThrow(new QAgentException("Unable to parse A.java"));
        SourceUnit b = unit(B, "B", true);
        when(reader.read(repo, COMMIT, B)).thenReturn(Optional.of(b));
        when(strategy.generate(eq(b), any(), anyString())).thenReturn(List.of());

        GenerationReport report = service.generate(command());

        assertThat(report.failures()).singleElement().asString().contains(A).contains("Unable to parse");
        assertThat(report.sourcesAnalyzed()).isEqualTo(1);
        ArgumentCaptor<GenerationReport> written = ArgumentCaptor.forClass(GenerationReport.class);
        verify(output).writeReport(any(), written.capture());
        assertThat(written.getValue().failures()).hasSize(1);
    }

    @Test
    void should_process_only_files_matching_include_patterns() {
        when(git.readHistory(any())).thenReturn(new GitHistory(repo, COMMIT, List.of(
                commit("c1", new ChangedFile(A, ChangeType.ADDED), new ChangedFile(B, ChangeType.ADDED)))));
        SourceUnit b = unit(B, "B", true);
        when(reader.read(repo, COMMIT, B)).thenReturn(Optional.of(b));
        when(strategy.generate(eq(b), any(), anyString())).thenReturn(List.of());
        GenerationCommand onlyB = new GenerationCommand(repo, "HEAD", 50, null, AgentMode.SINGLE,
                Set.of(TestType.UNIT), List.of("B.java"), false);

        GenerationReport report = service.generate(onlyB);

        verify(reader, never()).read(repo, COMMIT, A);
        assertThat(report.sourcesAnalyzed()).isEqualTo(1);
    }

    @Test
    void should_prepare_one_workspace_validate_each_test_and_release_it() {
        when(git.readHistory(any())).thenReturn(new GitHistory(repo, COMMIT, List.of(
                commit("c1", new ChangedFile(A, ChangeType.ADDED), new ChangedFile(B, ChangeType.ADDED)))));
        SourceUnit a = unit(A, "A", true);
        SourceUnit b = unit(B, "B", true);
        when(reader.read(repo, COMMIT, A)).thenReturn(Optional.of(a));
        when(reader.read(repo, COMMIT, B)).thenReturn(Optional.of(b));
        GeneratedTest testA = GeneratedTest.of(a, TestType.UNIT, "code", List.of(AgentRole.GENERALIST));
        GeneratedTest testB = GeneratedTest.of(b, TestType.UNIT, "code", List.of(AgentRole.GENERALIST));
        when(strategy.generate(eq(a), any(), anyString())).thenReturn(List.of(testA));
        when(strategy.generate(eq(b), any(), anyString())).thenReturn(List.of(testB));
        TestWorkspace ws = new TestWorkspace(repo.resolve("ws"), COMMIT);
        when(runner.prepare(repo, COMMIT)).thenReturn(ws);
        GeneratedTest validatedA = testA.withExecution(TestStatus.PASSED, 1, List.of(), "", testA.agents());
        GeneratedTest validatedB = testB.withExecution(TestStatus.SUSPECTED_BUG, 1,
                List.of(new SuspectedBug("m", "r")), "err", testB.agents());
        when(loop.validate(ws, a, testA)).thenReturn(validatedA);
        when(loop.validate(ws, b, testB)).thenReturn(validatedB);

        GenerationReport report = service.generate(executing());

        assertThat(report.tests()).containsExactly(validatedA, validatedB);
        verify(runner, times(1)).prepare(repo, COMMIT);
        verify(output).writeTest(any(), eq(validatedB));
        verify(runner).release(ws);
    }

    @Test
    void should_keep_tests_not_run_and_report_why_when_workspace_cannot_be_prepared() {
        when(git.readHistory(any())).thenReturn(new GitHistory(repo, COMMIT,
                List.of(commit("c1", new ChangedFile(A, ChangeType.ADDED)))));
        SourceUnit a = unit(A, "A", true);
        when(reader.read(repo, COMMIT, A)).thenReturn(Optional.of(a));
        GeneratedTest testA = GeneratedTest.of(a, TestType.UNIT, "code", List.of(AgentRole.GENERALIST));
        when(strategy.generate(eq(a), any(), anyString())).thenReturn(List.of(testA));
        when(runner.prepare(repo, COMMIT)).thenThrow(new QAgentException("The target project does not compile"));

        GenerationReport report = service.generate(executing());

        assertThat(report.tests()).singleElement().extracting(GeneratedTest::status).isEqualTo(TestStatus.NOT_RUN);
        assertThat(report.failures()).singleElement().asString().contains("does not compile").contains("not run");
        verify(loop, never()).validate(any(), any(), any());
        verify(runner, never()).release(any());
    }

    private GenerationCommand executing() {
        return new GenerationCommand(repo, "HEAD", 50, null, AgentMode.SINGLE, Set.of(TestType.UNIT), List.of(), true);
    }

    @Test
    void should_reject_missing_repository_directory() {
        GenerationCommand missing = new GenerationCommand(repo.resolve("nope"), "HEAD", 50, null,
                AgentMode.SINGLE, Set.of(TestType.UNIT), List.of(), false);

        assertThatThrownBy(() -> service.generate(missing)).isInstanceOf(IllegalArgumentException.class);
    }
}
