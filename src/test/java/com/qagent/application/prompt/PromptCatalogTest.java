/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.application.prompt;

import com.qagent.domain.model.SourceKind;
import com.qagent.domain.model.SourceUnit;
import com.qagent.domain.model.TestType;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.assertj.core.api.Assertions.assertThat;

class PromptCatalogTest {

    private static final SourceUnit SOURCE = new SourceUnit("src/main/java/x/Promo.java", "x", "Promo",
            "class Promo { boolean ok(String c) { return c.matches(\"PROMO\\d{3}\"); } }", SourceKind.OTHER, true);

    @ParameterizedTest
    @EnumSource(TestType.class)
    void should_ask_writers_for_a_specification_oracle_examples_and_exact_limits(TestType type) {
        // Demo panier : le test attendait false pour "promo123" (copie du code) et ne testait pas la quantite 0.
        String prompt = PromptCatalog.testPrompt(SOURCE, type, null, "");

        assertThat(prompt).contains("NEVER from what").contains("the implementation does")
                .contains("Test EVERY example written in the specification")
                .contains("Test EVERY limit of every rule exactly");
    }
}
