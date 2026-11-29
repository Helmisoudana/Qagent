/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.domain.model;

public record SourceUnit(String relativePath, String packageName, String className, String content,
                         SourceKind kind, boolean testable) {
}
