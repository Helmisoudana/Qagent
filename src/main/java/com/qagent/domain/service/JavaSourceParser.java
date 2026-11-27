/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.domain.service;

import com.qagent.domain.model.SourceUnit;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class JavaSourceParser {

    private static final Pattern PACKAGE = Pattern.compile("^\\s*package\\s+([\\w.]+)\\s*;", Pattern.MULTILINE);

    private JavaSourceParser() {
    }

    public static SourceUnit parse(String relativePath, String content) {
        String normalized = relativePath.replace('\\', '/');
        String fileName = normalized.substring(normalized.lastIndexOf('/') + 1);
        String className = fileName.endsWith(".java") ? fileName.substring(0, fileName.length() - 5) : fileName;

        Matcher matcher = PACKAGE.matcher(content);
        String packageName = matcher.find() ? matcher.group(1) : "";

        return new SourceUnit(normalized, packageName, className, content,
                SourceClassifier.classify(className, content));
    }
}
