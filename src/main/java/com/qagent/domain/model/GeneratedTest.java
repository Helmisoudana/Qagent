/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.domain.model;

import java.util.List;

/**
 * @param fixAttempts   nombre de corrections demandees au FIXER
 * @param suspectedBugs methodes de test qui revelent un bug probable du code
 * @param lastError     derniere sortie d'erreur (compilation ou echec), vide si le test passe
 * @param removedTests  methodes de test en echec retirees de la version livree pour garder le reste de la classe
 * @param autoRepairs   reparations faites sans IA (imports ajoutes, constantes prefixees...)
 * @param reviewContent version complete du test avant le retrait des methodes en echec, a relire par un humain
 *                      (rien n'est supprime sans trace) ; vide si aucune methode n'a ete retiree
 * @param quality       couverture et score de mutation de la classe testee (JaCoCo, PIT)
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
        List<String> autoRepairs,
        String reviewContent,
        QualityReport quality) {

    public GeneratedTest {
        agents = List.copyOf(agents);
        suspectedBugs = suspectedBugs == null ? List.of() : List.copyOf(suspectedBugs);
        lastError = lastError == null ? "" : lastError;
        removedTests = removedTests == null ? List.of() : List.copyOf(removedTests);
        autoRepairs = autoRepairs == null ? List.of() : List.copyOf(autoRepairs);
        reviewContent = reviewContent == null ? "" : reviewContent;
        quality = quality == null ? QualityReport.NOT_MEASURED : quality;
    }

    public static GeneratedTest of(SourceUnit source, TestType type, String content, List<AgentRole> agents) {
        return new GeneratedTest(source.relativePath(), source.className(), source.packageName(), type,
                source.className() + type.classSuffix(), content, agents, TestStatus.NOT_RUN, 0,
                List.of(), "", List.of(), List.of(), "", QualityReport.NOT_MEASURED);
    }

    public GeneratedTest withContent(String newContent) {
        return new GeneratedTest(sourcePath, sourceClass, packageName, type, testClassName, newContent, agents,
                status, fixAttempts, suspectedBugs, lastError, removedTests, autoRepairs, reviewContent, quality);
    }

    public GeneratedTest withAutoRepairs(List<String> repairs) {
        return new GeneratedTest(sourcePath, sourceClass, packageName, type, testClassName, content, agents,
                status, fixAttempts, suspectedBugs, lastError, removedTests, repairs, reviewContent, quality);
    }

    public GeneratedTest withExecution(TestStatus newStatus, int attempts, List<SuspectedBug> bugs, String error,
                                       List<AgentRole> newAgents) {
        return new GeneratedTest(sourcePath, sourceClass, packageName, type, testClassName, content, newAgents,
                newStatus, attempts, bugs, error, removedTests, autoRepairs, reviewContent, quality);
    }

    /**
     * Version livree apres retrait de methodes en echec ; la version complete est conservee pour revue.
     *
     * @param error erreurs des methodes retirees
     */
    public GeneratedTest withRemovedTests(List<String> removed, String fullContent, String error) {
        return new GeneratedTest(sourcePath, sourceClass, packageName, type, testClassName, content, agents,
                status, fixAttempts, suspectedBugs, error, removed, autoRepairs, fullContent, quality);
    }

    public GeneratedTest withQuality(QualityReport newQuality) {
        return new GeneratedTest(sourcePath, sourceClass, packageName, type, testClassName, content, agents,
                status, fixAttempts, suspectedBugs, lastError, removedTests, autoRepairs, reviewContent, newQuality);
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

    /** Emplacement de la version complete a relire (methodes retirees comprises). */
    public String reviewFile() {
        return "to-review/" + type.folder() + "/src/test/java/" + relativePath();
    }

    /** Chemin relatif du fichier de test a l'interieur de src/test/java. */
    public String relativePath() {
        String folder = packageName == null || packageName.isBlank() ? "" : packageName.replace('.', '/') + "/";
        return folder + testClassName + ".java";
    }
}
