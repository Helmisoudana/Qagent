/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.infrastructure.adapter.out.parser;

import com.github.javaparser.JavaParser;
import com.github.javaparser.ParseResult;
import com.github.javaparser.ParserConfiguration;
import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.body.MethodDeclaration;
import com.github.javaparser.printer.lexicalpreservation.LexicalPreservingPrinter;
import com.qagent.application.port.out.TestCodeEditorPort;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Retire des methodes de test avec JavaParser en conservant la mise en forme du reste du fichier. */
@Component
public class JavaParserTestCodeEditor implements TestCodeEditorPort {

    private static final Set<String> TEST_ANNOTATIONS =
            Set.of("Test", "ParameterizedTest", "RepeatedTest", "TestFactory", "TestTemplate");

    @Override
    public Optional<String> removeTestMethods(String testCode, Set<String> methodNames) {
        ParseResult<CompilationUnit> result = new JavaParser(new ParserConfiguration()
                .setLanguageLevel(ParserConfiguration.LanguageLevel.JAVA_17)).parse(testCode);
        if (!result.isSuccessful() || result.getResult().isEmpty()) {
            return Optional.empty();
        }
        CompilationUnit cu = LexicalPreservingPrinter.setup(result.getResult().get());

        List<MethodDeclaration> tests = cu.findAll(MethodDeclaration.class, JavaParserTestCodeEditor::isTest);
        List<MethodDeclaration> toRemove = tests.stream()
                .filter(m -> methodNames.contains(m.getNameAsString()))
                .toList();
        if (toRemove.size() == tests.size()) {
            return Optional.empty();
        }
        toRemove.forEach(MethodDeclaration::remove);
        return Optional.of(LexicalPreservingPrinter.print(cu));
    }

    @Override
    public Optional<String> methodSource(String testCode, String methodName) {
        ParseResult<CompilationUnit> result = new JavaParser(new ParserConfiguration()
                .setLanguageLevel(ParserConfiguration.LanguageLevel.JAVA_17)).parse(testCode);
        if (!result.isSuccessful() || result.getResult().isEmpty()) {
            return Optional.empty();
        }
        return result.getResult().get().findFirst(MethodDeclaration.class,
                m -> m.getNameAsString().equals(methodName)).map(MethodDeclaration::toString);
    }

    private static boolean isTest(MethodDeclaration method) {
        return method.getAnnotations().stream().anyMatch(a -> TEST_ANNOTATIONS.contains(a.getName().getIdentifier()));
    }
}
