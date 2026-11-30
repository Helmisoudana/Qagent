package com.demo.panier;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Remise accordee selon le montant du panier :
 *
 * <ul>
 *   <li>moins de 50,00 EUR : pas de remise ;</li>
 *   <li>de 50,00 EUR a 100,00 EUR inclus : 5 % ;</li>
 *   <li>plus de 100,00 EUR : 10 %.</li>
 * </ul>
 * Exemples : 40,00 EUR -> 0,00 ; 50,00 EUR -> 2,50 ; 100,00 EUR -> 5,00 ; 200,00 EUR -> 20,00.
 * Le resultat est arrondi a 2 decimales. Un montant null ou negatif leve une IllegalArgumentException.
 */
public class CalculateurRemise {

    static final BigDecimal SEUIL_BAS = new BigDecimal("50.00");
    static final BigDecimal SEUIL_HAUT = new BigDecimal("100.00");
    static final BigDecimal TAUX_BAS = new BigDecimal("0.05");
    static final BigDecimal TAUX_HAUT = new BigDecimal("0.10");

    public BigDecimal remise(BigDecimal montant) {
        if (montant == null || montant.signum() < 0) {
            throw new IllegalArgumentException("Montant invalide");
        }
        BigDecimal taux;
        if (montant.compareTo(SEUIL_BAS) < 0) {
            taux = BigDecimal.ZERO;
        } else if (montant.compareTo(SEUIL_HAUT) >= 0) {
            taux = TAUX_HAUT;
        } else {
            taux = TAUX_BAS;
        }
        return montant.multiply(taux).setScale(2, RoundingMode.HALF_UP);
    }
}
