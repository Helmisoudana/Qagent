/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.domain.service;

import com.qagent.domain.model.SourceKind;

import java.util.regex.Pattern;

public final class SourceClassifier {

    private static final Pattern REPOSITORY_EXTENDS =
            Pattern.compile("extends\\s+(Jpa|Crud|PagingAndSorting)Repository");
    private static final Pattern INTERFACE_DECL =
            Pattern.compile("\\b(public\\s+)?@?interface\\s+\\w+");

    private SourceClassifier() {
    }

    public static SourceKind classify(String className, String content) {
        if (content.contains("@RestController") || content.contains("@Controller")) {
            return SourceKind.CONTROLLER;
        }
        if (content.contains("@Service")) {
            return SourceKind.SERVICE;
        }
        if (content.contains("@Repository") || REPOSITORY_EXTENDS.matcher(content).find()) {
            return SourceKind.REPOSITORY;
        }
        if (content.contains("@Entity")) {
            return SourceKind.ENTITY;
        }
        if (content.contains("@Configuration")) {
            return SourceKind.CONFIGURATION;
        }
        if (content.contains("@Component")) {
            return SourceKind.COMPONENT;
        }
        if (className.endsWith("Adapter")) {
            return SourceKind.ADAPTER;
        }
        if (className.endsWith("UseCase") || className.endsWith("Port")) {
            return SourceKind.PORT;
        }
        return SourceKind.OTHER;
    }

    /** Ignore package-info, classes main Spring Boot et interfaces sans methode default. */
    public static boolean isTestable(String path, String content) {
        if (path.endsWith("package-info.java") || path.endsWith("module-info.java")) {
            return false;
        }
        if (content.contains("SpringApplication.run")) {
            return false;
        }
        boolean pureInterface = INTERFACE_DECL.matcher(content).find() && !content.contains(" default ");
        return !pureInterface;
    }
}
