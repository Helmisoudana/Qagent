/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.domain.model;

/**
 * Echec d'une methode de test.
 *
 * @param method   nom de la methode (sans parametres), ex. "should_cap_fees"
 * @param message  type et message de l'erreur, ex. "AssertionFailedError: expected: <6.00> but was: <0.00>"
 * @param location lignes utiles de la pile d'appels (ligne du test avec son code, appels dans le projet)
 */
public record TestFailure(String method, String message, String location) {

    public TestFailure {
        message = message == null ? "" : message.strip();
        location = location == null ? "" : location.strip();
    }
}
