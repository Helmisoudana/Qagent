/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.domain.model;

import java.nio.file.Path;
import java.util.List;

/**
 * Historique lu depuis un depot git.
 *
 * @param workTree  racine du depot (les chemins des commits sont relatifs a ce dossier)
 * @param commitId  identifiant du commit auquel le ref demande a ete resolu : le code est lu a ce commit
 * @param commits   commits du plus recent au plus ancien
 */
public record GitHistory(Path workTree, String commitId, List<CommitInfo> commits) {

    public GitHistory {
        commits = List.copyOf(commits);
    }
}
