/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.infrastructure.adapter.out.build;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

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
            [ERROR]   symbol:   class CompteType
            [ERROR]   location: class com.demo.banque.service.CalculateurFraisTest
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
    void should_truncate_long_text() {
        assertThat(MavenOutputParser.truncate("abcdef", 3)).isEqualTo("abc\n... (truncated)");
        assertThat(MavenOutputParser.truncate("abc", 3)).isEqualTo("abc");
    }
}
