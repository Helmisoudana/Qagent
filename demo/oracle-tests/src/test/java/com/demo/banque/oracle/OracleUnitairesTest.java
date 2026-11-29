package com.demo.banque.oracle;

import com.demo.banque.domain.CompteType;
import com.demo.banque.service.CalculateurFrais;
import com.demo.banque.service.CalculateurInterets;
import com.demo.banque.service.ValidateurIban;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Oracle (verite terrain) : chaque test echoue sur la version buggee
 * et passe une fois le bug corrige. A NE PAS donner a QAgent.
 */
class OracleUnitairesTest {

    @Test
    void B2_frais_courant_plafonnes_a_5_euros() {
        assertThat(new CalculateurFrais().fraisRetrait(new BigDecimal("1000.00"), CompteType.COURANT))
                .isEqualByComparingTo("5.00");
    }

    @Test
    void B4_interets_calcules_au_prorata_des_jours() {
        assertThat(new CalculateurInterets().interets(new BigDecimal("1000"), new BigDecimal("3"), 73))
                .isEqualByComparingTo("6.00");
    }

    @Test
    void B5_iban_norvegien_de_15_caracteres_valide() {
        assertThat(new ValidateurIban().estValide("NO93 8601 1117 947")).isTrue();
    }
}
