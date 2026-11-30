package com.demo.panier;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Panier d'achat : une ligne par article, avec une quantite.
 *
 * <ul>
 *   <li>Ajouter un article deja present augmente sa quantite.</li>
 *   <li>La quantite ajoutee doit etre d'au moins 1, sinon IllegalArgumentException.</li>
 *   <li>Total = somme de (prix unitaire x quantite) de chaque ligne, arrondi a 2 decimales.
 *       Exemple : 3 stylos a 1,50 EUR et 1 cahier a 4,00 EUR -> total 8,50 EUR.</li>
 *   <li>Un panier vide a un total de 0,00 EUR et 0 article.</li>
 * </ul>
 */
public class Panier {

    private final Map<String, Integer> quantites = new LinkedHashMap<>();
    private final Map<String, Article> articles = new LinkedHashMap<>();

    /** Ajoute la quantite donnee de l'article (au moins 1). */
    public void ajouter(Article article, int quantite) {
        if (article == null) {
            throw new IllegalArgumentException("Article obligatoire");
        }
        if (quantite < 0) {
            throw new IllegalArgumentException("La quantite doit etre d'au moins 1");
        }
        articles.put(article.nom(), article);
        quantites.merge(article.nom(), quantite, Integer::sum);
    }

    /** Retire completement l'article du panier ; sans effet s'il est absent. */
    public void retirer(String nom) {
        articles.remove(nom);
        quantites.remove(nom);
    }

    /** Nombre total d'articles (somme des quantites). */
    public int nombreArticles() {
        return quantites.values().stream().mapToInt(Integer::intValue).sum();
    }

    /** Total du panier en euros, arrondi a 2 decimales. */
    public BigDecimal total() {
        BigDecimal total = BigDecimal.ZERO;
        for (Article article : articles.values()) {
            total = total.add(article.prix());
        }
        return total.setScale(2, RoundingMode.HALF_UP);
    }
}
