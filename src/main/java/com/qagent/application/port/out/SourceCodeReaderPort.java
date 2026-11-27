/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.application.port.out;

import com.qagent.domain.model.SourceUnit;

import java.nio.file.Path;
import java.util.Optional;

public interface SourceCodeReaderPort {

    Optional<SourceUnit> read(Path repositoryPath, String relativePath);
}
