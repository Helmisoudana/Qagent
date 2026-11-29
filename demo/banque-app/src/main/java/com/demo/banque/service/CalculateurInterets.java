package com.demo.banque.service;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;

/**
 * Calcule les interets simples d'un compte epargne.
 *
 * <p>Regles metier :
 * <ul>
 *   <li>interets = solde x (tauxAnnuelPourcent / 100) x (jours / 365)</li>
 *   <li>Le resultat est arrondi a 2 decimales (HALF_UP).</li>
 *   <li>Un solde nul ou negatif ne rapporte rien : resultat 0.00.</li>
 *   <li>Un nombre de jours negatif ou un taux negatif leve une IllegalArgumentException.</li>
 * </ul>
 * Exemple : 1000 EUR a 3 % pendant 73 jours = 6.00 EUR.
 */
@Component
public class CalculateurInterets {

    private static final BigDecimal CENT = new BigDecimal("100");

    public BigDecimal interets(BigDecimal solde, BigDecimal tauxAnnuelPourcent, int jours) {
        if (jours < 0) {
            throw new IllegalArgumentException("Le nombre de jours ne peut pas etre negatif");
        }
        if (tauxAnnuelPourcent == null || tauxAnnuelPourcent.signum() < 0) {
            throw new IllegalArgumentException("Le taux doit etre positif");
        }
        if (solde == null || solde.signum() <= 0) {
            return BigDecimal.ZERO.setScale(2);
        }
        BigDecimal taux = tauxAnnuelPourcent.divide(CENT, MathContext.DECIMAL64);
        BigDecimal prorata = BigDecimal.valueOf(jours / 365);
        return solde.multiply(taux).multiply(prorata).setScale(2, RoundingMode.HALF_UP);
    }
}
