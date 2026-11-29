/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.application.support;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reponse de l'agent JUGE : premiere ligne CODE (le code viole sa specification) ou TEST (le test est faux),
 * puis une phrase de justification.
 *
 * @param codeIsWrong vrai si le JUGE attribue l'echec a un bug du code
 */
public record JudgeVerdict(boolean codeIsWrong, String reason) {

    private static final Pattern WORD = Pattern.compile("\\b(CODE|TEST)\\b");

    /** @return vide si la reponse ne contient ni CODE ni TEST */
    public static Optional<JudgeVerdict> parse(String response) {
        if (response == null || response.isBlank()) {
            return Optional.empty();
        }
        String[] lines = response.strip().split("\\R", 2);
        Matcher m = WORD.matcher(lines[0].toUpperCase());
        if (!m.find()) {
            m = WORD.matcher(response.toUpperCase());
            if (!m.find()) {
                return Optional.empty();
            }
        }
        String reason = lines.length > 1 ? lines[1].strip() : "";
        if (reason.isEmpty()) {
            reason = lines[0].replaceAll("(?i)\\**\\b(code|test)\\b\\**\\s*[.:,-]*\\s*", "").strip();
        }
        return Optional.of(new JudgeVerdict(m.group(1).equals("CODE"), reason.lines().findFirst().orElse("").strip()));
    }
}
