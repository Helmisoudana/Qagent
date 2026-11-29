/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.domain.model;

import java.util.List;
import java.util.Set;

/**
 * Faits extraits de la declaration principale d'un fichier Java.
 *
 * @param annotations        noms simples des annotations du type (ex. "Service", "RestController")
 * @param supertypes         noms simples des types etendus ou implementes (ex. "JpaRepository")
 * @param concreteMethods    nombre de methodes avec un corps (hors main)
 * @param springBootMain     vrai si le type contient un main qui appelle SpringApplication.run
 */
public record JavaTypeInfo(
        String packageName,
        String className,
        DeclarationKind declaration,
        Set<String> annotations,
        List<String> supertypes,
        int concreteMethods,
        boolean springBootMain) {

    public JavaTypeInfo {
        annotations = Set.copyOf(annotations);
        supertypes = List.copyOf(supertypes);
    }
}
