/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.application.support;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reponse de l'agent JUGE :
 * <pre>
 * CODE                                   (ou TEST)
 * QUOTE: "phrase exacte de la specification"
 * courte justification
 * </pre>
 *
 * @param codeIsWrong vrai si le JUGE attribue l'echec a un bug du code
 * @param quote       phrase de la specification citee par le JUGE (vide si absente), a verifier
 */
public record JudgeVerdict(boolean codeIsWrong, String quote, String reason) {

    private static final Pattern WORD = Pattern.compile("\\b(CODE|TEST)\\b");
    private static final Pattern QUOTE = Pattern.compile("(?im)^\\W*QUOTE\\W*:\\s*(.+)$");
    private static final Pattern QUOTED = Pattern.compile("[\"“]([^\"”\\n]{8,})[\"”]");

    public JudgeVerdict(boolean codeIsWrong, String reason) {
        this(codeIsWrong, "", reason);
    }

    /** @return vide si la reponse ne contient ni CODE ni TEST */
    public static Optional<JudgeVerdict> parse(String response) {
        if (response == null || response.isBlank()) {
            return Optional.empty();
        }
        String text = response.strip();
        String quote = "";
        Matcher q = QUOTE.matcher(text);
        if (q.find()) {
            quote = q.group(1).strip().replaceAll("^[\"'`]+|[\"'`]+$", "").strip();
            text = (text.substring(0, q.start()) + text.substring(q.end())).strip();
        } else {
            // Sans etiquette QUOTE (ex. ligne numerotee 2. "...") : premier texte entre guillemets.
            Matcher quoted = QUOTED.matcher(text);
            if (quoted.find()) {
                quote = quoted.group(1).strip();
                text = (text.substring(0, quoted.start()) + text.substring(quoted.end()))
                        .replaceAll("(?m)^\\s*\\d+[.)]\\s*$", "").strip();
            }
        }

        String[] lines = text.split("\\R", 2);
        Matcher m = WORD.matcher(lines[0].toUpperCase());
        if (!m.find()) {
            m = WORD.matcher(text.toUpperCase());
            if (!m.find()) {
                return Optional.empty();
            }
        }
        String reason = lines.length > 1 ? lines[1].strip() : "";
        if (reason.isEmpty()) {
            reason = lines[0].replaceAll("(?i)\\**\\b(code|test)\\b\\**\\s*[.:,-]*\\s*", "").strip();
        }
        return Optional.of(new JudgeVerdict(m.group(1).equals("CODE"), quote,
                reason.lines().findFirst().orElse("").strip()));
    }
}
