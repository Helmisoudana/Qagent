/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.application.port.out;

import java.util.Optional;
import java.util.Set;

/** Modifications mecaniques (sans IA) du code d'une classe de test. */
public interface TestCodeEditorPort {

    /**
     * Retire les methodes de test donnees.
     *
     * @return le nouveau code, ou vide si le code ne se lit pas ou s'il ne resterait aucune methode de test
     */
    Optional<String> removeTestMethods(String testCode, Set<String> methodNames);

    /** Code source d'une methode (annotations comprises), ou vide si introuvable. */
    Optional<String> methodSource(String testCode, String methodName);
}
