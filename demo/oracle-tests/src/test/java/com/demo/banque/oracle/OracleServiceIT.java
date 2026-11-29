package com.demo.banque.oracle;

import com.demo.banque.domain.Compte;
import com.demo.banque.domain.CompteType;
import com.demo.banque.exception.OperationInvalideException;
import com.demo.banque.service.CompteService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Oracle (verite terrain) : chaque test echoue sur la version buggee
 * et passe une fois le bug corrige. A NE PAS donner a QAgent.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class OracleServiceIT {

    private static final String IBAN_1 = "FR7630006000011234567890189";
    private static final String IBAN_2 = "GB82WEST12345698765432";
    private static final String IBAN_3 = "DE89370400440532013000";

    @Autowired
    CompteService service;

    @Autowired
    MockMvc mvc;

    @Test
    void B1_retrait_qui_atteint_exactement_la_limite_de_decouvert_autorise() {
        Compte c = service.ouvrirCompte("Alice", IBAN_1, CompteType.COURANT, new BigDecimal("100"));
        service.deposer(c.getId(), new BigDecimal("100"));
        // retrait 198.02 -> frais 1 % = 1.98 -> total 200.00 -> solde 100 - 200 = -100.00 = limite exacte
        assertThatCode(() -> service.retirer(c.getId(), new BigDecimal("198.02"))).doesNotThrowAnyException();
        assertThat(service.consulter(c.getId()).getSolde()).isEqualByComparingTo("-100.00");
    }

    @Test
    void B3_virement_vers_le_meme_compte_refuse_meme_pour_un_grand_id() {
        Long source = Long.valueOf(1000L);
        Long destination = Long.valueOf(1000L);
        assertThatThrownBy(() -> service.virer(source, destination, BigDecimal.TEN))
                .isInstanceOf(OperationInvalideException.class);
    }

    @Test
    void B6_depot_de_zero_refuse() {
        Compte c = service.ouvrirCompte("Bob", IBAN_2, CompteType.COURANT, null);
        assertThatThrownBy(() -> service.deposer(c.getId(), BigDecimal.ZERO))
                .isInstanceOf(OperationInvalideException.class);
    }

    @Test
    void B7_mouvements_n_superieur_au_nombre_de_mouvements_retourne_tout() {
        Compte c = service.ouvrirCompte("Carol", IBAN_3, CompteType.COURANT, null);
        service.deposer(c.getId(), BigDecimal.TEN);
        assertThat(service.derniersMouvements(c.getId(), 10)).hasSize(1);
    }

    @Test
    void B8_virement_de_zero_virgule_zero_zero_refuse() {
        Compte a = service.ouvrirCompte("Alice", IBAN_1, CompteType.COURANT, null);
        Compte b = service.ouvrirCompte("Bob", IBAN_2, CompteType.COURANT, null);
        assertThatThrownBy(() -> service.virer(a.getId(), b.getId(), new BigDecimal("0.00")))
                .isInstanceOf(OperationInvalideException.class);
    }

    @Test
    void B9_compte_inexistant_renvoie_404() throws Exception {
        mvc.perform(get("/api/comptes/999999")).andExpect(status().isNotFound());
    }
}
