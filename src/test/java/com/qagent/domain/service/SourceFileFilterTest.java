/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.domain.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class SourceFileFilterTest {

    private static final String FRAIS = "src/main/java/com/demo/banque/service/CalculateurFrais.java";

    @ParameterizedTest
    @CsvSource({
            "src/main/java/com/x/Foo.java, true",
            "module/src/main/java/com/x/Foo.java, true",
            "src\\main\\java\\com\\x\\Foo.java, true",
            "src/test/java/com/x/FooTest.java, false",
            "src/main/resources/application.yml, false",
            "src/main/kotlin/Foo.kt, false"
    })
    void should_keep_only_production_java_files(String path, boolean expected) {
        assertThat(SourceFileFilter.isCandidate(path)).isEqualTo(expected);
    }

    @Test
    void should_not_be_candidate_when_path_is_null() {
        assertThat(SourceFileFilter.isCandidate(null)).isFalse();
    }

    @Test
    void should_match_everything_when_no_pattern() {
        assertThat(SourceFileFilter.matchesAny(FRAIS, List.of())).isTrue();
        assertThat(SourceFileFilter.matchesAny(FRAIS, null)).isTrue();
    }

    @ParameterizedTest
    @CsvSource({
            "CalculateurFrais.java, true",
            "Calculateur*.java, true",
            "Calculateur?rais.java, true",
            "CompteService.java, false",
            "**/CalculateurFrais.java, true",
            "**/service/*.java, true",
            "**/web/**, false",
            "src/main/java/**/service/**, true",
            "src/main/java/*/CalculateurFrais.java, false",
            "src/main/java/com/demo/banque/service/CalculateurFrais.java, true"
    })
    void should_match_glob_patterns(String pattern, boolean expected) {
        assertThat(SourceFileFilter.matchesAny(FRAIS, List.of(pattern))).isEqualTo(expected);
    }

    @Test
    void should_match_when_any_pattern_matches_and_ignore_blank_patterns() {
        assertThat(SourceFileFilter.matchesAny(FRAIS, List.of(" ", "Compte*.java", "*Frais.java"))).isTrue();
        assertThat(SourceFileFilter.matchesAny(FRAIS, List.of(" "))).isFalse();
    }

    @Test
    void should_treat_regex_characters_literally() {
        assertThat(SourceFileFilter.matchesAny("src/main/java/a/Foo$Bar.java", List.of("Foo$Bar.java"))).isTrue();
        assertThat(SourceFileFilter.matchesAny("src/main/java/a/FooXjava", List.of("Foo.java"))).isFalse();
    }
}
