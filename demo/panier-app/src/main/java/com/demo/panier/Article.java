package com.demo.panier;

import java.math.BigDecimal;

/**
 * Article du catalogue.
 *
 * @param nom  nom de l'article, non vide
 * @param prix prix unitaire en euros, positif ou nul
 */
public record Article(String nom, BigDecimal prix) {

    public Article {
        if (nom == null || nom.isBlank()) {
            throw new IllegalArgumentException("Le nom est obligatoire");
        }
        if (prix == null || prix.signum() < 0) {
            throw new IllegalArgumentException("Le prix doit etre positif ou nul");
        }
    }
}
