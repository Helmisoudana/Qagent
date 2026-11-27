/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.domain.model;

public enum TestType {
    UNIT("Test", "unit"),
    INTEGRATION("IT", "integration");

    private final String classSuffix;
    private final String folder;

    TestType(String classSuffix, String folder) {
        this.classSuffix = classSuffix;
        this.folder = folder;
    }

    public String classSuffix() {
        return classSuffix;
    }

    public String folder() {
        return folder;
    }
}
