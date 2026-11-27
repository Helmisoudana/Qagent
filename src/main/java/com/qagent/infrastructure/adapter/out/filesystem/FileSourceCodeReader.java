/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.infrastructure.adapter.out.filesystem;

import com.qagent.application.port.out.SourceCodeReaderPort;
import com.qagent.domain.exception.QAgentException;
import com.qagent.domain.model.SourceUnit;
import com.qagent.domain.service.JavaSourceParser;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

@Component
public class FileSourceCodeReader implements SourceCodeReaderPort {

    @Override
    public Optional<SourceUnit> read(Path repositoryPath, String relativePath) {
        Path root = repositoryPath.toAbsolutePath().normalize();
        Path file = root.resolve(relativePath).normalize();

        if (!file.startsWith(root) || !Files.isRegularFile(file)) {
            return Optional.empty();
        }
        try {
            String content = Files.readString(file, StandardCharsets.UTF_8);
            return Optional.of(JavaSourceParser.parse(relativePath, content));
        } catch (IOException e) {
            throw new QAgentException("Unable to read " + file + ": " + e.getMessage(), e);
        }
    }
}
