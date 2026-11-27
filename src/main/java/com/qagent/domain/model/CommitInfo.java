/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.domain.model;

import java.time.Instant;
import java.util.List;

public record CommitInfo(String id, String author, Instant date, String message, List<ChangedFile> files) {

    public String shortId() {
        return id == null || id.length() < 8 ? id : id.substring(0, 7);
    }
}
