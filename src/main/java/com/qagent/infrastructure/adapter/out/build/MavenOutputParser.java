/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.infrastructure.adapter.out.build;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Transforme la sortie brute de Maven en messages courts et utiles pour le FIXER. */
final class MavenOutputParser {

    private static final Pattern ERROR_AT = Pattern.compile("\\[ERROR\\]\\s+(.+?\\.java):\\[(\\d+),(\\d+)\\]\\s*(.*)");
    private static final Pattern DETAIL = Pattern.compile("\\[ERROR\\]\\s+(symbol|location|required|found|reason)\\s*:\\s*(.*)");
    private static final int MAX_LINES = 40;

    private MavenOutputParser() {
    }

    static boolean isCompilationFailure(String output) {
        return output.contains("COMPILATION ERROR") || output.contains("Compilation failure");
    }

    /**
     * Erreurs de compilation du fichier de test, avec la ligne de code fautive :
     * <pre>
     * Line 40: CompteType type = CompteType.COURANT;
     *   error: cannot find symbol
     *   symbol: class CompteType
     * </pre>
     * Si aucune erreur ne concerne le fichier de test, retourne les lignes [ERROR] brutes.
     */
    static String compileErrors(String output, String testRelativePath, String testContent) {
        String suffix = testRelativePath.replace('\\', '/');
        String[] code = testContent == null ? new String[0] : testContent.split("\\R", -1);
        Set<String> errors = new LinkedHashSet<>();
        List<String> raw = new ArrayList<>();

        String[] lines = output.split("\\R");
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            if (line.startsWith("[ERROR]") && raw.size() < MAX_LINES) {
                raw.add(line);
            }
            Matcher m = ERROR_AT.matcher(line);
            if (!m.find() || !m.group(1).replace('\\', '/').endsWith(suffix)) {
                continue;
            }
            int lineNumber = Integer.parseInt(m.group(2));
            StringBuilder error = new StringBuilder();
            String codeLine = lineNumber >= 1 && lineNumber <= code.length ? code[lineNumber - 1].trim() : "";
            error.append("Line ").append(lineNumber).append(": ").append(codeLine).append('\n');
            error.append("  error: ").append(m.group(4).trim());
            for (int j = i + 1; j < lines.length; j++) {
                Matcher d = DETAIL.matcher(lines[j]);
                if (!d.find()) {
                    break;
                }
                error.append('\n').append("  ").append(d.group(1)).append(": ").append(d.group(2).trim());
            }
            errors.add(error.toString());
        }
        if (errors.isEmpty()) {
            return String.join("\n", raw);
        }
        return String.join("\n", errors.stream().limit(MAX_LINES / 2).toList());
    }

    /** Nom de methode sans parametres ni indice : "should_x(BigDecimal)[2]" -> "should_x". */
    static String methodName(String testCaseName) {
        int cut = testCaseName.length();
        for (char c : new char[]{'(', '['}) {
            int idx = testCaseName.indexOf(c);
            if (idx >= 0) {
                cut = Math.min(cut, idx);
            }
        }
        return testCaseName.substring(0, cut).trim();
    }

    static String truncate(String text, int max) {
        return text.length() <= max ? text : text.substring(0, max) + "\n... (truncated)";
    }
}
