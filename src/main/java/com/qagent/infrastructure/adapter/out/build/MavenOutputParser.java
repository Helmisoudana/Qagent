/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.infrastructure.adapter.out.build;

import com.qagent.domain.model.CompileError;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Transforme la sortie brute de Maven en messages courts et utiles pour le FIXER. */
final class MavenOutputParser {

    private static final Pattern ERROR_AT = Pattern.compile("\\[ERROR\\]\\s+(.+?\\.java):\\[(\\d+),(\\d+)\\]\\s*(.*)");
    private static final Pattern DETAIL = Pattern.compile("^(?:\\[ERROR\\])?\\s+(symbol|location|required|found|reason)\\s*:\\s*(.*)");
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
        // Maven affiche chaque erreur deux fois (sortie du compilateur puis resume) : une seule par ligne et message,
        // en gardant la version la plus detaillee.
        Map<String, String> errors = new LinkedHashMap<>();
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
            String key = lineNumber + ":" + m.group(4).trim();
            String detailed = error.toString();
            errors.merge(key, detailed, (old, neu) -> neu.length() > old.length() ? neu : old);
        }
        if (errors.isEmpty()) {
            return String.join("\n", raw);
        }
        return String.join("\n", errors.values().stream().limit(MAX_LINES / 2).toList());
    }

    private static final Pattern FRAME = Pattern.compile("at\\s+([\\w.$]+)\\.([\\w$<>]+)\\(([\\w$]+\\.java):(\\d+)\\)");
    private static final List<String> FRAMEWORK = List.of("org.junit.", "org.opentest4j.", "org.assertj.",
            "org.mockito.", "org.springframework.", "org.apache.maven.", "java.", "javax.", "jdk.", "sun.");
    private static final int MAX_FRAMES = 4;

    /**
     * Lignes utiles d'une pile d'appels : les lignes du test avec leur code, et les appels dans le code du projet.
     * Les lignes internes de JUnit, AssertJ, Mockito, Spring et du JDK sont retirees.
     * <pre>
     *     at FeesTest line 89: assertEquals(expectedFrais, result);
     *     at com.demo.Fees.fee(Fees.java:12)
     * </pre>
     */
    static String relevantFrames(String stackTrace, String testClass, String testContent) {
        if (stackTrace == null) {
            return "";
        }
        String[] code = testContent == null ? new String[0] : testContent.split("\\R", -1);
        String simpleName = testClass.substring(testClass.lastIndexOf('.') + 1);
        List<String> frames = new ArrayList<>();
        Matcher m = FRAME.matcher(stackTrace);
        while (m.find() && frames.size() < MAX_FRAMES) {
            String owner = m.group(1);
            int line = Integer.parseInt(m.group(4));
            String frame;
            if (owner.equals(testClass) || owner.startsWith(testClass + "$")) {
                String codeLine = line >= 1 && line <= code.length ? code[line - 1].trim() : "";
                frame = "    at " + simpleName + " line " + line + ": " + codeLine;
            } else if (FRAMEWORK.stream().noneMatch(owner::startsWith)) {
                frame = "    at " + owner + "." + m.group(2) + "(" + m.group(3) + ":" + line + ")";
            } else {
                continue;
            }
            if (!frames.contains(frame)) {
                frames.add(frame);
            }
        }
        return String.join("\n", frames);
    }

    /** Erreurs de compilation du fichier de test sous forme structuree (une par ligne et message). */
    static List<CompileError> parseCompileErrors(String output, String testRelativePath) {
        String suffix = testRelativePath.replace('\\', '/');
        Map<String, CompileError> errors = new LinkedHashMap<>();
        String[] lines = output.split("\\R");
        for (int i = 0; i < lines.length; i++) {
            Matcher m = ERROR_AT.matcher(lines[i]);
            if (!m.find() || !m.group(1).replace('\\', '/').endsWith(suffix)) {
                continue;
            }
            int lineNumber = Integer.parseInt(m.group(2));
            String message = m.group(4).trim();
            String symbol = "";
            for (int j = i + 1; j < lines.length; j++) {
                Matcher d = DETAIL.matcher(lines[j]);
                if (!d.find()) {
                    break;
                }
                if (d.group(1).equals("symbol")) {
                    symbol = d.group(2).trim();
                }
            }
            CompileError error = new CompileError(lineNumber, message, symbol);
            errors.merge(lineNumber + ":" + message, error, (old, neu) -> old.symbol().isEmpty() ? neu : old);
        }
        return new ArrayList<>(errors.values());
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
