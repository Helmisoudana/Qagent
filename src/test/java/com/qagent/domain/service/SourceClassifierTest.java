/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.domain.service;

import com.qagent.domain.model.DeclarationKind;
import com.qagent.domain.model.JavaTypeInfo;
import com.qagent.domain.model.SourceKind;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class SourceClassifierTest {

    private static JavaTypeInfo type(String name, DeclarationKind kind, Set<String> annotations,
                                     List<String> supertypes, int methods, boolean main) {
        return new JavaTypeInfo("com.x", name, kind, annotations, supertypes, methods, main);
    }

    @ParameterizedTest
    @CsvSource({
            "RestController, CONTROLLER",
            "RestControllerAdvice, CONTROLLER",
            "Service, SERVICE",
            "Repository, REPOSITORY",
            "Entity, ENTITY",
            "Configuration, CONFIGURATION",
            "Component, COMPONENT"
    })
    void should_classify_by_annotation(String annotation, SourceKind expected) {
        assertThat(SourceClassifier.classify(type("Foo", DeclarationKind.CLASS, Set.of(annotation), List.of(), 1, false)))
                .isEqualTo(expected);
    }

    @Test
    void should_classify_spring_data_interface_as_repository() {
        assertThat(SourceClassifier.classify(type("FooRepository", DeclarationKind.INTERFACE, Set.of(),
                List.of("JpaRepository"), 0, false))).isEqualTo(SourceKind.REPOSITORY);
    }

    @ParameterizedTest
    @CsvSource({"PaymentAdapter, ADAPTER", "GenerateUseCase, PORT", "OrderPort, PORT", "Money, OTHER"})
    void should_classify_by_name_when_no_annotation(String name, SourceKind expected) {
        assertThat(SourceClassifier.classify(type(name, DeclarationKind.CLASS, Set.of(), List.of(), 1, false)))
                .isEqualTo(expected);
    }

    @Test
    void should_be_testable_when_type_has_concrete_methods() {
        assertThat(SourceClassifier.isTestable(type("Calc", DeclarationKind.CLASS, Set.of(), List.of(), 2, false))).isTrue();
    }

    @Test
    void should_not_be_testable_when_no_concrete_method() {
        assertThat(SourceClassifier.isTestable(type("NotFound", DeclarationKind.CLASS, Set.of(), List.of(), 0, false))).isFalse();
    }

    @Test
    void should_not_be_testable_when_spring_boot_main() {
        assertThat(SourceClassifier.isTestable(type("App", DeclarationKind.CLASS, Set.of(), List.of(), 3, true))).isFalse();
    }

    @Test
    void should_not_be_testable_when_annotation_declaration() {
        assertThat(SourceClassifier.isTestable(type("Audit", DeclarationKind.ANNOTATION, Set.of(), List.of(), 1, false))).isFalse();
    }

    @ParameterizedTest
    @CsvSource({"src/main/java/com/x/package-info.java, true", "src/main/java/module-info.java, true",
            "src/main/java/com/x/Foo.java, false"})
    void should_ignore_package_and_module_info(String path, boolean ignored) {
        assertThat(SourceClassifier.isIgnoredFile(path)).isEqualTo(ignored);
    }
}
