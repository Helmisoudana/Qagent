/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.infrastructure.adapter.in.web;

import com.qagent.application.port.in.GenerateTestsUseCase;
import com.qagent.domain.model.AgentMode;
import com.qagent.domain.model.GenerationCommand;
import com.qagent.domain.model.TestType;
import com.qagent.infrastructure.config.QAgentProperties;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.file.Path;
import java.util.EnumSet;
import java.util.Set;

@RestController
@RequestMapping("/api/v1/qagent")
public class QAgentController {

    private final GenerateTestsUseCase generateTests;
    private final QAgentProperties properties;

    public QAgentController(GenerateTestsUseCase generateTests, QAgentProperties properties) {
        this.generateTests = generateTests;
        this.properties = properties;
    }

    @PostMapping("/generate")
    public GenerateResponse generate(@Valid @RequestBody GenerateRequest request) {
        Set<TestType> types = EnumSet.noneOf(TestType.class);
        if (request.generateUnit() == null || request.generateUnit()) {
            types.add(TestType.UNIT);
        }
        if (request.generateIntegration() == null || request.generateIntegration()) {
            types.add(TestType.INTEGRATION);
        }
        if (types.isEmpty()) {
            throw new IllegalArgumentException("At least one of generateUnit / generateIntegration must be true");
        }

        AgentMode mode = request.mode() != null ? request.mode() : properties.defaultMode();

        GenerationCommand command = new GenerationCommand(
                Path.of(request.repositoryPath()),
                request.ref() == null || request.ref().isBlank() ? "HEAD" : request.ref(),
                request.maxCommits() == null ? 50 : request.maxCommits(),
                request.since(),
                mode,
                types,
                request.include(),
                request.execute() != null ? request.execute() : properties.execution().enabled(),
                Boolean.TRUE.equals(request.unpushedOnly()));

        return GenerateResponse.from(generateTests.generate(command));
    }
}
