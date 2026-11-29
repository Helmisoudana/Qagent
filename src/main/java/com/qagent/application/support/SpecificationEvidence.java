/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.application.support;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Verifications sans IA des verdicts du JUGE, a partir du texte de la specification.
 *
 * <ul>
 *   <li>{@link #quoteFound} : la citation donnee par le JUGE existe-t-elle vraiment dans la specification ?</li>
 *   <li>{@link #literalInSpecification} : le test utilise-t-il une valeur que la specification cite mot pour mot
 *       (ex. un exemple "NO93 8601 1117 947") ? C'est alors une preuve que le test est conforme a la specification.</li>
 * </ul>
 */
public final class SpecificationEvidence {

    private static final Pattern STRING_LITERAL = Pattern.compile("\"((?:[^\"\\\\]|\\\\.){8,})\"");
    private static final Pattern WORD = Pattern.compile("[\\p{L}\\p{N}]{3,}");
    private static final double MIN_WORD_COVERAGE = 0.9;
    private static final int MIN_WORDS = 4;

    private SpecificationEvidence() {
    }

    /**
     * Vrai si la citation figure dans la specification, a la mise en forme pres (espaces, casse,
     * etoiles de Javadoc, balises HTML), ou si au moins 90 % de ses mots (4 mots minimum) y figurent.
     */
    public static boolean quoteFound(String quote, String specification) {
        String q = normalize(quote);
        String spec = normalize(specification);
        if (q.length() < 8 || spec.isEmpty()) {
            return false;
        }
        if (spec.contains(q)) {
            return true;
        }
        Set<String> quoteWords = words(q);
        if (quoteWords.size() < MIN_WORDS) {
            return false;
        }
        Set<String> specWords = words(spec);
        long found = quoteWords.stream().filter(specWords::contains).count();
        return found >= Math.ceil(quoteWords.size() * MIN_WORD_COVERAGE);
    }

    /**
     * Premiere chaine litterale du code de test (8 caracteres au moins) que la specification cite mot pour mot.
     */
    public static Optional<String> literalInSpecification(String testMethodCode, String specification) {
        if (testMethodCode == null || specification == null) {
            return Optional.empty();
        }
        String spec = normalize(specification);
        Matcher m = STRING_LITERAL.matcher(testMethodCode);
        while (m.find()) {
            // Une ligne de @CsvSource ("NO93 8601 1117 947, true") est aussi comparee cellule par cellule.
            List<String> candidates = new ArrayList<>();
            candidates.add(m.group(1));
            candidates.addAll(Arrays.asList(m.group(1).split(",")));
            for (String candidate : candidates) {
                String normalized = normalize(candidate);
                if (normalized.length() >= 8 && spec.contains(normalized)) {
                    return Optional.of(candidate.strip());
                }
            }
        }
        return Optional.empty();
    }

    static String normalize(String text) {
        if (text == null) {
            return "";
        }
        String s = text.replaceAll("<[^>]+>", " ")
                .replace("/**", " ").replace("*/", " ").replace("*", " ")
                .replaceAll("^[\"'`\\s]+|[\"'`\\s.;:]+$", "")
                .replaceAll("\\s+", " ")
                .toLowerCase()
                .strip();
        return s.replaceAll("^[\"'`]+|[\"'`.;:]+$", "").strip();
    }

    private static Set<String> words(String text) {
        Set<String> words = new LinkedHashSet<>();
        Matcher m = WORD.matcher(text);
        while (m.find()) {
            words.add(m.group());
        }
        return words;
    }
}
