/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.infrastructure.adapter.out.git;

import com.qagent.application.port.out.GitHistoryPort;
import com.qagent.domain.exception.QAgentException;
import com.qagent.domain.model.ChangeType;
import com.qagent.domain.model.ChangedFile;
import com.qagent.domain.model.CommitInfo;
import com.qagent.domain.model.GenerationCommand;
import com.qagent.domain.model.GitHistory;
import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.api.LogCommand;
import org.eclipse.jgit.api.errors.GitAPIException;
import org.eclipse.jgit.diff.DiffEntry;
import org.eclipse.jgit.diff.DiffFormatter;
import org.eclipse.jgit.lib.BranchConfig;
import org.eclipse.jgit.lib.ObjectId;
import org.eclipse.jgit.lib.Repository;
import org.eclipse.jgit.revwalk.RevCommit;
import org.eclipse.jgit.revwalk.RevWalk;
import org.eclipse.jgit.revwalk.filter.CommitTimeRevFilter;
import org.eclipse.jgit.storage.file.FileRepositoryBuilder;
import org.eclipse.jgit.util.io.DisabledOutputStream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/** Lit l'historique git (equivalent de git log --name-status) avec JGit. */
@Component
public class JGitHistoryAdapter implements GitHistoryPort {

    private static final Logger log = LoggerFactory.getLogger(JGitHistoryAdapter.class);

    @Override
    public GitHistory readHistory(GenerationCommand command) {
        FileRepositoryBuilder builder = new FileRepositoryBuilder()
                .readEnvironment()
                .findGitDir(command.repositoryPath().toFile());
        if (builder.getGitDir() == null) {
            throw new QAgentException("No .git directory found from " + command.repositoryPath());
        }

        try (Repository repo = builder.build();
             Git git = new Git(repo);
             RevWalk walk = new RevWalk(repo);
             DiffFormatter diff = new DiffFormatter(DisabledOutputStream.INSTANCE)) {

            if (repo.isBare()) {
                throw new QAgentException("Bare repositories are not supported: " + repo.getDirectory());
            }
            diff.setRepository(repo);
            diff.setDetectRenames(true);

            // ^{commit} : un tag annote est resolu vers son commit
            ObjectId start = repo.resolve(command.ref() + "^{commit}");
            if (start == null) {
                throw new QAgentException("Unknown git ref: " + command.ref());
            }

            LogCommand logCommand = git.log().add(start).setMaxCount(command.maxCommits());
            if (command.unpushedOnly()) {
                logCommand.not(upstream(repo, command.ref()));
            }
            if (command.since() != null) {
                logCommand.setRevFilter(CommitTimeRevFilter.after(Date.from(command.since())));
            }

            List<CommitInfo> commits = new ArrayList<>();
            for (RevCommit commit : logCommand.call()) {
                commits.add(toCommitInfo(commit, walk, diff));
            }
            if (command.unpushedOnly()) {
                log.info("{} unpushed commit(s) to test", commits.size());
            }
            return new GitHistory(repo.getWorkTree().toPath(), start.getName(), commits);
        } catch (IOException | GitAPIException e) {
            throw new QAgentException("Unable to read git history: " + e.getMessage(), e);
        }
    }

    /**
     * Dernier commit connu de la branche distante suivie (ex. refs/remotes/origin/master) : les commits
     * non pousses sont ceux de {@code git log <upstream>..HEAD}.
     */
    private static ObjectId upstream(Repository repo, String ref) throws IOException {
        String branch = "HEAD".equals(ref) ? repo.getBranch() : Repository.shortenRefName(ref);
        String tracking = new BranchConfig(repo.getConfig(), branch).getTrackingBranch();
        if (tracking == null) {
            throw new QAgentException("Branch '" + branch + "' has no remote branch (never pushed?): "
                    + "unpushedOnly is not possible, use maxCommits instead");
        }
        ObjectId id = repo.resolve(tracking + "^{commit}");
        if (id == null) {
            throw new QAgentException("Remote branch " + tracking + " not found locally: run git fetch");
        }
        return id;
    }

    private CommitInfo toCommitInfo(RevCommit commit, RevWalk walk, DiffFormatter diff) throws IOException {
        RevCommit parent = commit.getParentCount() > 0 ? walk.parseCommit(commit.getParent(0).getId()) : null;
        List<DiffEntry> entries = diff.scan(parent == null ? null : parent.getTree(), commit.getTree());

        List<ChangedFile> files = new ArrayList<>();
        for (DiffEntry entry : entries) {
            switch (entry.getChangeType()) {
                case ADD, COPY -> files.add(new ChangedFile(entry.getNewPath(), ChangeType.ADDED));
                case MODIFY -> files.add(new ChangedFile(entry.getNewPath(), ChangeType.MODIFIED));
                case RENAME -> files.add(new ChangedFile(entry.getNewPath(), ChangeType.RENAMED));
                case DELETE -> files.add(new ChangedFile(entry.getOldPath(), ChangeType.DELETED));
                default -> { }
            }
        }

        return new CommitInfo(
                commit.getName(),
                commit.getAuthorIdent().getName(),
                Instant.ofEpochSecond(commit.getCommitTime()),
                commit.getShortMessage(),
                files);
    }
}
