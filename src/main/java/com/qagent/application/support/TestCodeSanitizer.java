/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.application.support;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Nettoie la reponse brute d'un LLM pour ne garder que le code Java et force l'en-tete auteur. */
public final class TestCodeSanitizer {

    public static final String AUTHOR_HEADER = "/*\n * Auteur : helmi soudana / QAgent\n */\n";

    private static final Pattern FENCE = Pattern.compile("```(?:java)?\\s*\\n(.*?)```", Pattern.DOTALL);

    private TestCodeSanitizer() {
    }

    public static String clean(String raw) {
        String code = raw == null ? "" : raw.trim();

        Matcher matcher = FENCE.matcher(code);
        String best = null;
        while (matcher.find()) {
            String candidate = matcher.group(1);
            if (best == null || candidate.length() > best.length()) {
                best = candidate;
            }
        }
        if (best != null) {
            code = best.trim();
        } else {
            int idx = code.indexOf("package ");
            if (idx > 0) {
                code = code.substring(idx);
            }
        }

        if (!code.contains("helmi soudana / QAgent")) {
            code = AUTHOR_HEADER + code;
        }
        return code + "\n";
    }
}
