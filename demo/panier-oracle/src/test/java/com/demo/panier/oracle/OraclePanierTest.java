package com.demo.panier.oracle;

import com.demo.panier.Article;
import com.demo.panier.CalculateurRemise;
import com.demo.panier.Panier;
import com.demo.panier.ValidateurCodePromo;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Tests de reference (verite terrain) : un test par bug, ecrits d'apres la Javadoc. Reserves a l'evaluation. */
class OraclePanierTest {

    @Test
    void B1_remise_de_5_pourcent_a_exactement_100_euros() {
        assertThat(new CalculateurRemise().remise(new BigDecimal("100.00"))).isEqualByComparingTo("5.00");
    }

    @Test
    void B2_quantite_zero_refusee() {
        Panier panier = new Panier();
        assertThatThrownBy(() -> panier.ajouter(new Article("stylo", new BigDecimal("1.50")), 0))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void B3_total_tient_compte_des_quantites() {
        Panier panier = new Panier();
        panier.ajouter(new Article("stylo", new BigDecimal("1.50")), 3);
        panier.ajouter(new Article("cahier", new BigDecimal("4.00")), 1);
        assertThat(panier.total()).isEqualByComparingTo("8.50");
    }

    @Test
    void B4_code_promo_insensible_a_la_casse() {
        assertThat(new ValidateurCodePromo().estValide("promo123")).isTrue();
    }
}
