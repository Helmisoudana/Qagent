package com.demo.banque.service;

import org.springframework.stereotype.Component;

import java.math.BigInteger;

/**
 * Valide un IBAN selon la norme ISO 13616.
 *
 * <p>Regles :
 * <ol>
 *   <li>Les espaces sont ignores et la casse n'a pas d'importance.</li>
 *   <li>Longueur comprise entre 15 (Norvege) et 34 caracteres inclus.</li>
 *   <li>2 lettres (pays) puis 2 chiffres (cle), le reste en lettres ou chiffres.</li>
 *   <li>On deplace les 4 premiers caracteres a la fin, on remplace chaque lettre
 *       par un nombre (A = 10, B = 11, ..., Z = 35) : le nombre obtenu modulo 97 doit valoir 1.</li>
 *   <li>null ou chaine vide : invalide.</li>
 * </ol>
 * Exemples valides : FR76 3000 6000 0112 3456 7890 189, NO93 8601 1117 947.
 */
@Component
public class ValidateurIban {

    private static final int LONGUEUR_MIN = 15;
    private static final int LONGUEUR_MAX = 34;
    private static final BigInteger QUATRE_VINGT_DIX_SEPT = BigInteger.valueOf(97);

    public boolean estValide(String iban) {
        if (iban == null) {
            return false;
        }
        String normalise = iban.replace(" ", "").toUpperCase();
        if (normalise.length() <= LONGUEUR_MIN || normalise.length() > LONGUEUR_MAX) {
            return false;
        }
        if (!normalise.matches("[A-Z]{2}[0-9]{2}[A-Z0-9]+")) {
            return false;
        }
        String reorganise = normalise.substring(4) + normalise.substring(0, 4);
        StringBuilder chiffres = new StringBuilder();
        for (char c : reorganise.toCharArray()) {
            if (Character.isLetter(c)) {
                chiffres.append(c - 'A' + 10);
            } else {
                chiffres.append(c);
            }
        }
        return new BigInteger(chiffres.toString()).mod(QUATRE_VINGT_DIX_SEPT).intValue() == 1;
    }
}
