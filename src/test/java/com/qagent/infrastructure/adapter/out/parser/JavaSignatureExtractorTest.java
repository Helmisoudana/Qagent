/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.infrastructure.adapter.out.parser;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class JavaSignatureExtractorTest {

    private final JavaSignatureExtractor extractor = new JavaSignatureExtractor();

    @Test
    void should_summarize_a_simple_enum_on_one_line() {
        String code = """
                package com.demo.domain;
                /** Type de compte. */
                public enum CompteType { COURANT, EPARGNE }
                """;

        assertThat(extractor.signature("com.demo.domain.CompteType", code)).contains("""
                // com.demo.domain.CompteType
                /** Type de compte. */
                public enum CompteType { COURANT, EPARGNE }
                """);
    }

    @Test
    void should_keep_public_api_and_constants_and_hide_bodies_and_private_members() {
        String code = """
                package com.demo.domain;
                import java.math.BigDecimal;
                @Entity
                public class Compte extends Base implements Comparable<Compte> {
                    public static final BigDecimal LIMITE = new BigDecimal("100");
                    private BigDecimal solde = BigDecimal.ZERO;
                    protected Compte() { }
                    public Compte(String iban, CompteType type) { this.iban = iban; }
                    public void crediter(BigDecimal montant) { solde = solde.add(montant); }
                    private void secret() { }
                    public BigDecimal getSolde() { return solde; }
                }
                """;

        String signature = extractor.signature("com.demo.domain.Compte", code).orElseThrow();

        assertThat(signature)
                .contains("@Entity")
                .contains("public class Compte extends Base implements Comparable<Compte> {")
                .contains("public static final BigDecimal LIMITE = new BigDecimal(\"100\");")
                .contains("protected Compte();")
                .contains("public Compte(String iban, CompteType type);")
                .contains("public void crediter(BigDecimal montant);")
                .contains("public BigDecimal getSolde();")
                .doesNotContain("solde.add")
                .doesNotContain("secret")
                .doesNotContain("private BigDecimal solde");
    }

    @Test
    void should_show_record_components_and_enum_with_methods() {
        String record = "package d; public record Money(long cents, String currency) { public Money plus(Money o) { return o; } }";
        String richEnum = "package d; public enum Level { LOW, HIGH; public boolean isHigh() { return this == HIGH; } }";

        assertThat(extractor.signature("d.Money", record).orElseThrow())
                .contains("public record Money(long cents, String currency) {")
                .contains("public Money plus(Money o);");
        assertThat(extractor.signature("d.Level", richEnum).orElseThrow())
                .contains("LOW, HIGH;")
                .contains("public boolean isHigh();");
    }

    @Test
    void should_list_imports_wildcards_and_referenced_type_names() {
        String code = """
                package com.demo.service;
                import com.demo.domain.Compte;
                import com.demo.exception.*;
                import static java.util.Objects.requireNonNull;
                class Svc {
                    Compte c;
                    void f() { if (CompteType.COURANT == null) throw new OperationInvalideException("x"); }
                }
                """;

        assertThat(extractor.imports(code)).containsExactly("com.demo.domain.Compte");
        assertThat(extractor.wildcardImports(code)).containsExactly("com.demo.exception");
        assertThat(extractor.referencedTypeNames(code)).contains("Compte", "CompteType", "OperationInvalideException");
    }

    @Test
    void should_build_a_specification_with_full_javadoc_and_without_implementation() {
        String code = """
                package d;
                /**
                 * Calcule les interets.
                 * Exemple : 1000 EUR a 3 % pendant 73 jours = 6.00 EUR.
                 */
                public class Interets {
                    /** Retourne 0 si le solde est negatif. */
                    public BigDecimal interets(BigDecimal solde, int jours) { return solde.multiply(BigDecimal.valueOf(jours / 365)); }
                    private void hidden() { }
                }
                """;

        String spec = extractor.specification("d.Interets", code).orElseThrow();

        assertThat(spec)
                .contains(" * Exemple : 1000 EUR a 3 % pendant 73 jours = 6.00 EUR.")
                .contains("    /**\n     * Retourne 0 si le solde est negatif.\n     */\n")
                .contains("public BigDecimal interets(BigDecimal solde, int jours);")
                .doesNotContain("jours / 365")
                .doesNotContain("hidden");
    }

    @Test
    void should_return_empty_for_unparsable_code() {
        assertThat(extractor.signature("x.Broken", "class Broken {")).isEmpty();
        assertThat(extractor.imports("class Broken {")).isEmpty();
    }
}
