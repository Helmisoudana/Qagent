/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.infrastructure.adapter.out.filesystem;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.qagent.application.prompt.PromptCatalog;
import com.qagent.domain.model.AgentMode;
import com.qagent.domain.model.AgentRole;
import com.qagent.domain.model.GeneratedTest;
import com.qagent.domain.model.GenerationReport;
import com.qagent.domain.model.OutputContext;
import com.qagent.domain.model.SourceKind;
import com.qagent.domain.model.SourceUnit;
import com.qagent.domain.model.SuspectedBug;
import com.qagent.domain.model.TestFailure;
import com.qagent.domain.model.TestStatus;
import com.qagent.domain.model.TestType;
import com.qagent.infrastructure.config.QAgentProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class FileSystemTestOutputAdapterTest {

    private static final SourceUnit SOURCE = new SourceUnit("src/main/java/d/Fees.java", "d", "Fees",
            "/** Fees capped at 5. */ class Fees { int fee() { return 10; } }", SourceKind.OTHER, true, "",
            "/** Fees capped at 5. */\nclass Fees {\n    int fee();\n}");
    private static final OutputContext CONTEXT = new OutputContext("demo", "run1");

    @TempDir
    Path out;

    private FileSystemTestOutputAdapter adapter;
    private Path run;

    @BeforeEach
    void setUp() {
        QAgentProperties properties = new QAgentProperties(AgentMode.SINGLE,
                new QAgentProperties.Ollama("http://x", "m", 5, 0, 1, 100),
                new QAgentProperties.Output(out.toString()),
                new QAgentProperties.Execution(false, 0, 60, null, null),
                new QAgentProperties.Quality(false, false, 0, 0, 600, "0.8.12", "1.17.0", "1.2.1"), Map.of(), null, null);
        adapter = new FileSystemTestOutputAdapter(properties, new ObjectMapper());
        run = out.resolve("demo/run1");
    }

    private static GeneratedTest test(String content) {
        return GeneratedTest.of(SOURCE, TestType.UNIT, content, List.of(AgentRole.GENERALIST));
    }

    @Test
    void should_write_passing_test_to_unit_and_full_version_with_errors_to_review() throws Exception {
        GeneratedTest pruned = test("class FeesTest { kept }")
                .withExecution(TestStatus.PASSED, 1, List.of(), "", List.of(AgentRole.GENERALIST, AgentRole.FIXER))
                .withRemovedTests(List.of("should_x"), "class FeesTest { kept; should_x }", "- should_x : expected 5");

        adapter.writeTest(CONTEXT, pruned);

        assertThat(run.resolve("unit/src/test/java/d/FeesTest.java")).hasContent("class FeesTest { kept }");
        assertThat(run.resolve("unit/src/test/java/d/FeesTest.java.error.txt")).doesNotExist();
        assertThat(run.resolve("to-review/unit/src/test/java/d/FeesTest.java")).hasContent("class FeesTest { kept; should_x }");
        assertThat(run.resolve("to-review/unit/src/test/java/d/FeesTest.java.error.txt")).hasContent("- should_x : expected 5");
    }

    @Test
    void should_write_bug_revealing_test_to_suspected_bugs_and_list_it_in_the_report() throws Exception {
        GeneratedTest bug = test("class FeesTest { cap }").withExecution(TestStatus.SUSPECTED_BUG, 0,
                List.of(new SuspectedBug("should_cap", "fees are not capped")), "expected 5 but was 10",
                List.of(AgentRole.GENERALIST, AgentRole.JUDGE));

        adapter.writeTest(CONTEXT, bug);
        adapter.writeReport(CONTEXT, new GenerationReport("demo", Instant.EPOCH, AgentMode.SINGLE, 1, 1,
                List.of(bug), List.of(), run.toString()));

        assertThat(run.resolve("suspected-bugs/unit/src/test/java/d/FeesTest.java")).exists();
        assertThat(run.resolve("suspected-bugs/unit/src/test/java/d/FeesTest.java.error.txt")).hasContent("expected 5 but was 10");
        String markdown = Files.readString(run.resolve("report/qagent-report.md"));
        assertThat(markdown).contains("## Suspected bugs").contains("`Fees` - test `FeesTest.should_cap`: fees are not capped");
        String json = Files.readString(run.resolve("report/qagent-report.json"));
        assertThat(json).contains("\"SUSPECTED_BUG\" : 1").contains("GENERALIST", "JUDGE");
    }

    @Test
    void judge_prompt_should_show_the_specification_and_not_the_implementation() {
        String prompt = PromptCatalog.judgePrompt(SOURCE, "should_cap", "@Test void should_cap() {}",
                List.of(new TestFailure("should_cap", "AssertionFailedError: expected: <5> but was: <10>",
                        "at FeesTest line 3: assertEquals(5, fees.fee());")));

        assertThat(prompt)
                .contains("Fees capped at 5.")
                .contains("int fee();")
                .doesNotContain("return 10")
                .contains("expected: <5> but was: <10>")
                .contains("at FeesTest line 3")
                .contains("@Test void should_cap() {}");
    }
}
