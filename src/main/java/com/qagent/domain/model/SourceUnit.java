/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.domain.model;

/**
 * @param dependencies  signatures des types du projet utilises par cette classe (constantes d'enum,
 *                      constructeurs, methodes), pour que l'IA les utilise correctement ; vide si aucun
 * @param specification specification de la classe : sa Javadoc et celle de ses methodes avec leurs signatures,
 *                      SANS l'implementation (sert de reference a l'agent JUGE) ; vide si inconnue
 */
public record SourceUnit(String relativePath, String packageName, String className, String content,
                         SourceKind kind, boolean testable, String dependencies, String specification) {

    public SourceUnit {
        dependencies = dependencies == null ? "" : dependencies;
        specification = specification == null ? "" : specification;
    }

    public SourceUnit(String relativePath, String packageName, String className, String content,
                      SourceKind kind, boolean testable, String dependencies) {
        this(relativePath, packageName, className, content, kind, testable, dependencies, "");
    }

    public SourceUnit(String relativePath, String packageName, String className, String content,
                      SourceKind kind, boolean testable) {
        this(relativePath, packageName, className, content, kind, testable, "", "");
    }
}
