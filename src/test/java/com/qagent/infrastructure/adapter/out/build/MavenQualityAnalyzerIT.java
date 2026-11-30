/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.infrastructure.adapter.out.build;

import com.qagent.domain.model.AgentMode;
import com.qagent.domain.model.AgentRole;
import com.qagent.domain.model.CoverageResult;
import com.qagent.domain.model.GeneratedTest;
import com.qagent.domain.model.MutationResult;
import com.qagent.domain.model.SourceKind;
import com.qagent.domain.model.SourceUnit;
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
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** Lance vraiment JaCoCo et PIT par Maven sur un mini projet (necessite mvn et un acces au depot Maven). */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class MavenQualityAnalyzerIT {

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
                public int fee(int amount) {
                    if (amount < 0) {
                        throw new IllegalArgumentException("negative");
                    }
                    return amount / 100;
                }
            }
            """;
    private static final SourceUnit SOURCE = new SourceUnit("src/main/java/demo/Fees.java", "demo", "Fees", FEES,
            SourceKind.OTHER, true);

    @TempDir
    static Path temp;

    private MavenQualityAnalyzer analyzer;
    private MavenTestRunner runner;
    private TestWorkspace workspace;

    @BeforeAll
    void createWorkspace() throws Exception {
        assumeTrue(mavenAvailable(), "mvn is not in the PATH");
        Path repo = temp.resolve("repo");
        String commit;
        try (Git git = Git.init().setDirectory(repo.toFile()).call()) {
            Files.createDirectories(repo.resolve("src/main/java/demo"));
            Files.writeString(repo.resolve("pom.xml"), POM);
            Files.writeString(repo.resolve("src/main/java/demo/Fees.java"), FEES);
            git.add().addFilepattern(".").call();
            commit = git.commit().setMessage("init").setAuthor("T", "t@t").setCommitter("T", "t@t")
                    .setSign(false).call().getName();
        }
        QAgentProperties properties = new QAgentProperties(AgentMode.SINGLE,
                new QAgentProperties.Ollama("http://localhost:11434", "m", 5, 0, 1, 100),
                new QAgentProperties.Output("out"),
                new QAgentProperties.Execution(true, 3, 300, null, temp.resolve("ws").toString()),
                new QAgentProperties.Quality(true, true, 1, 0, 600, "0.8.12", "1.17.0", "1.2.1"), Map.of(), null, null);
        MavenExecutor maven = new MavenExecutor(properties);
        runner = new MavenTestRunner(properties, new JGitTreeExporter(), maven);
        analyzer = new MavenQualityAnalyzer(properties, maven);
        workspace = runner.prepare(repo, commit);
    }

    @AfterAll
    void release() {
        if (workspace != null) {
            runner.release(workspace);
        }
    }

    private static GeneratedTest test(String body) {
        return GeneratedTest.of(SOURCE, TestType.UNIT, """
                package demo;
                import org.junit.jupiter.api.Test;
                import static org.junit.jupiter.api.Assertions.*;
                class FeesTest {
                %s
                }
                """.formatted(body), List.of(AgentRole.GENERALIST));
    }

    @Test
    void should_measure_line_and_branch_coverage_of_the_class_under_test() {
        CoverageResult partial = analyzer.coverage(workspace,
                test("@Test void nominal() { assertEquals(1, new Fees().fee(100)); }"), SOURCE);

        assertThat(partial.linesTotal()).isGreaterThanOrEqualTo(3);
        assertThat(partial.linesCovered()).isLessThan(partial.linesTotal());
        assertThat(partial.branchesTotal()).isEqualTo(2);
        assertThat(partial.branchesCovered()).isEqualTo(1);
        assertThat(workspace.directory().resolve("src/test/java/demo/FeesTest.java")).doesNotExist();
    }

    @Test
    void should_score_mutants_and_list_the_survivors() throws Exception {
        MutationResult weak = analyzer.mutation(workspace,
                test("@Test void nominal() { assertTrue(new Fees().fee(100) >= 0); }"), SOURCE);
        MutationResult strong = analyzer.mutation(workspace, test("""
                @Test void nominal() { assertEquals(1, new Fees().fee(100)); assertEquals(0, new Fees().fee(0)); }
                @Test void negative() { assertThrows(IllegalArgumentException.class, () -> new Fees().fee(-1)); }
                """), SOURCE);

        assertThat(weak.total()).isPositive();
        assertThat(weak.survivors()).isNotEmpty();
        assertThat(weak.survivors()).allSatisfy(m -> assertThat(m.method()).isEqualTo("fee"));
        assertThat(strong.total()).isEqualTo(weak.total());
        assertThat(strong.killed()).isGreaterThan(weak.killed());
        assertThat(Files.readString(workspace.directory().resolve("pom.xml"))).contains("pitest-junit5-plugin");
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
