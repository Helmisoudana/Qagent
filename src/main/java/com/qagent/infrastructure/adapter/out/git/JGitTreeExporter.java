/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.infrastructure.adapter.out.git;

import com.qagent.domain.exception.QAgentException;
import org.eclipse.jgit.lib.FileMode;
import org.eclipse.jgit.lib.ObjectId;
import org.eclipse.jgit.lib.Repository;
import org.eclipse.jgit.revwalk.RevWalk;
import org.eclipse.jgit.storage.file.FileRepositoryBuilder;
import org.eclipse.jgit.treewalk.TreeWalk;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;

/** Ecrit dans un dossier tous les fichiers d'un commit (equivalent de git archive), sans toucher au depot. */
@Component
public class JGitTreeExporter {

    public void export(Path workTree, String commitId, Path target) {
        try (Repository repo = new FileRepositoryBuilder().findGitDir(workTree.toFile()).build();
             RevWalk walk = new RevWalk(repo);
             TreeWalk tree = new TreeWalk(repo)) {

            ObjectId id = repo.resolve(commitId);
            if (id == null) {
                throw new QAgentException("Unknown commit: " + commitId);
            }
            tree.addTree(walk.parseCommit(id).getTree());
            tree.setRecursive(true);

            while (tree.next()) {
                FileMode mode = tree.getFileMode(0);
                if (mode != FileMode.REGULAR_FILE && mode != FileMode.EXECUTABLE_FILE) {
                    continue; // liens symboliques et sous-modules ignores
                }
                Path file = target.resolve(tree.getPathString()).normalize();
                if (!file.startsWith(target)) {
                    continue;
                }
                Files.createDirectories(file.getParent());
                try (OutputStream out = Files.newOutputStream(file)) {
                    repo.open(tree.getObjectId(0)).copyTo(out);
                }
                if (mode == FileMode.EXECUTABLE_FILE) {
                    file.toFile().setExecutable(true);
                }
            }
        } catch (IOException e) {
            throw new QAgentException("Unable to export " + commitId + " to " + target + ": " + e.getMessage(), e);
        }
    }
}
