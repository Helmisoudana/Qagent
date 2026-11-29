/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.infrastructure.adapter.out.parser;

import com.github.javaparser.JavaParser;
import com.github.javaparser.ParseResult;
import com.github.javaparser.ParserConfiguration;
import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.body.AnnotationDeclaration;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.ast.body.EnumDeclaration;
import com.github.javaparser.ast.body.MethodDeclaration;
import com.github.javaparser.ast.body.RecordDeclaration;
import com.github.javaparser.ast.body.TypeDeclaration;
import com.github.javaparser.ast.type.ClassOrInterfaceType;
import com.qagent.domain.exception.QAgentException;
import com.qagent.domain.model.DeclarationKind;
import com.qagent.domain.model.JavaTypeInfo;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/** Extrait les faits utiles (package, type, annotations, methodes) d'un fichier Java avec JavaParser. */
@Component
public class JavaParserTypeAnalyzer {

    public JavaTypeInfo analyze(String relativePath, String content) {
        // JavaParser n'est pas thread-safe : une instance par analyse.
        JavaParser parser = new JavaParser(new ParserConfiguration()
                .setLanguageLevel(ParserConfiguration.LanguageLevel.JAVA_17));
        ParseResult<CompilationUnit> result = parser.parse(content);
        if (!result.isSuccessful() || result.getResult().isEmpty()) {
            throw new QAgentException("Unable to parse " + relativePath + ": " + result.getProblems());
        }
        CompilationUnit cu = result.getResult().get();

        String fileName = relativePath.substring(relativePath.replace('\\', '/').lastIndexOf('/') + 1);
        String expectedName = fileName.endsWith(".java") ? fileName.substring(0, fileName.length() - 5) : fileName;

        TypeDeclaration<?> type = cu.getTypes().stream()
                .filter(t -> t.getNameAsString().equals(expectedName))
                .findFirst()
                .or(() -> cu.getTypes().stream().findFirst())
                .orElseThrow(() -> new QAgentException("No type declared in " + relativePath));

        String packageName = cu.getPackageDeclaration().map(p -> p.getNameAsString()).orElse("");

        Set<String> annotations = type.getAnnotations().stream()
                .map(a -> a.getName().getIdentifier())
                .collect(Collectors.toSet());

        int concreteMethods = (int) type.getMethods().stream()
                .filter(m -> m.getBody().isPresent())
                .filter(m -> !isMain(m))
                .count();

        boolean springBootMain = type.getMethods().stream()
                .filter(JavaParserTypeAnalyzer::isMain)
                .anyMatch(m -> m.getBody().map(b -> b.toString().contains("SpringApplication.run")).orElse(false));

        return new JavaTypeInfo(packageName, type.getNameAsString(), declarationOf(type),
                annotations, supertypesOf(type), concreteMethods, springBootMain);
    }

    private static boolean isMain(MethodDeclaration m) {
        return m.isStatic() && m.getNameAsString().equals("main") && m.getParameters().size() == 1;
    }

    private static DeclarationKind declarationOf(TypeDeclaration<?> type) {
        if (type instanceof ClassOrInterfaceDeclaration c) {
            return c.isInterface() ? DeclarationKind.INTERFACE : DeclarationKind.CLASS;
        }
        if (type instanceof EnumDeclaration) {
            return DeclarationKind.ENUM;
        }
        if (type instanceof RecordDeclaration) {
            return DeclarationKind.RECORD;
        }
        if (type instanceof AnnotationDeclaration) {
            return DeclarationKind.ANNOTATION;
        }
        return DeclarationKind.CLASS;
    }

    private static List<String> supertypesOf(TypeDeclaration<?> type) {
        List<ClassOrInterfaceType> types = new ArrayList<>();
        if (type instanceof ClassOrInterfaceDeclaration c) {
            types.addAll(c.getExtendedTypes());
            types.addAll(c.getImplementedTypes());
        } else if (type instanceof EnumDeclaration e) {
            types.addAll(e.getImplementedTypes());
        } else if (type instanceof RecordDeclaration r) {
            types.addAll(r.getImplementedTypes());
        }
        return types.stream().map(t -> t.getName().getIdentifier()).toList();
    }
}
