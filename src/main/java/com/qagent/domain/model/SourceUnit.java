/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.domain.model;

/**
 * @param dependencies signatures des types du projet utilises par cette classe (constantes d'enum,
 *                     constructeurs, methodes), pour que l'IA les utilise correctement ; vide si aucun
 */
public record SourceUnit(String relativePath, String packageName, String className, String content,
                         SourceKind kind, boolean testable, String dependencies) {

    public SourceUnit {
        dependencies = dependencies == null ? "" : dependencies;
    }

    public SourceUnit(String relativePath, String packageName, String className, String content,
                      SourceKind kind, boolean testable) {
        this(relativePath, packageName, className, content, kind, testable, "");
    }
}
