/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.infrastructure.adapter.out.build;

import com.qagent.domain.model.CompileError;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class MavenOutputParserTest {

    private static final String TEST_PATH = "com/demo/banque/service/CalculateurFraisTest.java";
    private static final String CODE = """
            package com.demo.banque.service;
            class CalculateurFraisTest {
                void t() {
                    CompteType type = CompteType.COURANT;
                }
            }
            """;
    private static final String OUTPUT = """
            [ERROR] COMPILATION ERROR :
            [ERROR] /C:/tmp/ws/src/test/java/com/demo/banque/service/CalculateurFraisTest.java:[4,9] cannot find symbol
            [ERROR] /C:/tmp/ws/src/test/java/com/demo/banque/service/OtherTest.java:[1,1] unrelated
            [ERROR] Failed to execute goal org.apache.maven.plugins:maven-compiler-plugin:3.13.0:testCompile: Compilation failure
            [ERROR] /C:/tmp/ws/src/test/java/com/demo/banque/service/CalculateurFraisTest.java:[4,9] cannot find symbol
            [ERROR]   symbol:   class CompteType
            [ERROR]   location: class com.demo.banque.service.CalculateurFraisTest
            """;

    @Test
    void should_detect_compilation_failure() {
        assertThat(MavenOutputParser.isCompilationFailure(OUTPUT)).isTrue();
        assertThat(MavenOutputParser.isCompilationFailure("[ERROR] Tests run: 3, Failures: 1")).isFalse();
    }

    @Test
    void should_extract_test_file_errors_with_code_line_and_details_without_duplicates() {
        String errors = MavenOutputParser.compileErrors(OUTPUT, TEST_PATH, CODE);

        assertThat(errors).isEqualTo("""
                Line 4: CompteType type = CompteType.COURANT;
                  error: cannot find symbol
                  symbol: class CompteType
                  location: class com.demo.banque.service.CalculateurFraisTest""");
    }

    @Test
    void should_parse_structured_compile_errors_of_the_test_file_only() {
        List<CompileError> errors = MavenOutputParser.parseCompileErrors(OUTPUT, TEST_PATH);

        assertThat(errors).containsExactly(new CompileError(4, "cannot find symbol", "class CompteType"));
        assertThat(errors.get(0).symbolKind()).isEqualTo("class");
        assertThat(errors.get(0).symbolName()).isEqualTo("CompteType");
    }

    @Test
    void should_fall_back_to_raw_error_lines_when_test_file_is_not_involved() {
        String errors = MavenOutputParser.compileErrors(OUTPUT, "com/x/NotThere.java", CODE);

        assertThat(errors).contains("OtherTest.java").contains("COMPILATION ERROR");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "should_x | should_x",
            "should_x(BigDecimal, Class)[2] | should_x",
            "should_x()[1] | should_x",
            "[1] 0.00 | ''"
    })
    void should_strip_parameters_from_test_case_names(String raw, String expected) {
        assertThat(MavenOutputParser.methodName(raw)).isEqualTo(expected);
    }

    @Test
    void should_keep_test_lines_with_code_and_project_frames_but_drop_framework_frames() {
        String stack = """
                org.opentest4j.AssertionFailedError: expected: <0.10> but was: <1.00>
                	at org.junit.jupiter.api.AssertionFailureBuilder.build(AssertionFailureBuilder.java:151)
                	at org.junit.jupiter.api.Assertions.assertEquals(Assertions.java:1145)
                	at com.demo.banque.service.CalculateurFrais.fraisRetrait(CalculateurFrais.java:36)
                	at com.demo.banque.service.CalculateurFraisTest.should_x(CalculateurFraisTest.java:4)
                	at java.base/java.lang.reflect.Method.invoke(Method.java:569)
                	at com.demo.banque.service.CalculateurFraisTest.should_x(CalculateurFraisTest.java:4)
                """;

        String frames = MavenOutputParser.relevantFrames(stack, "com.demo.banque.service.CalculateurFraisTest", CODE);

        assertThat(frames).isEqualTo(
                "    at com.demo.banque.service.CalculateurFrais.fraisRetrait(CalculateurFrais.java:36)\n"
                        + "    at CalculateurFraisTest line 4: CompteType type = CompteType.COURANT;");
    }

    @Test
    void should_truncate_long_text() {
        assertThat(MavenOutputParser.truncate("abcdef", 3)).isEqualTo("abc\n... (truncated)");
        assertThat(MavenOutputParser.truncate("abc", 3)).isEqualTo("abc");
    }
}
