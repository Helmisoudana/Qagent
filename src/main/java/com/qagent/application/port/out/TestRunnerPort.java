/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.application.port.out;

import com.qagent.domain.model.GeneratedTest;
import com.qagent.domain.model.TestRunResult;
import com.qagent.domain.model.TestWorkspace;

import java.nio.file.Path;

/** Compile et execute des tests dans une copie isolee du projet cible. */
public interface TestRunnerPort {

    /**
     * Cree la copie isolee du projet au commit donne et verifie qu'il compile sans les tests generes.
     *
     * @throws com.qagent.domain.exception.QAgentException si le projet ne peut pas etre prepare
     */
    TestWorkspace prepare(Path workTree, String commitId);

    /** Compile et execute ce seul fichier de test ; le fichier est retire de la copie apres l'execution. */
    TestRunResult run(TestWorkspace workspace, GeneratedTest test);

    /** Supprime la copie isolee. */
    void release(TestWorkspace workspace);
}
