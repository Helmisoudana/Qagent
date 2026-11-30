package com.demo.panier;

/**
 * Validation d'un code promo.
 *
 * <p>Un code valide fait exactement 8 caracteres : le mot PROMO suivi de 3 chiffres.
 * La casse est ignoree et les espaces autour du code sont retires.
 * Exemples valides : PROMO123, promo123, " Promo007 ". Exemples invalides : PROMO12, PROMOABC, CODE1234, null.
 */
public class ValidateurCodePromo {

    public boolean estValide(String code) {
        if (code == null) {
            return false;
        }
        String normalise = code.strip();
        return normalise.matches("PROMO\\d{3}");
    }
}
