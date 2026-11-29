/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.application.support;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class JudgeVerdictTest {

    @Test
    void should_read_verdict_on_first_line_and_reason_on_second() {
        assertThat(JudgeVerdict.parse("CODE\nThe Javadoc says fees are capped at 5.00."))
                .contains(new JudgeVerdict(true, "The Javadoc says fees are capped at 5.00."));
        assertThat(JudgeVerdict.parse("TEST\nThe minimum fee is 1.00, not 0.10."))
                .contains(new JudgeVerdict(false, "The minimum fee is 1.00, not 0.10."));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "**CODE** - the cap is missing | true | the cap is missing",
            "Test. The expected value is wrong | false | The expected value is wrong",
            "Answer: CODE | true | Answer:"
    })
    void should_accept_common_formats(String answer, boolean codeIsWrong, String reason) {
        assertThat(JudgeVerdict.parse(answer)).contains(new JudgeVerdict(codeIsWrong, reason));
    }

    @Test
    void should_find_the_word_later_when_first_line_has_none() {
        assertThat(JudgeVerdict.parse("Let me think.\nThe CODE is wrong.")).get()
                .extracting(JudgeVerdict::codeIsWrong).isEqualTo(true);
    }

    @Test
    void should_read_the_quote_line_and_keep_the_reason_separate() {
        String answer = """
                CODE
                QUOTE: "Exemples valides : FR76 3000 6000 0112 3456 7890 189, NO93 8601 1117 947."
                The Norwegian example of the specification is refused by the code.
                """;

        assertThat(JudgeVerdict.parse(answer)).contains(new JudgeVerdict(true,
                "Exemples valides : FR76 3000 6000 0112 3456 7890 189, NO93 8601 1117 947.",
                "The Norwegian example of the specification is refused by the code."));
    }

    @Test
    void should_read_a_numbered_quote_without_label_like_the_real_7b_answer() {
        String answer = """
                CODE
                2. "interets = solde x (tauxAnnuelPourcent / 100) x (jours / 365)"
                3. The code returns 0.00 instead of 6.00.
                """;

        assertThat(JudgeVerdict.parse(answer)).contains(new JudgeVerdict(true,
                "interets = solde x (tauxAnnuelPourcent / 100) x (jours / 365)",
                "3. The code returns 0.00 instead of 6.00."));
    }

    @Test
    void should_accept_markdown_around_the_quote_label() {
        assertThat(JudgeVerdict.parse("TEST\n**Quote**: `Le resultat est arrondi a 2 decimales`\nwrong rounding"))
                .contains(new JudgeVerdict(false, "Le resultat est arrondi a 2 decimales", "wrong rounding"));
    }

    @Test
    void should_return_empty_without_verdict() {
        assertThat(JudgeVerdict.parse("I am not sure.")).isEmpty();
        assertThat(JudgeVerdict.parse(" ")).isEmpty();
        assertThat(JudgeVerdict.parse(null)).isEmpty();
    }
}
