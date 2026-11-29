/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.application.support;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Lit la section VERDICT d'une reponse du FIXER, avant le bloc de code :
 * <pre>
 * VERDICT
 * - should_cap_fees_when_amount_is_high: BUG - fees are not capped at 5.00
 * - should_reject_null: TEST_ERROR - wrong parameterized source
 * </pre>
 */
public final class FixerVerdicts {

    public enum Verdict { BUG, TEST_ERROR }

    public record Entry(Verdict verdict, String reason) {
    }

    private static final Pattern LINE = Pattern.compile(
            "^[\\s*>-]*`?(\\w+)(?:\\(\\))?`?\\s*[:=]\\s*\\**\\s*(BUG|TEST_ERROR)\\s*\\**\\s*(?:[-:]\\s*(.*))?$",
            Pattern.CASE_INSENSITIVE);

    private FixerVerdicts() {
    }

    /** Verdicts par nom de methode de test ; seule la partie avant le premier bloc de code est lue. */
    public static Map<String, Entry> parse(String response) {
        Map<String, Entry> verdicts = new LinkedHashMap<>();
        if (response == null) {
            return verdicts;
        }
        int fence = response.indexOf("```");
        String header = fence < 0 ? response : response.substring(0, fence);
        for (String line : header.split("\\R")) {
            Matcher m = LINE.matcher(line.trim());
            if (m.matches()) {
                Verdict verdict = Verdict.valueOf(m.group(2).toUpperCase());
                String reason = m.group(3) == null ? "" : m.group(3).trim();
                verdicts.put(m.group(1), new Entry(verdict, reason));
            }
        }
        return verdicts;
    }
}
