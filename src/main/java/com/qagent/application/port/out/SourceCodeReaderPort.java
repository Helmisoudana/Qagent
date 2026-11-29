/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.application.port.out;

import com.qagent.domain.model.SourceUnit;

import java.nio.file.Path;
import java.util.Optional;

public interface SourceCodeReaderPort {

    /**
     * Lit et analyse un fichier Java tel qu'il est au commit donne (et non dans le dossier de travail).
     *
     * @return vide si le fichier n'existe pas a ce commit
     */
    Optional<SourceUnit> read(Path workTree, String commitId, String relativePath);
}
