/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.application.support;

import com.qagent.application.support.FixerVerdicts.Entry;
import com.qagent.application.support.FixerVerdicts.Verdict;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class FixerVerdictsTest {

    @Test
    void should_read_bug_and_test_error_lines_before_the_code_block() {
        String response = """
                VERDICT
                - should_cap_fees: BUG - fees are not capped at 5.00
                - should_reject_null: TEST_ERROR - "null" is a string
                ```java
                // - should_ignored: BUG - inside code, must be ignored
                class X {}
                ```
                """;

        assertThat(FixerVerdicts.parse(response))
                .containsEntry("should_cap_fees", new Entry(Verdict.BUG, "fees are not capped at 5.00"))
                .containsEntry("should_reject_null", new Entry(Verdict.TEST_ERROR, "\"null\" is a string"))
                .doesNotContainKey("should_ignored");
    }

    @Test
    void should_accept_common_markdown_variants() {
        String response = """
                **VERDICT**
                * `should_a()`: **BUG** - reason a
                - should_b : bug
                should_c = TEST_ERROR: reason c
                """;

        assertThat(FixerVerdicts.parse(response))
                .containsEntry("should_a", new Entry(Verdict.BUG, "reason a"))
                .containsEntry("should_b", new Entry(Verdict.BUG, ""))
                .containsEntry("should_c", new Entry(Verdict.TEST_ERROR, "reason c"));
    }

    @Test
    void should_return_nothing_without_verdict_section() {
        assertThat(FixerVerdicts.parse("```java\nclass X {}\n```")).isEmpty();
        assertThat(FixerVerdicts.parse(null)).isEmpty();
    }
}
