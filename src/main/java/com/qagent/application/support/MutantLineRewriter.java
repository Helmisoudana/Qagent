/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.application.support;

import com.qagent.domain.model.SurvivingMutant;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reconstruit, sans IA, la ligne de code telle que PIT l'a modifiee, pour les mutateurs courants.
 * PIT ne donne que la ligne et une description ("changed conditional boundary") : on applique la meme
 * modification a la ligne source, seulement si elle est sans ambiguite (un seul operateur concerne).
 */
public final class MutantLineRewriter {

    /** Operateur de comparaison entoure d'espaces (evite les generiques List<String>). */
    private static final Pattern COMPARISON = Pattern.compile("(?<=\\s)(<=|>=|==|!=|<|>)(?=\\s)");
    private static final Pattern ARITHMETIC = Pattern.compile("(?<=\\s)([+\\-*/%])(?=\\s)");
    private static final Pattern RETURN = Pattern.compile("^(\\s*return\\s+)(.+?);(.*)$");
    private static final Pattern REPLACED_RETURN = Pattern.compile("replaced .*return.* with (\\S+)",
            Pattern.CASE_INSENSITIVE);

    private static final Map<String, String> BOUNDARY = Map.of("<", "<=", "<=", "<", ">", ">=", ">=", ">");
    private static final Map<String, String> NEGATE = Map.of("==", "!=", "!=", "==", "<", ">=", "<=", ">",
            ">", "<=", ">=", "<");
    private static final Map<String, String> MATH_WORDS = Map.of("addition", "+", "subtraction", "-",
            "multiplication", "*", "division", "/", "modulus", "%");

    private MutantLineRewriter() {
    }

    /** @return la ligne mutee, ou vide si le mutateur n'est pas gere ou si la ligne est ambigue */
    public static Optional<String> rewrite(String line, SurvivingMutant mutant) {
        List<String> all = rewriteAll(line, mutant);
        return all.size() == 1 ? Optional.of(all.get(0)) : Optional.empty();
    }

    /**
     * Toutes les lignes mutees possibles : une par operateur concerne. Une ligne comme
     * {@code if (n <= MIN || n > MAX)} donne deux variantes ; PIT signale d'ailleurs un mutant par operateur.
     */
    public static List<String> rewriteAll(String line, SurvivingMutant mutant) {
        if (line == null || line.isBlank()) {
            return List.of();
        }
        String description = mutant.description() == null ? "" : mutant.description().toLowerCase();
        String mutator = mutant.mutatorName();

        if (mutator.contains("ConditionalsBoundary") || description.contains("changed conditional boundary")) {
            return replaceEach(line, COMPARISON, BOUNDARY);
        }
        if (mutator.contains("NegateConditionals") || description.contains("negated conditional")) {
            return replaceEach(line, COMPARISON, NEGATE);
        }
        if (mutator.contains("Math") || description.startsWith("replaced integer") || description.startsWith("replaced long")
                || description.startsWith("replaced double")) {
            return mathRewrite(line, description);
        }
        Matcher replaced = REPLACED_RETURN.matcher(mutant.description() == null ? "" : mutant.description());
        Matcher ret = RETURN.matcher(line);
        if (replaced.find() && ret.matches()) {
            String value = replaced.group(1).replaceAll("[.,;]+$", "");
            if (value.equals("\"\"") || value.matches("true|false|null|-?\\d+(\\.\\d+)?|\\(?-?\\d+\\)?")) {
                return List.of(ret.group(1) + value.replaceAll("[()]", "") + ";" + ret.group(3));
            }
        }
        return List.of();
    }

    /** "Replaced integer division with multiplication" : / devient *. */
    private static List<String> mathRewrite(String line, String description) {
        Matcher m = Pattern.compile("replaced \\w+ (\\w+) with (\\w+)").matcher(description);
        if (!m.find() || !MATH_WORDS.containsKey(m.group(1)) || !MATH_WORDS.containsKey(m.group(2))) {
            return List.of();
        }
        String from = MATH_WORDS.get(m.group(1));
        String to = MATH_WORDS.get(m.group(2));
        return replaceEach(line, ARITHMETIC, Map.of(from, to));
    }

    /** Une variante par occurrence d'un operateur concerne (une seule modification a la fois). */
    private static List<String> replaceEach(String line, Pattern operators, Map<String, String> replacements) {
        List<String> variants = new ArrayList<>();
        Matcher m = operators.matcher(line);
        while (m.find()) {
            String found = m.group(1);
            if (replacements.containsKey(found)) {
                variants.add(line.substring(0, m.start(1)) + replacements.get(found) + line.substring(m.end(1)));
            }
        }
        return variants;
    }
}
