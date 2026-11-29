/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.domain.service;

import com.qagent.domain.model.DeclarationKind;
import com.qagent.domain.model.JavaTypeInfo;
import com.qagent.domain.model.SourceKind;

import java.util.Set;

/** Regles de classification et de selection des classes a tester, a partir des faits extraits du code. */
public final class SourceClassifier {

    private static final Set<String> SPRING_REPOSITORIES =
            Set.of("JpaRepository", "CrudRepository", "PagingAndSortingRepository", "ListCrudRepository");

    private SourceClassifier() {
    }

    public static SourceKind classify(JavaTypeInfo type) {
        Set<String> a = type.annotations();
        if (a.contains("RestController") || a.contains("Controller") || a.contains("ControllerAdvice")
                || a.contains("RestControllerAdvice")) {
            return SourceKind.CONTROLLER;
        }
        if (a.contains("Service")) {
            return SourceKind.SERVICE;
        }
        if (a.contains("Repository") || type.supertypes().stream().anyMatch(SPRING_REPOSITORIES::contains)) {
            return SourceKind.REPOSITORY;
        }
        if (a.contains("Entity")) {
            return SourceKind.ENTITY;
        }
        if (a.contains("Configuration")) {
            return SourceKind.CONFIGURATION;
        }
        if (a.contains("Component")) {
            return SourceKind.COMPONENT;
        }
        String name = type.className();
        if (name.endsWith("Adapter")) {
            return SourceKind.ADAPTER;
        }
        if (name.endsWith("UseCase") || name.endsWith("Port")) {
            return SourceKind.PORT;
        }
        return SourceKind.OTHER;
    }

    /**
     * Une classe merite des tests si elle contient au moins une methode avec un corps.
     * Exclus : annotations, classe main Spring Boot, interfaces sans methode default,
     * classes sans logique (exceptions avec seulement des constructeurs, records sans methode...).
     */
    public static boolean isTestable(JavaTypeInfo type) {
        if (type.declaration() == DeclarationKind.ANNOTATION || type.springBootMain()) {
            return false;
        }
        return type.concreteMethods() > 0;
    }

    /** Fichiers qui ne declarent pas de type a tester. */
    public static boolean isIgnoredFile(String path) {
        return path.endsWith("package-info.java") || path.endsWith("module-info.java");
    }
}
