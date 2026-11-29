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
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

/**
 * Execute les tests avec Maven dans une copie isolee du projet cible :
 * {@code mvn test -Dtest=<classe>} puis lecture des rapports Surefire (target/surefire-reports).
 */
@Component
public class MavenTestRunner implements TestRunnerPort {

    private static final Logger log = LoggerFactory.getLogger(MavenTestRunner.class);
    private static final boolean WINDOWS = System.getProperty("os.name", "").toLowerCase().contains("win");
    private static final int MAX_FEEDBACK = 6000;

    private final QAgentProperties.Execution settings;
    private final JGitTreeExporter exporter;

    public MavenTestRunner(QAgentProperties properties, JGitTreeExporter exporter) {
        this.settings = properties.execution();
        this.exporter = exporter;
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
        CommandResult build = maven(dir, "test-compile");
        if (build.timedOut() || build.exitCode() != 0) {
            release(workspace);
            throw new QAgentException("The target project does not compile at " + commitId
                    + (build.timedOut() ? " (timeout)" : ":\n" + MavenOutputParser.truncate(errorLines(build.output()), 2000)));
        }
        return workspace;
    }

    @Override
    public TestRunResult run(TestWorkspace workspace, GeneratedTest test) {
        long start = System.currentTimeMillis();
        Path testFile = workspace.directory().resolve("src/test/java").resolve(test.relativePath());
        Path reports = workspace.directory().resolve("target/surefire-reports");
        try {
            Files.createDirectories(testFile.getParent());
            Files.writeString(testFile, test.content(), StandardCharsets.UTF_8);
            deleteRecursively(reports);

            CommandResult result = maven(workspace.directory(), "test",
                    "-Dtest=" + test.qualifiedTestClassName(),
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
            Path report = reports.resolve("TEST-" + test.qualifiedTestClassName() + ".xml");
            if (!Files.isRegularFile(report)) {
                if (result.exitCode() == 0) {
                    return new TestRunResult(RunOutcome.TESTS_FAILED, 0, List.of(),
                            "No test was executed. Check that the class is named " + test.testClassName()
                                    + ", is in package " + test.packageName()
                                    + " and that test methods use org.junit.jupiter.api.Test.", duration);
                }
                return new TestRunResult(RunOutcome.ERROR, 0, List.of(),
                        MavenOutputParser.truncate(errorLines(result.output()), MAX_FEEDBACK), duration);
            }
            return readReport(report, duration, test);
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
    public void release(TestWorkspace workspace) {
        try {
            deleteRecursively(workspace.directory());
        } catch (IOException e) {
            log.warn("Unable to delete workspace {}: {}", workspace.directory(), e.getMessage());
        }
    }

    private TestRunResult readReport(Path report, long duration, GeneratedTest test) {
        try (InputStream in = Files.newInputStream(report)) {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            NodeList cases = factory.newDocumentBuilder().parse(in).getElementsByTagName("testcase");

            Set<String> failing = new LinkedHashSet<>();
            List<TestFailure> failures = new ArrayList<>();
            StringBuilder feedback = new StringBuilder();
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
            RunOutcome outcome = failing.isEmpty() ? RunOutcome.PASSED : RunOutcome.TESTS_FAILED;
            return new TestRunResult(outcome, run, new ArrayList<>(failing),
                    MavenOutputParser.truncate(feedback.toString(), MAX_FEEDBACK), duration, List.of(), failures);
        } catch (Exception e) {
            return new TestRunResult(RunOutcome.ERROR, 0, List.of(), "Unreadable Surefire report: " + e.getMessage(), duration);
        }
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

    private static String errorLines(String output) {
        return String.join("\n", output.lines().filter(l -> l.startsWith("[ERROR]")).limit(40).toList());
    }

    private record CommandResult(int exitCode, String output, boolean timedOut) {
    }

    private CommandResult maven(Path dir, String... goals) {
        List<String> command = new ArrayList<>(List.of(mavenExecutable(dir), "-B", "-q"));
        command.addAll(List.of(goals));
        log.debug("Running {} in {}", command, dir);
        try {
            Process process = new ProcessBuilder(command).directory(dir.toFile()).redirectErrorStream(true).start();
            StringBuilder output = new StringBuilder();
            Thread reader = new Thread(() -> {
                try (InputStream in = process.getInputStream()) {
                    output.append(new String(in.readAllBytes(), StandardCharsets.UTF_8));
                } catch (IOException ignored) {
                    // le processus a ete arrete
                }
            });
            reader.start();
            boolean finished = process.waitFor(settings.timeoutSeconds(), TimeUnit.SECONDS);
            if (!finished) {
                process.descendants().forEach(ProcessHandle::destroyForcibly);
                process.destroyForcibly();
            }
            reader.join(5000);
            return new CommandResult(finished ? process.exitValue() : -1, output.toString(), !finished);
        } catch (IOException e) {
            throw new QAgentException("Unable to run Maven (" + command.get(0) + "): " + e.getMessage()
                    + ". Set qagent.execution.maven-command or add Maven to the PATH.", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new QAgentException("Interrupted while running Maven", e);
        }
    }

    private String mavenExecutable(Path dir) {
        if (settings.mavenCommand() != null && !settings.mavenCommand().isBlank()) {
            return settings.mavenCommand();
        }
        Path wrapper = dir.resolve(WINDOWS ? "mvnw.cmd" : "mvnw");
        if (Files.isRegularFile(wrapper)) {
            return wrapper.toAbsolutePath().toString();
        }
        return WINDOWS ? "mvn.cmd" : "mvn";
    }

    private static void deleteRecursively(Path dir) throws IOException {
        if (!Files.exists(dir)) {
            return;
        }
        try (Stream<Path> paths = Files.walk(dir)) {
            for (Path p : paths.sorted(Comparator.reverseOrder()).toList()) {
                p.toFile().setWritable(true);
                Files.deleteIfExists(p);
            }
        }
    }
}
