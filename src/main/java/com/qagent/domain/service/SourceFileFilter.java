/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.domain.service;

import java.util.List;
import java.util.regex.Pattern;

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

    /**
     * Vrai si aucun motif n'est donne ou si le chemin correspond a l'un des motifs.
     *
     * <p>Motifs de type glob, relatifs a la racine du depot : {@code *} (dans un dossier),
     * {@code **} (plusieurs dossiers), {@code ?} (un caractere). Un motif sans {@code /}
     * s'applique au seul nom du fichier : {@code CalculateurFrais.java} ou {@code Calculateur*.java}.
     */
    public static boolean matchesAny(String path, List<String> patterns) {
        if (patterns == null || patterns.isEmpty()) {
            return true;
        }
        String normalized = path.replace('\\', '/');
        String fileName = normalized.substring(normalized.lastIndexOf('/') + 1);
        for (String raw : patterns) {
            if (raw == null || raw.isBlank()) {
                continue;
            }
            String pattern = raw.trim().replace('\\', '/');
            String target = pattern.contains("/") ? normalized : fileName;
            if (globToRegex(pattern).matcher(target).matches()) {
                return true;
            }
        }
        return false;
    }

    static Pattern globToRegex(String glob) {
        StringBuilder regex = new StringBuilder();
        for (int i = 0; i < glob.length(); i++) {
            char c = glob.charAt(i);
            if (c == '*' && i + 1 < glob.length() && glob.charAt(i + 1) == '*') {
                boolean slashAfter = i + 2 < glob.length() && glob.charAt(i + 2) == '/';
                regex.append(slashAfter ? "(?:.*/)?" : ".*");
                i += slashAfter ? 2 : 1;
            } else if (c == '*') {
                regex.append("[^/]*");
            } else if (c == '?') {
                regex.append("[^/]");
            } else {
                regex.append(Pattern.quote(String.valueOf(c)));
            }
        }
        return Pattern.compile(regex.toString());
    }
}
