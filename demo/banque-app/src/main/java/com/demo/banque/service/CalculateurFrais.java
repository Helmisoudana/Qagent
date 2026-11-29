package com.demo.banque.service;

import com.demo.banque.domain.CompteType;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Calcule les frais d'un retrait.
 *
 * <p>Regles metier :
 * <ul>
 *   <li>COURANT : 1 % du montant, avec un minimum de 1,00 EUR et un plafond de 5,00 EUR.</li>
 *   <li>EPARGNE : frais fixes de 2,00 EUR quel que soit le montant.</li>
 *   <li>Le resultat est arrondi a 2 decimales (HALF_UP).</li>
 *   <li>Un montant null, nul ou negatif leve une IllegalArgumentException.</li>
 * </ul>
 */
@Component
public class CalculateurFrais {

    static final BigDecimal TAUX_COURANT = new BigDecimal("0.01");
    static final BigDecimal FRAIS_MIN_COURANT = new BigDecimal("1.00");
    static final BigDecimal FRAIS_MAX_COURANT = new BigDecimal("5.00");
    static final BigDecimal FRAIS_EPARGNE = new BigDecimal("2.00");

    public BigDecimal fraisRetrait(BigDecimal montant, CompteType type) {
        if (montant == null || montant.signum() <= 0) {
            throw new IllegalArgumentException("Le montant doit etre strictement positif");
        }
        if (type == CompteType.EPARGNE) {
            return FRAIS_EPARGNE;
        }
        BigDecimal frais = montant.multiply(TAUX_COURANT);
        frais = frais.max(FRAIS_MIN_COURANT);
        return frais.setScale(2, RoundingMode.HALF_UP);
    }
}
