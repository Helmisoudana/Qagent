/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.domain.model;

import java.util.List;

public record GeneratedTest(
        String sourcePath,
        String sourceClass,
        String packageName,
        TestType type,
        String testClassName,
        String content,
        List<AgentRole> agents) {

    public static GeneratedTest of(SourceUnit source, TestType type, String content, List<AgentRole> agents) {
        return new GeneratedTest(
                source.relativePath(),
                source.className(),
                source.packageName(),
                type,
                source.className() + type.classSuffix(),
                content,
                List.copyOf(agents));
    }

    /** Chemin relatif du fichier de test a l'interieur de src/test/java. */
    public String relativePath() {
        String folder = packageName == null || packageName.isBlank() ? "" : packageName.replace('.', '/') + "/";
        return folder + testClassName + ".java";
    }
}
