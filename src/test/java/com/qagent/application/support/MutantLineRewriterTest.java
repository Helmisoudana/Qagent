/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.application.support;

import com.qagent.domain.model.SurvivingMutant;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class MutantLineRewriterTest {

    private static SurvivingMutant mutant(String mutator, String description) {
        return new SurvivingMutant("m", 1, "org.pitest.mutationtest.engine.gregor.mutators." + mutator, description, "SURVIVED");
    }

    @Test
    void should_rebuild_the_boundary_mutant_of_bug_b5() {
        String line = "        if (normalise.length() <= LONGUEUR_MIN || normalise.length() > LONGUEUR_MAX) {";

        // deux comparaisons sur la ligne : ambigu sans information de plus
        assertThat(MutantLineRewriter.rewrite(line, mutant("ConditionalsBoundaryMutator", "changed conditional boundary")))
                .isEmpty();
        assertThat(MutantLineRewriter.rewrite("        if (normalise.length() <= LONGUEUR_MIN) {",
                mutant("ConditionalsBoundaryMutator", "changed conditional boundary")))
                .contains("        if (normalise.length() < LONGUEUR_MIN) {");
    }

    @Test
    void should_give_one_variant_per_operator_for_the_real_b5_line() {
        String line = "        if (normalise.length() <= LONGUEUR_MIN || normalise.length() > LONGUEUR_MAX) {";

        assertThat(MutantLineRewriter.rewriteAll(line, mutant("ConditionalsBoundaryMutator", "changed conditional boundary")))
                .containsExactly(
                        "        if (normalise.length() < LONGUEUR_MIN || normalise.length() > LONGUEUR_MAX) {",
                        "        if (normalise.length() <= LONGUEUR_MIN || normalise.length() >= LONGUEUR_MAX) {");
    }

    @Test
    void should_rebuild_the_math_mutant_of_bug_b4() {
        String line = "        BigDecimal prorata = BigDecimal.valueOf(jours / 365);";

        assertThat(MutantLineRewriter.rewrite(line, mutant("MathMutator", "Replaced integer division with multiplication")))
                .contains("        BigDecimal prorata = BigDecimal.valueOf(jours * 365);");
    }

    @Test
    void should_rebuild_negated_conditionals() {
        assertThat(MutantLineRewriter.rewrite("if (soldeApres.compareTo(limite) <= 0) {",
                mutant("NegateConditionalsMutator", "negated conditional")))
                .contains("if (soldeApres.compareTo(limite) > 0) {");
        assertThat(MutantLineRewriter.rewrite("if (type == CompteType.EPARGNE) {",
                mutant("NegateConditionalsMutator", "negated conditional")))
                .contains("if (type != CompteType.EPARGNE) {");
    }

    @Test
    void should_rebuild_return_value_mutants() {
        assertThat(MutantLineRewriter.rewrite("        return mod == 1;",
                mutant("BooleanTrueReturnValsMutator", "replaced boolean return with true for x/Iban::estValide")))
                .contains("        return true;");
        assertThat(MutantLineRewriter.rewrite("    return total;",
                mutant("PrimitiveReturnsMutator", "replaced int return with 0 for x/Fees::fee")))
                .contains("    return 0;");
    }

    @Test
    void should_ignore_generics_and_unknown_mutators() {
        assertThat(MutantLineRewriter.rewrite("List<String> names = new ArrayList<>();",
                mutant("ConditionalsBoundaryMutator", "changed conditional boundary"))).isEmpty();
        assertThat(MutantLineRewriter.rewrite("compte.debiter(total);",
                mutant("VoidMethodCallMutator", "removed call to Compte::debiter"))).isEmpty();
        assertThat(MutantLineRewriter.rewrite("", mutant("MathMutator", "Replaced integer division with multiplication")))
                .isEmpty();
    }
}
