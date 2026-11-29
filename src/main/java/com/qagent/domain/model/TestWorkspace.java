/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.domain.model;

import java.nio.file.Path;

/** Copie isolee du projet cible, au commit analyse, dans laquelle les tests sont compiles et executes. */
public record TestWorkspace(Path directory, String commitId) {
}
