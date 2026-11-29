/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.domain.model;

import java.util.List;

/**
 * @param fixAttempts   nombre de corrections demandees au FIXER
 * @param suspectedBugs methodes de test qui revelent un bug probable du code
 * @param lastError     derniere sortie d'erreur (compilation ou echec), vide si le test passe
 * @param removedTests  methodes de test fausses retirees automatiquement pour garder le reste de la classe
 * @param autoRepairs   reparations faites sans IA (imports ajoutes, constantes prefixees...)
 */
public record GeneratedTest(
        String sourcePath,
        String sourceClass,
        String packageName,
        TestType type,
        String testClassName,
        String content,
        List<AgentRole> agents,
        TestStatus status,
        int fixAttempts,
        List<SuspectedBug> suspectedBugs,
        String lastError,
        List<String> removedTests,
        List<String> autoRepairs) {

    public GeneratedTest {
        agents = List.copyOf(agents);
        suspectedBugs = suspectedBugs == null ? List.of() : List.copyOf(suspectedBugs);
        lastError = lastError == null ? "" : lastError;
        removedTests = removedTests == null ? List.of() : List.copyOf(removedTests);
        autoRepairs = autoRepairs == null ? List.of() : List.copyOf(autoRepairs);
    }

    public static GeneratedTest of(SourceUnit source, TestType type, String content, List<AgentRole> agents) {
        return new GeneratedTest(
                source.relativePath(),
                source.className(),
                source.packageName(),
                type,
                source.className() + type.classSuffix(),
                content,
                agents,
                TestStatus.NOT_RUN,
                0,
                List.of(),
                "",
                List.of(),
                List.of());
    }

    public GeneratedTest withContent(String newContent) {
        return new GeneratedTest(sourcePath, sourceClass, packageName, type, testClassName, newContent, agents,
                status, fixAttempts, suspectedBugs, lastError, removedTests, autoRepairs);
    }

    public GeneratedTest withAutoRepairs(List<String> repairs) {
        return new GeneratedTest(sourcePath, sourceClass, packageName, type, testClassName, content, agents,
                status, fixAttempts, suspectedBugs, lastError, removedTests, repairs);
    }

    public GeneratedTest withExecution(TestStatus newStatus, int attempts, List<SuspectedBug> bugs, String error,
                                       List<AgentRole> newAgents) {
        return withExecution(newStatus, attempts, bugs, error, newAgents, List.of());
    }

    public GeneratedTest withExecution(TestStatus newStatus, int attempts, List<SuspectedBug> bugs, String error,
                                       List<AgentRole> newAgents, List<String> removed) {
        return new GeneratedTest(sourcePath, sourceClass, packageName, type, testClassName, content, newAgents,
                newStatus, attempts, bugs, error, removed, autoRepairs);
    }

    /** Nom complet de la classe de test, ex. com.demo.FooTest. */
    public String qualifiedTestClassName() {
        return packageName == null || packageName.isBlank() ? testClassName : packageName + "." + testClassName;
    }

    /**
     * Emplacement du fichier dans le dossier de sortie, selon le statut :
     * tests valides dans unit/ ou integration/, tests revelant un bug dans suspected-bugs/,
     * tests non corriges dans rejected/.
     */
    public String outputFile() {
        String root = switch (status) {
            case SUSPECTED_BUG -> "suspected-bugs/";
            case FAILED, COMPILE_ERROR -> "rejected/";
            case PASSED, NOT_RUN -> "";
        };
        return root + type.folder() + "/src/test/java/" + relativePath();
    }

    /** Chemin relatif du fichier de test a l'interieur de src/test/java. */
    public String relativePath() {
        String folder = packageName == null || packageName.isBlank() ? "" : packageName.replace('.', '/') + "/";
        return folder + testClassName + ".java";
    }
}
