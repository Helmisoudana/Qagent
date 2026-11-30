/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.infrastructure.adapter.out.build;

import com.qagent.domain.exception.QAgentException;
import com.qagent.domain.model.GeneratedTest;
import com.qagent.infrastructure.config.QAgentProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

/** Lance Maven dans la copie isolee du projet cible (mvnw du projet, sinon mvn du PATH). */
@Component
public class MavenExecutor {

    private static final Logger log = LoggerFactory.getLogger(MavenExecutor.class);
    private static final boolean WINDOWS = System.getProperty("os.name", "").toLowerCase().contains("win");

    private final String mavenCommand;

    public MavenExecutor(QAgentProperties properties) {
        this.mavenCommand = properties.execution().mavenCommand();
    }

    record Result(int exitCode, String output, boolean timedOut) {
    }

    Result run(Path dir, int timeoutSeconds, String... goals) {
        List<String> command = new ArrayList<>(List.of(executable(dir), "-B", "-q"));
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
            boolean finished = process.waitFor(timeoutSeconds, TimeUnit.SECONDS);
            if (!finished) {
                process.descendants().forEach(ProcessHandle::destroyForcibly);
                process.destroyForcibly();
            }
            reader.join(5000);
            return new Result(finished ? process.exitValue() : -1, output.toString(), !finished);
        } catch (IOException e) {
            throw new QAgentException("Unable to run Maven (" + command.get(0) + "): " + e.getMessage()
                    + ". Set qagent.execution.maven-command or add Maven to the PATH.", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new QAgentException("Interrupted while running Maven", e);
        }
    }

    private String executable(Path dir) {
        if (mavenCommand != null && !mavenCommand.isBlank()) {
            return mavenCommand;
        }
        Path wrapper = dir.resolve(WINDOWS ? "mvnw.cmd" : "mvnw");
        if (Files.isRegularFile(wrapper)) {
            return wrapper.toAbsolutePath().toString();
        }
        return WINDOWS ? "mvn.cmd" : "mvn";
    }

    /** Ecrit le fichier de test dans src/test/java de la copie isolee. */
    static Path writeTest(Path workspace, GeneratedTest test) throws IOException {
        Path testFile = workspace.resolve("src/test/java").resolve(test.relativePath());
        Files.createDirectories(testFile.getParent());
        Files.writeString(testFile, test.content(), StandardCharsets.UTF_8);
        return testFile;
    }

    /**
     * Motif Maven/PIT des tests d'une classe, classes {@code @Nested} comprises (com.x.FooTest et com.x.FooTest$Inner) :
     * avec le seul nom de la classe, Surefire n'execute pas les classes imbriquees (essai 20 : "PASSED, 0 tests").
     */
    static String testPattern(GeneratedTest test) {
        return test.qualifiedTestClassName() + "*";
    }

    static String errorLines(String output) {
        return String.join("\n", output.lines().filter(l -> l.startsWith("[ERROR]")).limit(40).toList());
    }

    static void deleteRecursively(Path dir) throws IOException {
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
