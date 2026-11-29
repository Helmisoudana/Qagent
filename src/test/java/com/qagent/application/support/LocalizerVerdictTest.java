/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.application.support;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class LocalizerVerdictTest {

    @Test
    void should_read_mutant_verdict_with_quote_and_reason() {
        String answer = """
                MUTANT
                QUOTE: "Longueur comprise entre 15 (Norvege) et 34 caracteres inclus."
                With <= a 15 character IBAN is refused, the mutant accepts it.
                """;

        assertThat(LocalizerVerdict.parse(answer)).contains(new LocalizerVerdict(true,
                "Longueur comprise entre 15 (Norvege) et 34 caracteres inclus.",
                "With <= a 15 character IBAN is refused, the mutant accepts it."));
    }

    @Test
    void should_read_original_and_same_as_not_a_bug() {
        assertThat(LocalizerVerdict.parse("ORIGINAL\nQUOTE: \"Un montant nul leve une exception.\"\nok"))
                .get().extracting(LocalizerVerdict::mutantIsCorrect).isEqualTo(false);
        assertThat(LocalizerVerdict.parse("SAME\nthe specification says nothing"))
                .get().extracting(LocalizerVerdict::mutantIsCorrect).isEqualTo(false);
    }

    @Test
    void should_read_a_quote_without_label() {
        assertThat(LocalizerVerdict.parse("MUTANT\n\"interets = solde x (tauxAnnuelPourcent / 100) x (jours / 365)\"\nx"))
                .get().extracting(LocalizerVerdict::quote)
                .isEqualTo("interets = solde x (tauxAnnuelPourcent / 100) x (jours / 365)");
    }

    @Test
    void should_return_empty_without_verdict() {
        assertThat(LocalizerVerdict.parse("I do not know")).isEmpty();
        assertThat(LocalizerVerdict.parse(null)).isEmpty();
    }
}
