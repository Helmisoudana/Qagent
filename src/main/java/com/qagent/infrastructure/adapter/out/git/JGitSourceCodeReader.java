/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.infrastructure.adapter.out.git;

import com.qagent.application.port.out.SourceCodeReaderPort;
import com.qagent.domain.exception.QAgentException;
import com.qagent.domain.model.JavaTypeInfo;
import com.qagent.domain.model.SourceUnit;
import com.qagent.domain.service.SourceClassifier;
import com.qagent.infrastructure.adapter.out.parser.JavaParserTypeAnalyzer;
import org.eclipse.jgit.lib.ObjectId;
import org.eclipse.jgit.lib.Repository;
import org.eclipse.jgit.revwalk.RevCommit;
import org.eclipse.jgit.revwalk.RevWalk;
import org.eclipse.jgit.storage.file.FileRepositoryBuilder;
import org.eclipse.jgit.treewalk.TreeWalk;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Optional;

/** Lit le contenu d'un fichier tel qu'il est dans un commit (equivalent de git show commit:chemin). */
@Component
public class JGitSourceCodeReader implements SourceCodeReaderPort {

    private final JavaParserTypeAnalyzer analyzer;

    public JGitSourceCodeReader(JavaParserTypeAnalyzer analyzer) {
        this.analyzer = analyzer;
    }

    @Override
    public Optional<SourceUnit> read(Path workTree, String commitId, String relativePath) {
        String path = relativePath.replace('\\', '/');
        try (Repository repo = new FileRepositoryBuilder().findGitDir(workTree.toFile()).build();
             RevWalk walk = new RevWalk(repo)) {

            ObjectId id = repo.resolve(commitId);
            if (id == null) {
                throw new QAgentException("Unknown commit: " + commitId);
            }
            RevCommit commit = walk.parseCommit(id);

            try (TreeWalk tree = TreeWalk.forPath(repo, path, commit.getTree())) {
                if (tree == null) {
                    return Optional.empty();
                }
                String content = new String(repo.open(tree.getObjectId(0)).getBytes(), StandardCharsets.UTF_8);
                JavaTypeInfo type = analyzer.analyze(path, content);
                return Optional.of(new SourceUnit(path, type.packageName(), type.className(), content,
                        SourceClassifier.classify(type), SourceClassifier.isTestable(type)));
            }
        } catch (IOException e) {
            throw new QAgentException("Unable to read " + path + " at " + commitId + ": " + e.getMessage(), e);
        }
    }
}
