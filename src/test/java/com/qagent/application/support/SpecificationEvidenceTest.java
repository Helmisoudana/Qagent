/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.application.support;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class SpecificationEvidenceTest {

    /** Specification reelle de ValidateurIban, telle qu'elle est envoyee au JUGE. */
    private static final String IBAN_SPEC = """
            /**
             * Valide un IBAN selon la norme ISO 13616.
             *
             * <p>Regles :
             * <ol>
             * <li>Les espaces sont ignores et la casse n'a pas d'importance.</li>
             * <li>Longueur comprise entre 15 (Norvege) et 34 caracteres inclus.</li>
             * </ol>
             * Exemples valides : FR76 3000 6000 0112 3456 7890 189, NO93 8601 1117 947.
             */
            public class ValidateurIban {
                public boolean estValide(String iban);
            }
            """;

    @ParameterizedTest
    @ValueSource(strings = {
            "Longueur comprise entre 15 (Norvege) et 34 caracteres inclus.",
            "\"longueur comprise entre 15 (norvege) et 34 caracteres inclus\"",
            "Exemples valides : FR76 3000 6000 0112 3456 7890 189, NO93 8601 1117 947",
            "Les espaces sont   ignores et la casse n'a pas d'importance"
    })
    void should_find_quotes_copied_from_the_specification(String quote) {
        assertThat(SpecificationEvidence.quoteFound(quote, IBAN_SPEC)).isTrue();
    }

    @Test
    void should_accept_a_quote_with_a_missing_word_when_most_words_match() {
        assertThat(SpecificationEvidence.quoteFound("Longueur comprise entre 15 et 34 caracteres inclus", IBAN_SPEC)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "An IBAN must have exactly 27 characters.",
            "Les IBAN norvegiens sont refuses",
            "15",
            ""
    })
    void should_reject_invented_paraphrased_or_too_short_quotes(String quote) {
        assertThat(SpecificationEvidence.quoteFound(quote, IBAN_SPEC)).isFalse();
    }

    @Test
    void should_find_an_example_of_the_specification_used_by_the_test() {
        String method = """
                @Test
                void estValide_validNorway() {
                    assertThat(validateur.estValide("NO93 8601 1117 947")).isTrue();
                }
                """;

        assertThat(SpecificationEvidence.literalInSpecification(method, IBAN_SPEC)).contains("NO93 8601 1117 947");
    }

    @Test
    void should_find_an_example_of_the_specification_inside_a_csv_source_row() {
        String method = """
                @ParameterizedTest
                @CsvSource({"FR76 3000 6000 0112 3456 7890 188, false", "NO93 8601 1117 947, true"})
                void estValide_validIban(String iban, boolean expected) {
                    assertThat(validateur.estValide(iban)).isEqualTo(expected);
                }
                """;

        assertThat(SpecificationEvidence.literalInSpecification(method, IBAN_SPEC)).contains("NO93 8601 1117 947");
    }

    @Test
    void should_not_count_a_valid_example_of_the_specification_tested_as_invalid() {
        // Faux positif reel de l'essai 17 : l'exemple valide de la specification teste avec isFalse().
        String method = """
                @Test
                void estValide_tooShort_shouldReturnFalse() {
                    String iban = "FR76 3000 6000 0112 3456 7890 189";
                    boolean result = validateurIban.estValide(iban);
                    assertThat(result).isFalse();
                }
                """;

        assertThat(SpecificationEvidence.literalInSpecification(method, IBAN_SPEC)).isEmpty();
    }

    @Test
    void should_not_count_a_valid_example_in_a_csv_row_expecting_false() {
        String method = """
                @CsvSource({"NO93 8601 1117 947, false"})
                void t(String iban, boolean expected) { assertThat(v.estValide(iban)).isEqualTo(expected); }
                """;

        assertThat(SpecificationEvidence.literalInSpecification(method, IBAN_SPEC)).isEmpty();
    }

    @Test
    void should_read_the_polarity_of_the_specification_sentence_and_of_the_test() {
        String spec = SpecificationEvidence.normalize("Exemples invalides : XX00 1111 2222. Exemples valides : NO93 8601 1117 947.");

        assertThat(SpecificationEvidence.polarityOfSentence(spec, "xx00 1111 2222"))
                .isEqualTo(SpecificationEvidence.Polarity.NEGATIVE);
        assertThat(SpecificationEvidence.polarityOfSentence(spec, "no93 8601 1117 947"))
                .isEqualTo(SpecificationEvidence.Polarity.POSITIVE);
        assertThat(SpecificationEvidence.polarityOfTest("assertTrue(x); assertFalse(y);"))
                .isEqualTo(SpecificationEvidence.Polarity.UNKNOWN);
        assertThat(SpecificationEvidence.polarityOfTest("assertThrows(E.class, () -> f());"))
                .isEqualTo(SpecificationEvidence.Polarity.NEGATIVE);
        assertThat(SpecificationEvidence.polarityOfRow("NO93 8601 1117 947, true"))
                .isEqualTo(SpecificationEvidence.Polarity.POSITIVE);
    }

    @Test
    void should_ignore_short_literals_and_literals_absent_from_the_specification() {
        String method = """
                void t() {
                    assertThat(validateur.estValide("FR76 3000 6000 0112 3456 7890 188")).isFalse();
                    assertThat(validateur.estValide("FR76")).isFalse();
                }
                """;

        assertThat(SpecificationEvidence.literalInSpecification(method, IBAN_SPEC)).isEmpty();
        assertThat(SpecificationEvidence.literalInSpecification(null, IBAN_SPEC)).isEmpty();
    }
}
