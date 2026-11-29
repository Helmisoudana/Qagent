/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.infrastructure.adapter.out.parser;

import com.qagent.application.port.out.TestRepairPort.Repair;
import com.qagent.domain.model.CompileError;
import com.qagent.domain.model.SourceKind;
import com.qagent.domain.model.SourceUnit;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class JavaParserTestRepairerTest {

    private static final SourceUnit FRAIS = new SourceUnit(
            "src/main/java/com/demo/banque/service/CalculateurFrais.java",
            "com.demo.banque.service", "CalculateurFrais", """
            package com.demo.banque.service;
            import com.demo.banque.domain.CompteType;
            import java.math.BigDecimal;
            public class CalculateurFrais {
                static final BigDecimal FRAIS_MIN_COURANT = new BigDecimal("1.00");
                private static final BigDecimal SECRET = BigDecimal.ONE;
                public BigDecimal fraisRetrait(BigDecimal montant, CompteType type) { return montant; }
            }
            """, SourceKind.COMPONENT, true,
            "// com.demo.banque.domain.CompteType\npublic enum CompteType { COURANT, EPARGNE }");

    private final JavaParserTestRepairer repairer = new JavaParserTestRepairer();

    private static CompileError missing(int line, String symbol) {
        return new CompileError(line, "cannot find symbol", symbol);
    }

    @Test
    void should_add_missing_imports_like_in_the_real_7b_test() {
        String test = """
                package com.demo.banque.service;

                import org.junit.jupiter.api.Test;

                class CalculateurFraisTest {
                    @Test
                    void t() {
                        BigDecimal montant = new BigDecimal("100.00");
                        CompteType type = CompteType.COURANT;
                    }
                }
                """;

        Repair repair = repairer.repair(test, List.of(missing(8, "class BigDecimal"), missing(8, "class BigDecimal"),
                missing(9, "variable CompteType")), FRAIS).orElseThrow();

        assertThat(repair.repairs()).containsExactly("import java.math.BigDecimal",
                "import com.demo.banque.domain.CompteType");
        assertThat(repair.code())
                .contains("import java.math.BigDecimal;")
                .contains("import com.demo.banque.domain.CompteType;")
                .contains("        BigDecimal montant = new BigDecimal(\"100.00\");");
    }

    @Test
    void should_add_static_imports_for_assertion_and_mockito_methods() {
        String test = """
                package com.demo.banque.service;
                class T {
                    void t() { assertThat(1).isEqualTo(1); assertEquals(1, 1); when(null); }
                }
                """;

        Repair repair = repairer.repair(test, List.of(missing(3, "method assertThat(int)"),
                missing(3, "method assertEquals(int,int)"), missing(3, "method when(<nulltype>)")), FRAIS).orElseThrow();

        assertThat(repair.code())
                .contains("import static org.assertj.core.api.Assertions.assertThat;")
                .contains("import static org.junit.jupiter.api.Assertions.assertEquals;")
                .contains("import static org.mockito.Mockito.when;");
    }

    @Test
    void should_prefix_constants_of_the_class_under_test() {
        String test = """
                package com.demo.banque.service;
                class T {
                    void t() { Object o = FRAIS_MIN_COURANT; }
                }
                """;

        Repair repair = repairer.repair(test, List.of(missing(3, "variable FRAIS_MIN_COURANT")), FRAIS).orElseThrow();

        assertThat(repair.code()).contains("Object o = CalculateurFrais.FRAIS_MIN_COURANT;");
        assertThat(repair.repairs()).containsExactly("CalculateurFrais.FRAIS_MIN_COURANT");
    }

    @Test
    void should_not_prefix_private_constants_nor_names_declared_in_the_test() {
        String test = """
                package com.demo.banque.service;
                class T {
                    static final int FRAIS_MIN_COURANT = 1;
                    void t() { Object a = SECRET; Object b = FRAIS_MIN_COURANT; }
                }
                """;

        Optional<Repair> repair = repairer.repair(test, List.of(missing(4, "variable SECRET"),
                missing(4, "variable FRAIS_MIN_COURANT")), FRAIS);

        assertThat(repair).isEmpty();
    }

    @Test
    void should_not_duplicate_existing_imports_nor_import_same_package_classes() {
        String test = """
                package com.demo.banque.service;
                import java.math.*;
                import static org.mockito.Mockito.*;
                class T { void t() { BigDecimal x; when(null); CalculateurFrais c; } }
                """;

        Optional<Repair> repair = repairer.repair(test, List.of(missing(4, "class BigDecimal"),
                missing(4, "method when(<nulltype>)"), missing(4, "class CalculateurFrais")), FRAIS);

        assertThat(repair).isEmpty();
    }

    @Test
    void should_return_empty_for_unknown_symbols_other_errors_or_unparsable_code() {
        String test = "package p; class T { void t() { mockCollaborator.someMethod(); } }";

        assertThat(repairer.repair(test, List.of(missing(1, "method someMethod()")), FRAIS)).isEmpty();
        assertThat(repairer.repair(test, List.of(new CompileError(1, "incompatible types", "")), FRAIS)).isEmpty();
        assertThat(repairer.repair("class Broken {", List.of(missing(1, "class BigDecimal")), FRAIS)).isEmpty();
        assertThat(repairer.repair(test, List.of(), FRAIS)).isEmpty();
    }
}
