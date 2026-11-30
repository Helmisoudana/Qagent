/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.application.prompt;

import com.qagent.domain.model.AgentRole;
import com.qagent.domain.model.GeneratedTest;
import com.qagent.domain.model.RunOutcome;
import com.qagent.domain.model.SourceKind;
import com.qagent.domain.model.SourceUnit;
import com.qagent.domain.model.SurvivingMutant;
import com.qagent.domain.model.TestFailure;
import com.qagent.domain.model.TestRunResult;
import com.qagent.domain.model.TestType;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Tous les prompts utilises par les agents. */
public final class PromptCatalog {

    private static final String HEADER_RULE = """
            The file MUST start with exactly this header comment, before the package statement:
            /*
             * Auteur : helmi soudana / QAgent
             */
            """;

    /** Un petit modele ecrit des fichiers trop longs, coupes par la limite de tokens : on fixe une taille. */
    private static final String SIZE_RULE = "- Keep the file SHORT: at most 8 test methods, at most 5 rows per "
            + "@CsvSource or @ValueSource, under 150 lines. Prefer a few meaningful cases (nominal, limits, errors).";

    /**
     * Oracle : les valeurs attendues viennent de la specification, jamais du code (sinon le test fige le bug).
     * Exemples et valeurs limites de la specification testes exactement (classes d'equivalence, valeurs limites).
     */
    static final String ORACLE_RULE = """
            - ORACLE: the expected values come ONLY from the specification (Javadoc and comments), NEVER from what
              the implementation does. If the code seems to disagree with the specification, the test MUST still
              expect what the specification says: such a failing test reveals a bug, it is the goal.
            - Test EVERY example written in the specification with exactly the result it gives
              (an example called valid must be accepted, "a -> b" means the result for a is b).
            - Test EVERY limit of every rule exactly: the limit itself and the values just below and just above
              (e.g. "at least 1": test 0 and 1; "from 50 to 100 inclusive": test 49.99, 50, 100 and 100.01).""";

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
            case FIXER -> """
                    You are a senior Java test engineer. You repair a JUnit 5 test class using the real output
                    of the Java compiler or of the test run.
                    The SPECIFICATION of the class under test is its Javadoc and comments: it is the reference.
                    Rules:
                    - Fix every compile error: missing imports, wrong types, wrong names, duplicated method names.
                    - Fix tests that are technically wrong: bad JUnit, Mockito or AssertJ usage, mocking the class
                      under test, wrong parameterized test arguments, unnecessary stubbings.
                    - Fix an assertion only if it contradicts the specification.
                    - NEVER change an assertion that matches the specification just to make it pass. If the code
                      under test behaves differently from its specification, that is a BUG IN THE CODE:
                      keep the assertion unchanged and report it.
                    Answer format:
                    1. If some tests failed at runtime, start with a section:
                       VERDICT
                       - <testMethodName>: BUG - <short reason>
                       - <testMethodName>: TEST_ERROR - <short reason>
                       with one line per failing test method.
                    2. Then ONE complete Java file inside a single ```java block. Keep it short: under 150 lines;
                       remove redundant cases rather than adding new ones.
                    """ + HEADER_RULE;
            case LOCALIZER -> """
                    You are a strict reviewer. You compare one line of code with a slightly modified version of it
                    (a "mutant"), using ONLY the specification (Javadoc and comments) of the class.
                    - MUTANT: the modified line follows the specification and the original line does not:
                      the original line is a bug.
                    - ORIGINAL: the original line follows the specification and the modified line does not.
                    - SAME: the specification does not decide between them.
                    Answer in exactly three lines, in this format (no numbering, no markdown):
                    <MUTANT or ORIGINAL or SAME>
                    QUOTE: "<sentence copied from the specification>"
                    <one short sentence about THIS line>

                    The QUOTE is the sentence of the specification that decides, copied EXACTLY, word for word:
                    it is checked automatically and an invented or paraphrased quote makes your answer invalid.
                    """;
            case JUDGE -> """
                    You are a strict judge. A unit test fails. You decide who is wrong, using ONLY the
                    specification (Javadoc and comments) of the class under test. The implementation is hidden on
                    purpose: do not guess how the code works.
                    - If the value or behaviour the TEST expects is what the specification says, the CODE is wrong.
                    - If the test expects something the specification does not say, or the test is badly written,
                      the TEST is wrong.
                    Answer in exactly three lines, in this format (no numbering, no markdown):
                    <CODE or TEST>
                    QUOTE: "<sentence copied from the specification>"
                    <one short sentence about THIS test>

                    The QUOTE is the sentence of the specification that defines the expected behaviour,
                    copied EXACTLY, word for word: it is checked automatically and an invented or paraphrased
                    quote makes your answer invalid.
                    """;
        };
    }

    /**
     * Demande d'ajouter des tests qui detectent les mutants survivants (analyse de mutation PIT).
     * Chaque mutant est une petite modification du code que les tests actuels ne detectent pas.
     */
    public static String mutantPrompt(SourceUnit source, GeneratedTest test, List<SurvivingMutant> survivors) {
        String[] lines = source.content().split("\\R", -1);
        String list = survivors.stream().limit(10).map(m -> {
            String code = m.line() >= 1 && m.line() <= lines.length ? lines[m.line() - 1].strip() : "";
            return "- line %d in %s(): %s%s".formatted(m.line(), m.method(), m.description(),
                    code.isEmpty() ? "" : "\n    code: " + code);
        }).collect(Collectors.joining("\n"));
        return """
                Mutation testing changed the class under test in small ways ("mutants") and your tests did NOT
                detect these changes. Each one is a bug your tests would miss:
                %s

                Add test methods (keep ALL existing test methods unchanged) that FAIL if one of these changes is
                made: test exact values at the boundaries (e.g. x == limit), check exact results, check that
                exceptions are thrown. The expected values must come from the specification (Javadoc).
                Keep the class name %s and the package %s. Output the COMPLETE test file.
                %s
                Class under test:
                ```java
                %s
                ```
                %s
                Current test code:
                ```java
                %s
                ```
                """.formatted(list, test.testClassName(), test.packageName(), SIZE_RULE, source.content(),
                dependenciesSection(source), test.content());
    }

    /** Question au LOCALISATEUR : la ligne originale ou la ligne mutee respecte-t-elle la specification ? */
    public static String localizePrompt(SourceUnit source, SurvivingMutant mutant, String original, String mutated) {
        String spec = source.specification().isBlank() ? source.content() : source.specification();
        String[] lines = source.content().split("\\R", -1);
        StringBuilder context = new StringBuilder();
        for (int i = Math.max(1, mutant.line() - 3); i <= Math.min(lines.length, mutant.line() + 3); i++) {
            context.append(i == mutant.line() ? ">> " : "   ").append(i).append(": ").append(lines[i - 1]).append('\n');
        }
        return """
                Specification of %s:
                ```java
                %s
                ```

                Code around line %d of method %s() (the line marked >> is the one that changes):
                ```java
                %s```

                Original line %d:
                    %s
                Mutant line %d (%s):
                    %s

                According to the specification only, which line is correct: MUTANT, ORIGINAL or SAME?
                """.formatted(source.className(), spec, mutant.line(), mutant.method(), context,
                mutant.line(), original.strip(), mutant.line(), mutant.description(), mutated.strip());
    }

    /** Question courte au JUGE pour un seul test en echec. */
    public static String judgePrompt(SourceUnit source, String testMethod, String methodCode, List<TestFailure> failures) {
        String spec = source.specification().isBlank() ? source.content() : source.specification();
        String observed = failures.stream()
                .map(f -> "- " + f.message() + (f.location().isBlank() ? "" : "\n  " + f.location().replace("\n", "\n  ")))
                .collect(Collectors.joining("\n"));
        return """
                Specification of %s (implementation hidden):
                ```java
                %s
                ```

                Failing test method %s:
                ```java
                %s
                ```

                Observed failure(s) when running the test against the real code:
                %s

                According to the specification only, who is wrong: the CODE or the TEST?
                """.formatted(source.className(), spec, testMethod,
                methodCode == null || methodCode.isBlank() ? "(source not available)" : methodCode, observed);
    }

    public static String fixPrompt(SourceUnit source, GeneratedTest test, TestRunResult result,
                                   int attempt, int maxAttempts) {
        return fixPrompt(source, test, result, attempt, maxAttempts, Map.of());
    }

    /**
     * @param judged verdicts deja rendus par le JUGE : methode -> true si le CODE a tort (bug, garder l'assertion)
     */
    public static String fixPrompt(SourceUnit source, GeneratedTest test, TestRunResult result,
                                   int attempt, int maxAttempts, Map<String, Boolean> judged) {
        String verdicts = judged.isEmpty() ? "" : "Verdicts of the judge (follow them):\n" + judged.entrySet().stream()
                .map(e -> "- " + e.getKey() + (e.getValue()
                        ? ": BUG in the code - keep this test and its assertions UNCHANGED"
                        : ": TEST_ERROR - fix this test so that it matches the specification"))
                .collect(Collectors.joining("\n")) + "\n";
        String problem = result.outcome() == RunOutcome.COMPILE_ERROR
                ? "The test class does NOT compile. Compiler errors:"
                : "The test class compiles but these tests FAIL (" + String.join(", ", result.failingTests())
                + "). For each failing test, decide BUG (the code violates its specification) or TEST_ERROR"
                + " (the test is wrong). Test output:";
        return """
                Repair attempt %d of %d for the %s test class %s (package %s).
                Keep the class name %s and the package %s.

                %s
                ```
                %s
                ```
                %s
                Class under test (its Javadoc is the specification):
                ```java
                %s
                ```
                %s
                Current test code:
                ```java
                %s
                ```
                """.formatted(
                attempt, maxAttempts,
                test.type().name().toLowerCase(),
                test.testClassName(), test.packageName(),
                test.testClassName(), test.packageName(),
                problem,
                result.feedback(),
                verdicts,
                source.content(),
                dependenciesSection(source),
                test.content());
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
                %s""".formatted(source.className(), source.packageName(), source.kind(), changeContext, source.content(),
                dependenciesSection(source));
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
                %s""".formatted(
                label,
                source.className() + type.classSuffix(),
                source.packageName(),
                source.relativePath(),
                source.kind(),
                rules(type, source.kind()),
                changeContext,
                analysis == null || analysis.isBlank() ? "(none)" : analysis,
                source.content(),
                dependenciesSection(source));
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
                %s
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
                dependenciesSection(source),
                testCode);
    }

    /** Section listant les signatures des types du projet utilises par la classe, vide s'il n'y en a pas. */
    static String dependenciesSection(SourceUnit source) {
        if (source.dependencies().isBlank()) {
            return "";
        }
        return """

                Project types used by this class (signatures only, bodies omitted).
                Use EXACTLY these names, constructors, methods and enum constants; do not invent others:
                ```java
                %s
                ```
                """.formatted(source.dependencies());
    }

    private static String rules(TestType type, SourceKind kind) {
        if (type == TestType.UNIT) {
            return """
                    - JUnit 5 + Mockito (@ExtendWith(MockitoExtension.class)) + AssertJ. No Spring context.
                    - Mock collaborators (services, repositories, ports) with @Mock and inject with @InjectMocks,
                      or build the object manually when it has no collaborator.
                    - NEVER mock the class under test, enums, records, DTOs or value objects (BigDecimal, String...):
                      use real instances and real enum constants.
                    - Cover nominal cases, edge cases, null / empty inputs and every exception path.
                    %s
                    - Use @ParameterizedTest when several inputs share the same behaviour.
                    - Name tests should_<expectedResult>_when_<condition> and use Given / When / Then comments.
                    - No network, no database, no filesystem, no Thread.sleep.
                    %s
                    - Output the full file with all imports.""".formatted(ORACLE_RULE.strip(), SIZE_RULE);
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
                %s
                - %s
                - Output the full file with all imports.""".formatted(specific, ORACLE_RULE.strip(), SIZE_RULE.substring(2));
    }
}
