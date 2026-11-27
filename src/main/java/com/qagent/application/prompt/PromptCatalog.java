/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.application.prompt;

import com.qagent.domain.model.AgentRole;
import com.qagent.domain.model.SourceKind;
import com.qagent.domain.model.SourceUnit;
import com.qagent.domain.model.TestType;

/** Tous les prompts utilises par les agents. */
public final class PromptCatalog {

    private static final String HEADER_RULE = """
            The file MUST start with exactly this header comment, before the package statement:
            /*
             * Auteur : helmi soudana / QAgent
             */
            """;

    private PromptCatalog() {
    }

    public static String systemPrompt(AgentRole role) {
        return switch (role) {
            case ANALYZER -> """
                    You are a senior Java / Spring Boot code analyst who knows hexagonal architecture.
                    You study one class and produce a concise structured analysis for test writers:
                    responsibilities, public methods and their behaviours, collaborators to mock,
                    business rules, validations, edge cases, error paths, and the hexagonal layer
                    (domain, application, inbound adapter, outbound adapter, configuration).
                    Do NOT write any test code.
                    """;
            case UNIT_TEST_WRITER -> """
                    You are a senior QA engineer expert in JUnit 5, Mockito and AssertJ.
                    You write deterministic, readable unit tests without any Spring context.
                    You answer with ONE complete Java file inside a single ```java block and nothing else.
                    """ + HEADER_RULE;
            case INTEGRATION_TEST_WRITER -> """
                    You are a senior QA engineer expert in Spring Boot 3 integration testing
                    (@SpringBootTest, @WebMvcTest, @DataJpaTest, MockMvc, MockRestServiceServer, Testcontainers).
                    You answer with ONE complete Java file inside a single ```java block and nothing else.
                    """ + HEADER_RULE;
            case REVIEWER -> """
                    You are a strict reviewer of Java test code. You fix compile errors, missing imports,
                    wrong class or package names, wrong annotations, flaky constructs and useless assertions.
                    You keep the intent of the test. You answer with the COMPLETE corrected Java file inside
                    a single ```java block and nothing else.
                    """ + HEADER_RULE;
            case GENERALIST -> """
                    You are a senior Java QA engineer. You analyse a class and write either unit tests
                    (JUnit 5, Mockito, AssertJ, no Spring context) or Spring Boot integration tests.
                    You answer with ONE complete Java file inside a single ```java block and nothing else.
                    """ + HEADER_RULE;
        };
    }

    public static String analysisPrompt(SourceUnit source, String changeContext) {
        return """
                Analyse the following class.

                Class: %s
                Package: %s
                Detected kind: %s

                Recent commits touching this file:
                %s

                Source code:
                ```java
                %s
                ```
                """.formatted(source.className(), source.packageName(), source.kind(), changeContext, source.content());
    }

    public static String testPrompt(SourceUnit source, TestType type, String analysis, String changeContext) {
        String label = type == TestType.UNIT ? "unit test class" : "integration test class";
        return """
                Write a %s for the class below.

                Test class name: %s
                Package: %s
                Source file: %s
                Detected kind: %s

                Rules:
                %s

                Recent commits touching this file (use them to focus on what changed):
                %s

                Analysis:
                %s

                Source code under test:
                ```java
                %s
                ```
                """.formatted(
                label,
                source.className() + type.classSuffix(),
                source.packageName(),
                source.relativePath(),
                source.kind(),
                rules(type, source.kind()),
                changeContext,
                analysis == null || analysis.isBlank() ? "(none)" : analysis,
                source.content());
    }

    public static String reviewPrompt(SourceUnit source, TestType type, String testCode) {
        return """
                Review and fix this %s test class generated for %s.
                Expected class name: %s, expected package: %s.
                Make sure it compiles with Java 17, Spring Boot 3.x, JUnit 5, Mockito and AssertJ.

                Source code under test:
                ```java
                %s
                ```

                Test code to review:
                ```java
                %s
                ```
                """.formatted(
                type.name().toLowerCase(),
                source.className(),
                source.className() + type.classSuffix(),
                source.packageName(),
                source.content(),
                testCode);
    }

    private static String rules(TestType type, SourceKind kind) {
        if (type == TestType.UNIT) {
            return """
                    - JUnit 5 + Mockito (@ExtendWith(MockitoExtension.class)) + AssertJ. No Spring context.
                    - Mock every collaborator with @Mock and inject with @InjectMocks (or build the object manually).
                    - Cover nominal cases, edge cases, null / empty inputs and every exception path.
                    - Use @ParameterizedTest when several inputs share the same behaviour.
                    - Name tests should_<expectedResult>_when_<condition> and use Given / When / Then comments.
                    - No network, no database, no filesystem, no Thread.sleep.
                    - Output the full file with all imports.""";
        }
        String specific = switch (kind) {
            case CONTROLLER -> "Use @WebMvcTest(<Controller>.class) with MockMvc and @MockBean for the use cases / ports. "
                    + "Verify HTTP status, JSON body, validation errors (400) and error handling.";
            case REPOSITORY, ENTITY -> "Use @DataJpaTest with an in-memory H2 database (or Testcontainers). "
                    + "Persist data with TestEntityManager and verify queries.";
            case SERVICE, COMPONENT, PORT -> "Use @SpringBootTest with the minimal needed context (classes = ...) and @MockBean "
                    + "for outbound ports / external systems. Verify real collaboration between beans.";
            case ADAPTER -> "For HTTP adapters use MockRestServiceServer or MockWebServer; for persistence adapters use "
                    + "@DataJpaTest; for filesystem adapters use @TempDir.";
            case CONFIGURATION -> "Use @SpringBootTest or ApplicationContextRunner and assert the expected beans exist and "
                    + "are wired correctly.";
            default -> "Use @SpringBootTest with the minimal needed context and @MockBean for external systems.";
        };
        return """
                - Spring Boot 3.x, JUnit 5, AssertJ. Class name must end with IT.
                - %s
                - Use @ActiveProfiles("test") when a Spring context is started.
                - Tests must be independent, deterministic and clean up their data.
                - Name tests should_<expectedResult>_when_<condition>.
                - Output the full file with all imports.""".formatted(specific);
    }
}
