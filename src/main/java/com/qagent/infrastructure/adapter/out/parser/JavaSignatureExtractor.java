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
import com.github.javaparser.ast.NodeList;
import com.github.javaparser.ast.body.BodyDeclaration;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.ast.body.ConstructorDeclaration;
import com.github.javaparser.ast.body.EnumConstantDeclaration;
import com.github.javaparser.ast.body.EnumDeclaration;
import com.github.javaparser.ast.body.FieldDeclaration;
import com.github.javaparser.ast.body.MethodDeclaration;
import com.github.javaparser.ast.body.Parameter;
import com.github.javaparser.ast.body.RecordDeclaration;
import com.github.javaparser.ast.body.TypeDeclaration;
import com.github.javaparser.ast.nodeTypes.NodeWithModifiers;
import com.github.javaparser.ast.type.ClassOrInterfaceType;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Resume d'un type Java sans le corps des methodes : ce que l'IA doit connaitre pour utiliser
 * correctement une classe du projet (constantes d'enum, constructeurs, methodes, champs publics).
 *
 * <pre>
 * // com.demo.banque.domain.CompteType
 * public enum CompteType { COURANT, EPARGNE }
 * </pre>
 */
@Component
public class JavaSignatureExtractor {

    private static final int MAX_JAVADOC = 300;

    /** Imports simples (non statiques, sans *) declares par le fichier. */
    public List<String> imports(String content) {
        return parse(content).map(cu -> cu.getImports().stream()
                        .filter(i -> !i.isStatic() && !i.isAsterisk())
                        .map(ImportDeclaration::getNameAsString)
                        .toList())
                .orElse(List.of());
    }

    /** Packages importes avec * (ex. "com.demo.domain" pour import com.demo.domain.*). */
    public List<String> wildcardImports(String content) {
        return parse(content).map(cu -> cu.getImports().stream()
                        .filter(i -> !i.isStatic() && i.isAsterisk())
                        .map(ImportDeclaration::getNameAsString)
                        .toList())
                .orElse(List.of());
    }

    /** Noms simples des types utilises dans le fichier (declarations, generiques, appels statiques...). */
    public Set<String> referencedTypeNames(String content) {
        Optional<CompilationUnit> cu = parse(content);
        if (cu.isEmpty()) {
            return Set.of();
        }
        Set<String> names = new LinkedHashSet<>();
        cu.get().findAll(ClassOrInterfaceType.class).forEach(t -> names.add(t.getName().getIdentifier()));
        cu.get().findAll(com.github.javaparser.ast.expr.NameExpr.class)
                .forEach(n -> names.add(n.getName().getIdentifier()));
        return names;
    }

    /** Signature du type principal du fichier, ou vide si le fichier ne se lit pas. */
    public Optional<String> signature(String qualifiedName, String content) {
        Optional<CompilationUnit> cu = parse(content);
        if (cu.isEmpty() || cu.get().getTypes().isEmpty()) {
            return Optional.empty();
        }
        String simpleName = qualifiedName.substring(qualifiedName.lastIndexOf('.') + 1);
        TypeDeclaration<?> type = cu.get().getTypes().stream()
                .filter(t -> t.getNameAsString().equals(simpleName))
                .findFirst()
                .orElse(cu.get().getTypes().get(0));

        StringBuilder sb = new StringBuilder("// ").append(qualifiedName).append('\n');
        type.getJavadoc().map(j -> j.getDescription().toText().strip())
                .filter(text -> !text.isBlank())
                .ifPresent(text -> sb.append("/** ").append(shorten(text)).append(" */\n"));
        type.getAnnotations().forEach(a -> sb.append('@').append(a.getName().getIdentifier()).append('\n'));
        sb.append(header(type));

        List<String> members = new ArrayList<>();
        if (type instanceof EnumDeclaration e) {
            String constants = e.getEntries().stream().map(EnumConstantDeclaration::getNameAsString)
                    .collect(Collectors.joining(", "));
            if (e.getMembers().isEmpty()) {
                return Optional.of(sb.append(" { ").append(constants).append(" }\n").toString());
            }
            members.add(constants + ";");
        }
        for (BodyDeclaration<?> member : type.getMembers()) {
            memberSignature(member).ifPresent(members::add);
        }
        sb.append(" {\n");
        members.forEach(m -> sb.append("    ").append(m).append('\n'));
        return Optional.of(sb.append("}\n").toString());
    }

    /**
     * Specification d'une classe : Javadoc complete du type et de chaque membre non prive, avec les signatures,
     * sans aucun corps de methode. C'est ce que dit le code qu'il fait, pas ce qu'il fait reellement.
     */
    public Optional<String> specification(String qualifiedName, String content) {
        Optional<CompilationUnit> cu = parse(content);
        if (cu.isEmpty() || cu.get().getTypes().isEmpty()) {
            return Optional.empty();
        }
        String simpleName = qualifiedName.substring(qualifiedName.lastIndexOf('.') + 1);
        TypeDeclaration<?> type = cu.get().getTypes().stream()
                .filter(t -> t.getNameAsString().equals(simpleName))
                .findFirst()
                .orElse(cu.get().getTypes().get(0));

        StringBuilder sb = new StringBuilder();
        type.getJavadoc().ifPresent(j -> sb.append(javadocBlock(j.toText(), "")));
        type.getAnnotations().forEach(a -> sb.append('@').append(a.getName().getIdentifier()).append('\n'));
        sb.append(header(type)).append(" {\n");
        if (type instanceof EnumDeclaration e) {
            sb.append("    ").append(e.getEntries().stream().map(EnumConstantDeclaration::getNameAsString)
                    .collect(Collectors.joining(", "))).append(";\n");
        }
        for (BodyDeclaration<?> member : type.getMembers()) {
            Optional<String> signature = memberSignature(member);
            if (signature.isEmpty()) {
                continue;
            }
            if (member instanceof com.github.javaparser.ast.nodeTypes.NodeWithJavadoc<?> documented) {
                documented.getJavadoc().ifPresent(j -> sb.append(javadocBlock(j.toText(), "    ")));
            }
            sb.append("    ").append(signature.get()).append('\n');
        }
        return Optional.of(sb.append("}\n").toString());
    }

    private static String javadocBlock(String text, String indent) {
        StringBuilder sb = new StringBuilder(indent).append("/**\n");
        text.strip().lines().forEach(line -> sb.append(indent).append(" * ").append(line.strip()).append('\n'));
        return sb.append(indent).append(" */\n").toString();
    }

    private static String header(TypeDeclaration<?> type) {
        String modifiers = modifiers(type.getModifiers());
        if (type instanceof RecordDeclaration r) {
            String components = r.getParameters().stream().map(Parameter::toString).collect(Collectors.joining(", "));
            return modifiers + "record " + r.getNameAsString() + "(" + components + ")" + implemented(r.getImplementedTypes());
        }
        if (type instanceof EnumDeclaration e) {
            return modifiers + "enum " + e.getNameAsString() + implemented(e.getImplementedTypes());
        }
        if (type instanceof ClassOrInterfaceDeclaration c) {
            String keyword = c.isInterface() ? "interface " : "class ";
            String generics = c.getTypeParameters().isEmpty() ? ""
                    : c.getTypeParameters().stream().map(Object::toString).collect(Collectors.joining(", ", "<", ">"));
            String extended = c.getExtendedTypes().isEmpty() ? ""
                    : " extends " + c.getExtendedTypes().stream().map(Object::toString).collect(Collectors.joining(", "));
            return modifiers + keyword + c.getNameAsString() + generics + extended + implemented(c.getImplementedTypes());
        }
        return modifiers + "@interface " + type.getNameAsString();
    }

    private static Optional<String> memberSignature(BodyDeclaration<?> member) {
        if (member instanceof NodeWithModifiers<?> m && m.hasModifier(Modifier.Keyword.PRIVATE)) {
            return Optional.empty();
        }
        if (member instanceof ConstructorDeclaration c) {
            return Optional.of(c.getDeclarationAsString(true, true, true) + ";");
        }
        if (member instanceof MethodDeclaration m) {
            return Optional.of(m.getDeclarationAsString(true, true, true) + ";");
        }
        if (member instanceof FieldDeclaration f) {
            boolean constant = f.isStatic() && f.isFinal();
            if (!f.isPublic() && !constant) {
                return Optional.empty();
            }
            String vars = f.getVariables().stream()
                    .map(v -> v.getNameAsString() + (constant ? v.getInitializer().map(i -> " = " + shorten(i.toString())).orElse("") : ""))
                    .collect(Collectors.joining(", "));
            return Optional.of(modifiers(f.getModifiers()) + f.getElementType() + " " + vars + ";");
        }
        if (member instanceof TypeDeclaration<?> nested) {
            return Optional.of(header(nested) + " { ... }");
        }
        return Optional.empty();
    }

    private static String implemented(NodeList<ClassOrInterfaceType> types) {
        return types.isEmpty() ? "" : " implements " + types.stream().map(Object::toString).collect(Collectors.joining(", "));
    }

    private static String modifiers(NodeList<Modifier> modifiers) {
        return modifiers.stream().map(m -> m.getKeyword().asString() + " ").collect(Collectors.joining());
    }

    private static String shorten(String text) {
        String oneLine = text.replaceAll("\\s+", " ");
        return oneLine.length() <= MAX_JAVADOC ? oneLine : oneLine.substring(0, MAX_JAVADOC) + "...";
    }

    private static Optional<CompilationUnit> parse(String content) {
        ParseResult<CompilationUnit> result = new JavaParser(new ParserConfiguration()
                .setLanguageLevel(ParserConfiguration.LanguageLevel.JAVA_17)).parse(content);
        return result.isSuccessful() ? result.getResult() : Optional.empty();
    }
}
