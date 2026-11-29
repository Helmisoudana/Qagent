/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.infrastructure.adapter.out.parser;

import com.github.javaparser.JavaParser;
import com.github.javaparser.ParseResult;
import com.github.javaparser.ParserConfiguration;
import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.ImportDeclaration;
import com.github.javaparser.ast.Modifier;
import com.github.javaparser.ast.body.FieldDeclaration;
import com.github.javaparser.ast.body.TypeDeclaration;
import com.github.javaparser.ast.body.VariableDeclarator;
import com.github.javaparser.StaticJavaParser;
import com.github.javaparser.ast.expr.AnnotationExpr;
import com.github.javaparser.ast.expr.AssignExpr;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.FieldAccessExpr;
import com.github.javaparser.ast.expr.MethodCallExpr;
import com.github.javaparser.ast.expr.NameExpr;
import com.github.javaparser.ast.stmt.ExpressionStmt;
import com.github.javaparser.printer.lexicalpreservation.LexicalPreservingPrinter;
import com.qagent.application.port.out.TestRepairPort;
import com.qagent.domain.model.CompileError;
import com.qagent.domain.model.SourceUnit;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reparations sans IA des erreurs "cannot find symbol" les plus frequentes dans les tests generes :
 * <ol>
 *   <li>classe sans import (BigDecimal, CompteType, Test, Mock...) : ajout de l'import ;</li>
 *   <li>methode statique sans import (assertThat, when, assertEquals...) : ajout de l'import statique ;</li>
 *   <li>constante de la classe testee sans prefixe (FRAIS_MAX) : remplacee par CalculateurFrais.FRAIS_MAX.</li>
 * </ol>
 */
@Component
public class JavaParserTestRepairer implements TestRepairPort {

    private static final Pattern DEPENDENCY_HEADER = Pattern.compile("^// ([\\w.]+)$", Pattern.MULTILINE);
    private static final Pattern DEPENDENCY_ENUM = Pattern.compile("\\benum (\\w+)[^{]*\\{\\s*([^}]*)");
    private static final Pattern DEPENDENCY_RECORD = Pattern.compile("\\brecord (\\w+)\\s*\\(");

    /** Objets valeur du JDK, avec leur valeur par defaut quand un champ n'est jamais affecte. */
    private static final Map<String, String> VALUE_TYPES = Map.ofEntries(
            Map.entry("String", "\"\""), Map.entry("BigDecimal", "BigDecimal.ZERO"),
            Map.entry("BigInteger", "BigInteger.ZERO"), Map.entry("Integer", "0"), Map.entry("Long", "0L"),
            Map.entry("Double", "0.0"), Map.entry("Boolean", "false"), Map.entry("UUID", ""),
            Map.entry("Instant", ""), Map.entry("LocalDate", ""), Map.entry("LocalDateTime", ""),
            Map.entry("Duration", ""), Map.entry("Optional", ""));

    /** Types courants dans un test : JDK, JUnit 5, Mockito, Spring Boot Test. */
    private static final Map<String, String> KNOWN_TYPES = new HashMap<>();
    /** Methodes utilisees en import statique dans les tests. */
    private static final Map<String, String> STATIC_METHODS = new HashMap<>();

    static {
        register(KNOWN_TYPES, "java.math", "BigDecimal", "BigInteger", "RoundingMode", "MathContext");
        register(KNOWN_TYPES, "java.util", "List", "Map", "Set", "Optional", "ArrayList", "HashMap", "HashSet",
                "LinkedHashMap", "Arrays", "Collections", "UUID", "Objects", "Collection");
        register(KNOWN_TYPES, "java.util.stream", "Stream", "Collectors", "IntStream");
        register(KNOWN_TYPES, "java.time", "Instant", "LocalDate", "LocalDateTime", "Clock", "ZoneOffset", "ZoneId",
                "Duration", "Period");
        register(KNOWN_TYPES, "java.nio.file", "Path", "Files", "Paths");
        register(KNOWN_TYPES, "org.junit.jupiter.api", "Test", "BeforeEach", "AfterEach", "BeforeAll", "AfterAll",
                "DisplayName", "Nested", "Disabled", "TestInstance", "Assertions");
        register(KNOWN_TYPES, "org.junit.jupiter.api.extension", "ExtendWith");
        register(KNOWN_TYPES, "org.junit.jupiter.api.io", "TempDir");
        register(KNOWN_TYPES, "org.junit.jupiter.params", "ParameterizedTest");
        register(KNOWN_TYPES, "org.junit.jupiter.params.provider", "CsvSource", "ValueSource", "MethodSource",
                "NullSource", "EmptySource", "NullAndEmptySource", "EnumSource", "Arguments");
        register(KNOWN_TYPES, "org.mockito", "Mock", "InjectMocks", "Spy", "Captor", "ArgumentCaptor", "Mockito",
                "InOrder");
        register(KNOWN_TYPES, "org.mockito.junit.jupiter", "MockitoExtension");
        register(KNOWN_TYPES, "org.springframework.boot.test.context", "SpringBootTest");
        register(KNOWN_TYPES, "org.springframework.boot.test.autoconfigure.web.servlet", "WebMvcTest",
                "AutoConfigureMockMvc");
        register(KNOWN_TYPES, "org.springframework.boot.test.autoconfigure.orm.jpa", "DataJpaTest", "TestEntityManager");
        register(KNOWN_TYPES, "org.springframework.boot.test.mock.mockito", "MockBean");
        register(KNOWN_TYPES, "org.springframework.test.web.servlet", "MockMvc");
        register(KNOWN_TYPES, "org.springframework.test.context", "ActiveProfiles");
        register(KNOWN_TYPES, "org.springframework.http", "MediaType", "HttpStatus");
        register(KNOWN_TYPES, "org.springframework.beans.factory.annotation", "Autowired");

        register(STATIC_METHODS, "org.assertj.core.api.Assertions", "assertThat", "assertThatThrownBy",
                "assertThatCode", "assertThatExceptionOfType", "assertThatIllegalArgumentException",
                "assertThatNullPointerException", "within", "tuple", "entry");
        register(STATIC_METHODS, "org.junit.jupiter.api.Assertions", "assertEquals", "assertNotEquals", "assertTrue",
                "assertFalse", "assertNull", "assertNotNull", "assertThrows", "assertDoesNotThrow", "assertSame",
                "assertNotSame", "assertAll", "assertArrayEquals", "assertIterableEquals");
        register(STATIC_METHODS, "org.mockito.Mockito", "when", "verify", "mock", "spy", "times", "never", "atLeast",
                "atLeastOnce", "atMost", "doThrow", "doReturn", "doNothing", "doAnswer", "verifyNoInteractions",
                "verifyNoMoreInteractions", "inOrder", "reset", "lenient");
        register(STATIC_METHODS, "org.mockito.ArgumentMatchers", "any", "anyString", "anyInt", "anyLong", "anyList",
                "anyBoolean", "anyDouble", "eq", "isNull", "notNull", "argThat");
        register(STATIC_METHODS, "org.junit.jupiter.params.provider.Arguments", "arguments");
        register(STATIC_METHODS, "org.springframework.test.web.servlet.request.MockMvcRequestBuilders",
                "get", "post", "put", "delete", "patch");
        register(STATIC_METHODS, "org.springframework.test.web.servlet.result.MockMvcResultMatchers",
                "status", "jsonPath");
    }

    private static void register(Map<String, String> map, String owner, String... names) {
        for (String name : names) {
            map.put(name, owner + "." + name);
        }
    }

    @Override
    public Optional<Repair> repair(String testCode, List<CompileError> errors, SourceUnit source) {
        Optional<CompilationUnit> parsed = parse(testCode);
        if (parsed.isEmpty() || errors.isEmpty()) {
            return Optional.empty();
        }
        CompilationUnit cu = LexicalPreservingPrinter.setup(parsed.get());
        String testPackage = cu.getPackageDeclaration().map(p -> p.getNameAsString()).orElse("");

        Map<String, String> projectTypes = projectTypes(source);
        Set<String> constants = accessibleStaticFields(source);
        Set<String> declaredInTest = new LinkedHashSet<>();
        cu.findAll(VariableDeclarator.class).forEach(v -> declaredInTest.add(v.getNameAsString()));

        Set<String> repairs = new LinkedHashSet<>();
        for (CompileError error : errors) {
            if (!error.isMissingSymbol()) {
                continue;
            }
            String kind = error.symbolKind();
            String name = error.symbolName();
            if (name.isEmpty()) {
                continue;
            }
            if (kind.equals("variable") && constants.contains(name) && !declaredInTest.contains(name)) {
                if (qualifyConstant(cu, source.className(), name)) {
                    repairs.add(source.className() + "." + name);
                }
            } else if (kind.equals("class") || kind.equals("variable") && Character.isUpperCase(name.charAt(0))) {
                String fqn = projectTypes.getOrDefault(name, KNOWN_TYPES.get(name));
                if (fqn != null && !samePackage(fqn, testPackage) && !imported(cu, fqn, false)) {
                    cu.addImport(fqn);
                    repairs.add("import " + fqn);
                }
            } else if (kind.equals("method")) {
                String member = STATIC_METHODS.get(name);
                if (member != null && !imported(cu, member, true)) {
                    cu.addImport(member, true, false);
                    repairs.add("import static " + member);
                }
            }
        }
        if (repairs.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new Repair(LexicalPreservingPrinter.print(cu), new ArrayList<>(repairs)));
    }

    @Override
    public Optional<Repair> normalize(String testCode, SourceUnit source) {
        Optional<CompilationUnit> parsed = parse(testCode);
        if (parsed.isEmpty()) {
            return Optional.empty();
        }
        CompilationUnit cu = LexicalPreservingPrinter.setup(parsed.get());
        Map<String, String> valueTypes = valueTypes(source);
        Set<String> repairs = new LinkedHashSet<>();

        // 1. @Mock sur un objet valeur : on utilise une vraie valeur.
        Map<String, String> unmocked = new LinkedHashMap<>();
        for (FieldDeclaration field : cu.findAll(FieldDeclaration.class)) {
            Optional<AnnotationExpr> mock = field.getAnnotationByName("Mock");
            String type = field.getElementType().asString();
            if (mock.isPresent() && valueTypes.containsKey(type)) {
                mock.get().remove();
                field.getVariables().forEach(v -> unmocked.put(v.getNameAsString(), type));
                repairs.add("no @Mock on value type " + type);
            }
        }

        // 1 bis. @Mock sur la classe testee : on teste alors un mock et non le vrai code -> @InjectMocks.
        Set<String> classUnderTest = new LinkedHashSet<>();
        for (FieldDeclaration field : cu.findAll(FieldDeclaration.class)) {
            Optional<AnnotationExpr> mock = field.getAnnotationByName("Mock");
            if (mock.isPresent() && field.getElementType().asString().equals(source.className())) {
                mock.get().remove();
                if (field.getAnnotationByName("InjectMocks").isEmpty()) {
                    field.addMarkerAnnotation("InjectMocks");
                }
                field.getVariables().forEach(v -> classUnderTest.add(v.getNameAsString()));
                repairs.add("@Mock " + source.className() + " -> @InjectMocks (real class under test)");
            }
        }
        if (!classUnderTest.isEmpty()) {
            // Simuler une methode de la classe testee n'a pas de sens : la ligne when(...) est supprimee.
            for (MethodCallExpr stub : cu.findAll(MethodCallExpr.class,
                    c -> c.getNameAsString().startsWith("then") && c.getScope().isPresent())) {
                Optional<MethodCallExpr> when = stub.getScope().filter(Expression::isMethodCallExpr)
                        .map(Expression::asMethodCallExpr)
                        .filter(c -> c.getNameAsString().equals("when") && c.getArguments().size() == 1)
                        .filter(c -> c.getArgument(0).isMethodCallExpr());
                Optional<String> target = when.flatMap(c -> c.getArgument(0).asMethodCallExpr().getScope())
                        .filter(Expression::isNameExpr).map(e -> e.asNameExpr().getNameAsString());
                Optional<ExpressionStmt> statement = stub.findAncestor(ExpressionStmt.class)
                        .filter(s -> s.getExpression() == stub);
                if (target.isPresent() && classUnderTest.contains(target.get()) && statement.isPresent()) {
                    statement.get().remove();
                    repairs.add("removed stubbing of the class under test");
                }
            }
            addIfMissing(cu, "org.mockito.InjectMocks");
            boolean initialized = testCode.contains("MockitoExtension") || testCode.contains("openMocks")
                    || testCode.contains("initMocks");
            if (!initialized) {
                cu.getTypes().stream().findFirst().ifPresent(t -> t.addSingleMemberAnnotation("ExtendWith",
                        StaticJavaParser.parseExpression("MockitoExtension.class")));
                addIfMissing(cu, "org.junit.jupiter.api.extension.ExtendWith");
                addIfMissing(cu, "org.mockito.junit.jupiter.MockitoExtension");
                repairs.add("@ExtendWith(MockitoExtension.class)");
            }
        }

        // 2. when(variable).thenReturn(v) : ce n'est pas un appel de methode, on affecte la valeur.
        Set<String> assigned = new LinkedHashSet<>();
        for (MethodCallExpr thenReturn : cu.findAll(MethodCallExpr.class, c -> c.getNameAsString().equals("thenReturn"))) {
            Optional<MethodCallExpr> when = thenReturn.getScope()
                    .filter(Expression::isMethodCallExpr).map(Expression::asMethodCallExpr)
                    .filter(c -> c.getNameAsString().equals("when") && c.getArguments().size() == 1)
                    .filter(c -> c.getArgument(0).isNameExpr());
            Optional<ExpressionStmt> statement = thenReturn.findAncestor(ExpressionStmt.class)
                    .filter(s -> s.getExpression() == thenReturn);
            if (when.isEmpty() || statement.isEmpty() || thenReturn.getArguments().isEmpty()) {
                continue;
            }
            NameExpr target = when.get().getArgument(0).asNameExpr();
            statement.get().setExpression(new AssignExpr(target.clone(), thenReturn.getArgument(0).clone(),
                    AssignExpr.Operator.ASSIGN));
            assigned.add(target.getNameAsString());
            repairs.add("when(" + target.getNameAsString() + ").thenReturn(...) -> assignment");
        }
        cu.findAll(AssignExpr.class).forEach(a -> {
            if (a.getTarget().isNameExpr()) {
                assigned.add(a.getTarget().asNameExpr().getNameAsString());
            }
        });

        // 3. Un champ qui n'est plus un mock et n'est jamais affecte recoit une valeur par defaut.
        for (FieldDeclaration field : cu.findAll(FieldDeclaration.class)) {
            for (VariableDeclarator variable : field.getVariables()) {
                String name = variable.getNameAsString();
                String defaultValue = valueTypes.get(unmocked.getOrDefault(name, ""));
                if (unmocked.containsKey(name) && !assigned.contains(name) && variable.getInitializer().isEmpty()
                        && defaultValue != null && !defaultValue.isEmpty()) {
                    variable.setInitializer(StaticJavaParser.parseExpression(defaultValue));
                    repairs.add(name + " = " + defaultValue);
                }
            }
        }

        if (repairs.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new Repair(LexicalPreservingPrinter.print(cu), new ArrayList<>(repairs)));
    }

    /**
     * Objets valeur qu'il ne faut jamais "mocker", avec leur valeur par defaut (vide si aucune) :
     * types courants du JDK, enums (premiere constante) et records du projet.
     */
    private static Map<String, String> valueTypes(SourceUnit source) {
        Map<String, String> types = new HashMap<>(VALUE_TYPES);
        Matcher enumMatcher = DEPENDENCY_ENUM.matcher(source.dependencies());
        while (enumMatcher.find()) {
            String first = enumMatcher.group(2).split("[,;\\s]+")[0].strip();
            types.put(enumMatcher.group(1), first.isEmpty() ? "" : enumMatcher.group(1) + "." + first);
        }
        Matcher recordMatcher = DEPENDENCY_RECORD.matcher(source.dependencies());
        while (recordMatcher.find()) {
            types.put(recordMatcher.group(1), "");
        }
        return types;
    }

    /** Types du projet connus pour cette classe : ses imports, les signatures de ses dependances, elle-meme. */
    private static Map<String, String> projectTypes(SourceUnit source) {
        Map<String, String> types = new HashMap<>();
        parse(source.content()).ifPresent(cu -> cu.getImports().stream()
                .filter(i -> !i.isStatic() && !i.isAsterisk())
                .map(ImportDeclaration::getNameAsString)
                .forEach(fqn -> types.put(simpleName(fqn), fqn)));
        Matcher m = DEPENDENCY_HEADER.matcher(source.dependencies());
        while (m.find()) {
            types.put(simpleName(m.group(1)), m.group(1));
        }
        String self = source.packageName().isEmpty() ? source.className() : source.packageName() + "." + source.className();
        types.put(source.className(), self);
        return types;
    }

    /** Champs statiques non prives de la classe testee (constantes utilisables depuis un test du meme package). */
    private static Set<String> accessibleStaticFields(SourceUnit source) {
        Set<String> fields = new LinkedHashSet<>();
        parse(source.content()).ifPresent(cu -> cu.getTypes().stream()
                .filter(t -> t.getNameAsString().equals(source.className()))
                .findFirst()
                .map(TypeDeclaration::getFields)
                .orElse(List.of())
                .stream()
                .filter(FieldDeclaration::isStatic)
                .filter(f -> !f.hasModifier(Modifier.Keyword.PRIVATE))
                .forEach(f -> f.getVariables().forEach(v -> fields.add(v.getNameAsString()))));
        return fields;
    }

    private static boolean qualifyConstant(CompilationUnit cu, String className, String name) {
        List<NameExpr> uses = cu.findAll(NameExpr.class, n -> n.getNameAsString().equals(name));
        uses.forEach(n -> n.replace(new FieldAccessExpr(new NameExpr(className), name)));
        return !uses.isEmpty();
    }

    private static void addIfMissing(CompilationUnit cu, String fqn) {
        if (!imported(cu, fqn, false)) {
            cu.addImport(fqn);
        }
    }

    private static boolean imported(CompilationUnit cu, String name, boolean isStatic) {
        String owner = name.substring(0, name.lastIndexOf('.'));
        return cu.getImports().stream().anyMatch(i -> i.isStatic() == isStatic
                && (i.getNameAsString().equals(name) || i.isAsterisk() && i.getNameAsString().equals(owner)));
    }

    private static boolean samePackage(String fqn, String testPackage) {
        int dot = fqn.lastIndexOf('.');
        return dot > 0 && fqn.substring(0, dot).equals(testPackage);
    }

    private static String simpleName(String fqn) {
        return fqn.substring(fqn.lastIndexOf('.') + 1);
    }

    private static Optional<CompilationUnit> parse(String content) {
        ParseResult<CompilationUnit> result = new JavaParser(new ParserConfiguration()
                .setLanguageLevel(ParserConfiguration.LanguageLevel.JAVA_17)).parse(content);
        return result.isSuccessful() ? result.getResult() : Optional.empty();
    }
}
