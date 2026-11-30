/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.infrastructure.adapter.out.build;

import com.qagent.domain.exception.QAgentException;
import com.qagent.domain.model.AgentMode;
import com.qagent.domain.model.AgentRole;
import com.qagent.domain.model.GeneratedTest;
import com.qagent.domain.model.RunOutcome;
import com.qagent.domain.model.SourceKind;
import com.qagent.domain.model.SourceUnit;
import com.qagent.domain.model.TestRunResult;
import com.qagent.domain.model.TestType;
import com.qagent.domain.model.TestWorkspace;
import com.qagent.infrastructure.adapter.out.git.JGitTreeExporter;
import com.qagent.infrastructure.config.QAgentProperties;
import org.eclipse.jgit.api.Git;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** Lance le vrai Maven sur un mini projet (necessite mvn dans le PATH et le depot Maven local). */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class MavenTestRunnerIT {

    private static final String POM = """
            <project xmlns="http://maven.apache.org/POM/4.0.0">
              <modelVersion>4.0.0</modelVersion>
              <groupId>t</groupId><artifactId>mini</artifactId><version>1</version>
              <properties>
                <maven.compiler.release>17</maven.compiler.release>
                <project.build.sourceEncoding>UTF-8</project.build.sourceEncoding>
              </properties>
              <dependencies>
                <dependency>
                  <groupId>org.junit.jupiter</groupId><artifactId>junit-jupiter</artifactId>
                  <version>5.10.5</version><scope>test</scope>
                </dependency>
              </dependencies>
              <build><plugins><plugin>
                <groupId>org.apache.maven.plugins</groupId><artifactId>maven-surefire-plugin</artifactId>
                <version>3.2.5</version>
              </plugin></plugins></build>
            </project>
            """;
    private static final String FEES = """
            package demo;
            /** Fees are 1 % of the amount, capped at 5. */
            public class Fees {
                public int fee(int amount) { return amount / 100; }
            }
            """;
    private static final SourceUnit SOURCE = new SourceUnit("src/main/java/demo/Fees.java", "demo", "Fees", FEES,
            SourceKind.OTHER, true);

    @TempDir
    static Path temp;

    private MavenTestRunner runner;
    private TestWorkspace workspace;
    private String commit;

    @BeforeAll
    void createProjectAndWorkspace() throws Exception {
        assumeTrue(mavenAvailable(), "mvn is not in the PATH");
        Path repo = temp.resolve("repo");
        commit = commitProject(repo, Map.of("pom.xml", POM, "src/main/java/demo/Fees.java", FEES));

        QAgentProperties.Execution execution = new QAgentProperties.Execution(true, 3, 300, null,
                temp.resolve("workspaces").toString());
        QAgentProperties properties = properties(execution);
        runner = new MavenTestRunner(properties, new JGitTreeExporter(), new MavenExecutor(properties));
        workspace = runner.prepare(repo, commit);
    }

    @AfterAll
    void releaseWorkspace() {
        if (workspace != null) {
            runner.release(workspace);
            assertThat(workspace.directory()).doesNotExist();
        }
    }

    private static GeneratedTest test(String body) {
        String code = """
                package demo;
                import org.junit.jupiter.api.Test;
                import org.junit.jupiter.params.ParameterizedTest;
                import org.junit.jupiter.params.provider.ValueSource;
                import static org.junit.jupiter.api.Assertions.assertEquals;
                class FeesTest {
                %s
                }
                """.formatted(body);
        return GeneratedTest.of(SOURCE, TestType.UNIT, code, List.of(AgentRole.GENERALIST));
    }

    @Test
    void should_export_the_commit_into_an_isolated_workspace() {
        assertThat(workspace.directory().resolve("pom.xml")).exists();
        assertThat(workspace.directory().resolve("src/main/java/demo/Fees.java")).exists();
        assertThat(workspace.directory().resolve(".git")).doesNotExist();
        assertThat(workspace.commitId()).isEqualTo(commit);
    }

    @Test
    void should_report_passed_when_all_tests_pass() {
        TestRunResult result = runner.run(workspace, test("@Test void should_take_one_percent() { assertEquals(1, new Fees().fee(100)); }"));

        assertThat(result.outcome()).isEqualTo(RunOutcome.PASSED);
        assertThat(result.testsRun()).isEqualTo(1);
        assertThat(workspace.directory().resolve("src/test/java/demo/FeesTest.java")).doesNotExist();
    }

    @Test
    void should_report_compile_errors_with_the_faulty_line() {
        TestRunResult result = runner.run(workspace, test("@Test void t() { Missing m = new Missing(); }"));

        assertThat(result.outcome()).isEqualTo(RunOutcome.COMPILE_ERROR);
        assertThat(result.feedback()).contains("Line 7: @Test void t() { Missing m = new Missing(); }")
                .contains("cannot find symbol").contains("class Missing");
    }

    @Test
    void should_report_failing_methods_and_assertion_messages() {
        TestRunResult result = runner.run(workspace, test("""
                @Test void should_take_one_percent() { assertEquals(1, new Fees().fee(100)); }
                @Test void should_cap_at_five() { assertEquals(5, new Fees().fee(1000)); }
                @ParameterizedTest @ValueSource(ints = {2000, 100}) void should_never_exceed_five(int a) {
                    assertEquals(true, new Fees().fee(a) <= 5);
                }
                """));

        assertThat(result.outcome()).isEqualTo(RunOutcome.TESTS_FAILED);
        assertThat(result.testsRun()).isEqualTo(4);
        assertThat(result.failingTests()).containsExactlyInAnyOrder("should_cap_at_five", "should_never_exceed_five");
        assertThat(result.feedback()).contains("expected: <5> but was: <10>");
    }

    @Test
    void should_run_and_report_the_tests_of_nested_classes() {
        // Essai 20 : les methodes des classes @Nested n'etaient pas executees et le test etait classe PASSED (0 tests).
        TestRunResult result = runner.run(workspace, test("""
                @Test void should_take_one_percent() { assertEquals(1, new Fees().fee(100)); }
                @org.junit.jupiter.api.Nested class Cap {
                    @Test void should_cap_at_five() { assertEquals(5, new Fees().fee(1000)); }
                }
                """));

        assertThat(result.outcome()).isEqualTo(RunOutcome.TESTS_FAILED);
        assertThat(result.testsRun()).isEqualTo(2);
        assertThat(result.failingTests()).containsExactly("should_cap_at_five");
        assertThat(result.feedback()).contains("expected: <5> but was: <10>");
    }

    @Test
    void should_never_report_passed_when_no_test_ran() {
        TestRunResult result = runner.run(workspace, test("@org.junit.jupiter.api.Disabled @Test void off() { }"));

        assertThat(result.outcome()).isEqualTo(RunOutcome.TESTS_FAILED);
        assertThat(result.testsRun()).isZero();
        assertThat(result.feedback()).contains("No test was executed");
    }

    @Test
    void should_run_a_test_against_a_patched_source_then_restore_the_original() throws Exception {
        GeneratedTest cap = test("@Test void should_cap_at_five() { assertEquals(5, new Fees().fee(1000)); }");
        String fixed = FEES.replace("return amount / 100;", "return Math.min(5, amount / 100);");

        TestRunResult patched = runner.runWithPatchedSource(workspace, cap, SOURCE.relativePath(), fixed);
        TestRunResult original = runner.run(workspace, cap);

        assertThat(patched.outcome()).isEqualTo(RunOutcome.PASSED);
        assertThat(original.outcome()).isEqualTo(RunOutcome.TESTS_FAILED);
        assertThat(workspace.directory().resolve(SOURCE.relativePath())).content().isEqualTo(FEES);
    }

    @Test
    void should_refuse_to_patch_a_file_outside_the_workspace() {
        TestRunResult result = runner.runWithPatchedSource(workspace, test("@Test void t() { }"),
                "../outside/Fees.java", FEES);

        assertThat(result.outcome()).isEqualTo(RunOutcome.ERROR);
    }

    @Test
    void should_report_when_no_test_was_executed() {
        TestRunResult result = runner.run(workspace, test("void notATest() { }"));

        assertThat(result.outcome()).isEqualTo(RunOutcome.TESTS_FAILED);
        assertThat(result.failingTests()).isEmpty();
        assertThat(result.feedback()).contains("No test was executed");
    }

    @Test
    void should_refuse_a_project_that_does_not_compile() throws Exception {
        Path broken = temp.resolve("broken");
        String brokenCommit = commitProject(broken, Map.of("pom.xml", POM,
                "src/main/java/demo/Fees.java", "package demo; public class Fees { oops }"));

        assertThatThrownBy(() -> runner.prepare(broken, brokenCommit))
                .isInstanceOf(QAgentException.class)
                .hasMessageContaining("does not compile");
    }

    @Test
    void should_refuse_a_project_without_pom() throws Exception {
        Path noPom = temp.resolve("no-pom");
        String noPomCommit = commitProject(noPom, Map.of("build.gradle", "plugins {}"));

        assertThatThrownBy(() -> runner.prepare(noPom, noPomCommit))
                .isInstanceOf(QAgentException.class)
                .hasMessageContaining("Only Maven projects");
    }

    private static String commitProject(Path repo, Map<String, String> files) throws Exception {
        try (Git git = Git.init().setDirectory(repo.toFile()).call()) {
            for (Map.Entry<String, String> f : files.entrySet()) {
                Path file = repo.resolve(f.getKey());
                Files.createDirectories(file.getParent());
                Files.writeString(file, f.getValue());
            }
            git.add().addFilepattern(".").call();
            return git.commit().setMessage("init").setAuthor("T", "t@t").setCommitter("T", "t@t")
                    .setSign(false).call().getName();
        }
    }

    private static QAgentProperties properties(QAgentProperties.Execution execution) {
        return new QAgentProperties(AgentMode.SINGLE,
                new QAgentProperties.Ollama("http://localhost:11434", "m", 5, 0, 1, 100),
                new QAgentProperties.Output("out"), execution,
                new QAgentProperties.Quality(false, false, 0, 0, 600, "0.8.12", "1.17.0", "1.2.1"), Map.of(), null, null);
    }

    private static boolean mavenAvailable() {
        String cmd = System.getProperty("os.name", "").toLowerCase().contains("win") ? "mvn.cmd" : "mvn";
        try {
            return new ProcessBuilder(cmd, "-v").redirectErrorStream(true).start().waitFor() == 0;
        } catch (Exception e) {
            return false;
        }
    }
}
