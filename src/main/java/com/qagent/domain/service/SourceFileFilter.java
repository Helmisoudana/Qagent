/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.domain.service;

public final class SourceFileFilter {

    private SourceFileFilter() {
    }

    /** Un fichier est candidat s'il s'agit d'une classe Java de production (src/main/java). */
    public static boolean isCandidate(String path) {
        if (path == null) {
            return false;
        }
        String normalized = path.replace('\\', '/');
        return normalized.endsWith(".java") && normalized.contains("src/main/java/");
    }
}
