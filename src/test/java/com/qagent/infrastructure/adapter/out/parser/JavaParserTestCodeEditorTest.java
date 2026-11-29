/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.infrastructure.adapter.out.parser;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class JavaParserTestCodeEditorTest {

    private static final String CODE = """
            /*
             * Auteur : helmi soudana / QAgent
             */
            package demo;

            import org.junit.jupiter.api.Test;

            class FeesTest {

                private final Fees fees = new Fees();

                @Test
                void should_keep() {
                    // garde la mise en forme
                    assertEquals(1, fees.fee(100));
                }

                @ParameterizedTest
                @CsvSource({"10, 0.10", "50, 0.50"})
                void should_remove(int amount, String expected) {
                    assertEquals(expected, fees.fee(amount));
                }

                private int helper() { return 1; }
            }
            """;

    private final JavaParserTestCodeEditor editor = new JavaParserTestCodeEditor();

    @Test
    void should_remove_only_the_given_test_methods_and_preserve_the_rest() {
        String result = editor.removeTestMethods(CODE, Set.of("should_remove")).orElseThrow();

        assertThat(result)
                .doesNotContain("should_remove")
                .doesNotContain("@CsvSource")
                .contains("Auteur : helmi soudana / QAgent")
                .contains("        // garde la mise en forme\n")
                .contains("void should_keep()")
                .contains("private int helper()")
                .contains("private final Fees fees = new Fees();");
    }

    @Test
    void should_refuse_to_remove_every_test_method() {
        assertThat(editor.removeTestMethods(CODE, Set.of("should_keep", "should_remove"))).isEmpty();
    }

    @Test
    void should_ignore_non_test_methods_and_unknown_names() {
        String result = editor.removeTestMethods(CODE, Set.of("helper", "unknown")).orElseThrow();

        assertThat(result).contains("private int helper()").contains("should_remove");
    }

    @Test
    void should_extract_the_source_of_one_method_with_its_annotations() {
        assertThat(editor.methodSource(CODE, "should_remove")).get().asString()
                .contains("@ParameterizedTest")
                .contains("@CsvSource")
                .contains("void should_remove(int amount, String expected)")
                .doesNotContain("should_keep");
        assertThat(editor.methodSource(CODE, "unknown")).isEmpty();
    }

    @Test
    void should_return_empty_when_code_does_not_parse() {
        assertThat(editor.removeTestMethods("class Broken {", Set.of("x"))).isEmpty();
    }
}
