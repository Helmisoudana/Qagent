/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.infrastructure.adapter.out.build;

import com.qagent.application.port.out.TestRunnerPort;
import com.qagent.domain.exception.QAgentException;
import com.qagent.domain.model.GeneratedTest;
import com.qagent.domain.model.RunOutcome;
import com.qagent.domain.model.TestFailure;
import com.qagent.domain.model.TestRunResult;
import com.qagent.domain.model.TestWorkspace;
import com.qagent.infrastructure.adapter.out.git.JGitTreeExporter;
import com.qagent.infrastructure.config.QAgentProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Execute les tests avec Maven dans une copie isolee du projet cible :
 * {@code mvn test -Dtest=<classe>} puis lecture des rapports Surefire (target/surefire-reports).
 */
@Component
public class MavenTestRunner implements TestRunnerPort {

    private static final Logger log = LoggerFactory.getLogger(MavenTestRunner.class);
    private static final int MAX_FEEDBACK = 6000;

    private final QAgentProperties.Execution settings;
    private final JGitTreeExporter exporter;
    private final MavenExecutor maven;

    public MavenTestRunner(QAgentProperties properties, JGitTreeExporter exporter, MavenExecutor maven) {
        this.settings = properties.execution();
        this.exporter = exporter;
        this.maven = maven;
    }

    @Override
    public TestWorkspace prepare(Path workTree, String commitId) {
        Path dir;
        try {
            Path base = settings.workspaceDirectory() == null || settings.workspaceDirectory().isBlank()
                    ? Path.of(System.getProperty("java.io.tmpdir"))
                    : Path.of(settings.workspaceDirectory());
            Files.createDirectories(base);
            dir = Files.createTempDirectory(base.toAbsolutePath().normalize(), "qagent-ws-");
        } catch (IOException e) {
            throw new QAgentException("Unable to create the test workspace: " + e.getMessage(), e);
        }
        TestWorkspace workspace = new TestWorkspace(dir, commitId);

        exporter.export(workTree, commitId, dir);
        if (!Files.isRegularFile(dir.resolve("pom.xml"))) {
            release(workspace);
            throw new QAgentException("Only Maven projects are supported: no pom.xml at the root of the repository");
        }
        log.info("Workspace {} created at {}, compiling the project...", dir, commitId);
        MavenExecutor.Result build = maven.run(dir, settings.timeoutSeconds(), "test-compile");
        if (build.timedOut() || build.exitCode() != 0) {
            release(workspace);
            throw new QAgentException("The target project does not compile at " + commitId
                    + (build.timedOut() ? " (timeout)" : ":\n" + MavenOutputParser.truncate(MavenExecutor.errorLines(build.output()), 2000)));
        }
        return workspace;
    }

    @Override
    public TestRunResult run(TestWorkspace workspace, GeneratedTest test) {
        long start = System.currentTimeMillis();
        Path testFile = workspace.directory().resolve("src/test/java").resolve(test.relativePath());
        Path reports = workspace.directory().resolve("target/surefire-reports");
        try {
            MavenExecutor.writeTest(workspace.directory(), test);
            MavenExecutor.deleteRecursively(reports);

            MavenExecutor.Result result = maven.run(workspace.directory(), settings.timeoutSeconds(), "test",
                    "-Dtest=" + MavenExecutor.testPattern(test),
                    "-Dsurefire.failIfNoSpecifiedTests=false",
                    "-DfailIfNoTests=false");
            long duration = System.currentTimeMillis() - start;

            if (result.timedOut()) {
                return new TestRunResult(RunOutcome.ERROR, 0, List.of(),
                        "Timeout after " + settings.timeoutSeconds() + " s (infinite loop or blocked test?)", duration);
            }
            if (MavenOutputParser.isCompilationFailure(result.output())) {
                return new TestRunResult(RunOutcome.COMPILE_ERROR, 0, List.of(),
                        MavenOutputParser.compileErrors(result.output(), test.relativePath(), test.content()), duration,
                        MavenOutputParser.parseCompileErrors(result.output(), test.relativePath()));
            }
            List<Path> reportFiles = reportsOf(reports, test);
            if (reportFiles.isEmpty()) {
                if (result.exitCode() == 0) {
                    return new TestRunResult(RunOutcome.TESTS_FAILED, 0, List.of(),
                            "No test was executed. Check that the class is named " + test.testClassName()
                                    + ", is in package " + test.packageName()
                                    + " and that test methods use org.junit.jupiter.api.Test.", duration);
                }
                return new TestRunResult(RunOutcome.ERROR, 0, List.of(),
                        MavenOutputParser.truncate(MavenExecutor.errorLines(result.output()), MAX_FEEDBACK), duration);
            }
            TestRunResult run = readReports(reportFiles, duration, test);
            if (run.outcome() == RunOutcome.PASSED && run.testsRun() == 0) {
                // Un test qui ne s'execute pas ne prouve rien : jamais PASSED
                return new TestRunResult(RunOutcome.TESTS_FAILED, 0, List.of(),
                        "No test was executed. Check that test methods use org.junit.jupiter.api.Test "
                                + "and are not all disabled.", duration);
            }
            return run;
        } catch (IOException e) {
            return new TestRunResult(RunOutcome.ERROR, 0, List.of(), "I/O error: " + e.getMessage(),
                    System.currentTimeMillis() - start);
        } finally {
            try {
                Files.deleteIfExists(testFile);
            } catch (IOException e) {
                log.warn("Unable to delete {}: {}", testFile, e.getMessage());
            }
        }
    }

    @Override
    public TestRunResult runWithPatchedSource(TestWorkspace workspace, GeneratedTest test, String sourcePath,
                                              String patchedSource) {
        Path file = workspace.directory().resolve(sourcePath).normalize();
        if (!file.startsWith(workspace.directory().normalize()) || !Files.isRegularFile(file)) {
            return new TestRunResult(RunOutcome.ERROR, 0, List.of(), "No file " + sourcePath + " in the workspace", 0);
        }
        String original;
        try {
            original = Files.readString(file, StandardCharsets.UTF_8);
            Files.writeString(file, patchedSource, StandardCharsets.UTF_8);
        } catch (IOException e) {
            return new TestRunResult(RunOutcome.ERROR, 0, List.of(), "I/O error: " + e.getMessage(), 0);
        }
        try {
            return run(workspace, test);
        } finally {
            try {
                // Fichier plus recent que sa classe compilee : Maven le recompile a la prochaine execution
                Files.writeString(file, original, StandardCharsets.UTF_8);
            } catch (IOException e) {
                log.warn("Unable to restore {}: {}", file, e.getMessage());
            }
        }
    }

    @Override
    public void release(TestWorkspace workspace) {
        try {
            MavenExecutor.deleteRecursively(workspace.directory());
        } catch (IOException e) {
            log.warn("Unable to delete workspace {}: {}", workspace.directory(), e.getMessage());
        }
    }

    /** Rapports Surefire de la classe et de ses classes @Nested (TEST-com.x.FooTest$Inner.xml). */
    private static List<Path> reportsOf(Path reports, GeneratedTest test) throws IOException {
        String main = "TEST-" + test.qualifiedTestClassName();
        if (!Files.isDirectory(reports)) {
            return List.of();
        }
        try (Stream<Path> files = Files.list(reports)) {
            return files.filter(f -> {
                String name = f.getFileName().toString();
                return name.equals(main + ".xml") || name.startsWith(main + "$") && name.endsWith(".xml");
            }).sorted().toList();
        }
    }

    private TestRunResult readReports(List<Path> reportFiles, long duration, GeneratedTest test) {
        Set<String> failing = new LinkedHashSet<>();
        List<TestFailure> failures = new ArrayList<>();
        StringBuilder feedback = new StringBuilder();
        int run = 0;
        for (Path report : reportFiles) {
            try (InputStream in = Files.newInputStream(report)) {
                DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
                factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
                NodeList cases = factory.newDocumentBuilder().parse(in).getElementsByTagName("testcase");
                run += readCases(cases, test, failing, failures, feedback);
            } catch (Exception e) {
                return new TestRunResult(RunOutcome.ERROR, 0, List.of(),
                        "Unreadable Surefire report " + report.getFileName() + ": " + e.getMessage(), duration);
            }
        }
        RunOutcome outcome = failing.isEmpty() ? RunOutcome.PASSED : RunOutcome.TESTS_FAILED;
        return new TestRunResult(outcome, run, new ArrayList<>(failing),
                MavenOutputParser.truncate(feedback.toString(), MAX_FEEDBACK), duration, List.of(), failures);
    }

    /** @return nombre de cas executes (hors cas ignores) */
    private static int readCases(NodeList cases, GeneratedTest test, Set<String> failing, List<TestFailure> failures,
                                 StringBuilder feedback) {
        int run = 0;
        for (int i = 0; i < cases.getLength(); i++) {
            Element testCase = (Element) cases.item(i);
            if (testCase.getElementsByTagName("skipped").getLength() > 0) {
                continue;
            }
            run++;
            Element problem = firstChild(testCase, "failure", "error");
            if (problem == null) {
                continue;
            }
            String name = testCase.getAttribute("name");
            String method = MavenOutputParser.methodName(name);
            String message = problem.getAttribute("type") + ": " + problem.getAttribute("message").strip();
            String frames = MavenOutputParser.relevantFrames(problem.getTextContent(),
                    test.qualifiedTestClassName(), test.content());
            failing.add(method);
            failures.add(new TestFailure(method, message, frames));
            feedback.append("- ").append(name).append(" : ").append(message).append('\n')
                    .append(frames).append('\n');
        }
        return run;
    }

    private static Element firstChild(Element parent, String... names) {
        for (String name : names) {
            NodeList list = parent.getElementsByTagName(name);
            if (list.getLength() > 0) {
                return (Element) list.item(0);
            }
        }
        return null;
    }

}
