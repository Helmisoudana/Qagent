/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.application.support;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reponse de l'agent LOCALISATEUR :
 * <pre>
 * MUTANT                                  (ou ORIGINAL, ou SAME)
 * QUOTE: "phrase exacte de la specification"
 * courte justification
 * </pre>
 *
 * @param mutantIsCorrect vrai si la ligne mutee respecte la specification et pas l'originale
 */
public record LocalizerVerdict(boolean mutantIsCorrect, String quote, String reason) {

    private static final Pattern WORD = Pattern.compile("\\b(MUTANT|ORIGINAL|SAME)\\b");
    private static final Pattern QUOTE = Pattern.compile("(?im)^\\W*QUOTE\\W*:\\s*(.+)$");
    private static final Pattern QUOTED = Pattern.compile("[\"“]([^\"”\\n]{8,})[\"”]");

    /** @return vide si la reponse ne contient ni MUTANT, ni ORIGINAL, ni SAME */
    public static Optional<LocalizerVerdict> parse(String response) {
        if (response == null || response.isBlank()) {
            return Optional.empty();
        }
        String text = response.strip();
        String quote = "";
        Matcher q = QUOTE.matcher(text);
        Matcher quoted = QUOTED.matcher(text);
        if (q.find()) {
            quote = q.group(1).strip().replaceAll("^[\"'`]+|[\"'`]+$", "").strip();
            text = (text.substring(0, q.start()) + text.substring(q.end())).strip();
        } else if (quoted.find()) {
            quote = quoted.group(1).strip();
            text = (text.substring(0, quoted.start()) + text.substring(quoted.end())).strip();
        }
        String[] lines = text.split("\\R", 2);
        Matcher m = WORD.matcher(lines[0].toUpperCase());
        if (!m.find()) {
            m = WORD.matcher(text.toUpperCase());
            if (!m.find()) {
                return Optional.empty();
            }
        }
        String reason = lines.length > 1 ? lines[1].strip().lines().findFirst().orElse("").strip() : "";
        return Optional.of(new LocalizerVerdict(m.group(1).equals("MUTANT"), quote, reason));
    }
}
