/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.infrastructure.adapter.out.git;

import com.qagent.domain.exception.QAgentException;
import com.qagent.domain.model.AgentMode;
import com.qagent.domain.model.ChangeType;
import com.qagent.domain.model.ChangedFile;
import com.qagent.domain.model.GenerationCommand;
import com.qagent.domain.model.GitHistory;
import com.qagent.domain.model.SourceKind;
import com.qagent.domain.model.SourceUnit;
import com.qagent.domain.model.TestType;
import com.qagent.infrastructure.adapter.out.parser.JavaParserTypeAnalyzer;
import com.qagent.infrastructure.adapter.out.parser.JavaSignatureExtractor;
import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.lib.RefUpdate;
import org.eclipse.jgit.lib.StoredConfig;
import org.eclipse.jgit.revwalk.RevCommit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Adaptateurs JGit sur un vrai depot git temporaire. */
class JGitAdaptersIT {

    private static final String SERVICE = "app/src/main/java/com/demo/PriceService.java";
    private static final String HELPER = "app/src/main/java/com/demo/Helper.java";

    @TempDir
    Path repo;

    private Git git;
    private RevCommit first;
    private RevCommit second;

    private final JGitHistoryAdapter history = new JGitHistoryAdapter();
    private final JGitSourceCodeReader reader =
            new JGitSourceCodeReader(new JavaParserTypeAnalyzer(), new JavaSignatureExtractor());

    @BeforeEach
    void createRepository() throws Exception {
        git = Git.init().setDirectory(repo.toFile()).setInitialBranch("main").call();
        write(SERVICE, service("return 1;"));
        write(HELPER, "package com.demo;\nclass Helper { int h() { return 0; } }\n");
        first = commit("first");

        write(SERVICE, service("return 2;"));
        git.rm().addFilepattern(HELPER).call();
        second = commit("second");
    }

    @AfterEach
    void close() {
        git.close();
    }

    @Test
    void should_return_work_tree_root_and_resolved_commit_when_path_is_a_subfolder() throws Exception {
        GitHistory result = history.readHistory(command(repo.resolve("app/src"), "HEAD"));

        assertThat(result.workTree().toRealPath()).isEqualTo(realPath(repo));
        assertThat(result.commitId()).isEqualTo(second.getName());
        assertThat(result.commits()).hasSize(2);
        assertThat(result.commits().get(0).files()).containsExactlyInAnyOrder(
                new ChangedFile(SERVICE, ChangeType.MODIFIED),
                new ChangedFile(HELPER, ChangeType.DELETED));
    }

    @Test
    void should_resolve_an_older_ref() {
        GitHistory result = history.readHistory(command(repo, first.getName()));

        assertThat(result.commitId()).isEqualTo(first.getName());
        assertThat(result.commits()).hasSize(1);
    }

    @Test
    void should_fail_when_ref_is_unknown() {
        assertThatThrownBy(() -> history.readHistory(command(repo, "does-not-exist")))
                .isInstanceOf(QAgentException.class)
                .hasMessageContaining("Unknown git ref");
    }

    @Test
    void should_read_committed_content_and_ignore_uncommitted_changes() throws Exception {
        write(SERVICE, service("return 999; // local change, not committed"));

        Optional<SourceUnit> unit = reader.read(repo, second.getName(), SERVICE);

        assertThat(unit).isPresent();
        assertThat(unit.get().content()).contains("return 2;").doesNotContain("999");
        assertThat(unit.get().packageName()).isEqualTo("com.demo");
        assertThat(unit.get().className()).isEqualTo("PriceService");
        assertThat(unit.get().kind()).isEqualTo(SourceKind.SERVICE);
        assertThat(unit.get().testable()).isTrue();
    }

    @Test
    void should_read_file_as_it_was_in_an_older_commit() {
        assertThat(reader.read(repo, first.getName(), SERVICE)).get()
                .extracting(SourceUnit::content).asString().contains("return 1;");
    }

    @Test
    void should_return_empty_when_file_does_not_exist_at_commit() {
        assertThat(reader.read(repo, second.getName(), HELPER)).isEmpty();
    }

    @Test
    void should_attach_signatures_of_imported_and_same_package_project_types_only() throws Exception {
        write("app/src/main/java/com/demo/domain/CompteType.java",
                "package com.demo.domain;\npublic enum CompteType { COURANT, EPARGNE }\n");
        write("app/src/main/java/com/demo/Money.java",
                "package com.demo;\npublic record Money(long cents) { public Money plus(Money o) { return o; } }\n");
        write("app/src/main/java/com/demo/Unused.java", "package com.demo;\npublic class Unused { public void u() {} }\n");
        write("app/src/main/java/com/demo/Fees.java", """
                package com.demo;
                import com.demo.domain.CompteType;
                import java.math.BigDecimal;
                public class Fees {
                    public Money fee(BigDecimal amount, CompteType type) { return new Money(1); }
                }
                """);
        RevCommit third = commit("third");

        SourceUnit unit = reader.read(repo, third.getName(), "app/src/main/java/com/demo/Fees.java").orElseThrow();

        assertThat(unit.dependencies())
                .contains("// com.demo.domain.CompteType", "public enum CompteType { COURANT, EPARGNE }")
                .contains("// com.demo.Money", "public record Money(long cents)", "public Money plus(Money o);")
                .doesNotContain("Unused")
                .doesNotContain("BigDecimal {")
                .doesNotContain("// com.demo.Fees");
    }

    @Test
    void should_have_no_dependencies_when_class_uses_no_project_type() {
        SourceUnit unit = reader.read(repo, second.getName(), SERVICE).orElseThrow();

        assertThat(unit.dependencies()).isEmpty();
    }

    @Test
    void should_read_only_the_commits_not_yet_pushed() throws Exception {
        trackRemoteBranchAt(first);

        GitHistory unpushed = history.readHistory(unpushedCommand());

        assertThat(unpushed.commits()).extracting(c -> c.message()).containsExactly("second");
    }

    @Test
    void should_read_no_commit_when_everything_is_pushed() throws Exception {
        trackRemoteBranchAt(second);

        assertThat(history.readHistory(unpushedCommand()).commits()).isEmpty();
    }

    @Test
    void should_explain_when_the_branch_was_never_pushed() {
        assertThatThrownBy(() -> history.readHistory(unpushedCommand()))
                .isInstanceOf(QAgentException.class)
                .hasMessageContaining("no remote branch")
                .hasMessageContaining("maxCommits");
    }

    /** Simule un depot pousse jusqu'au commit donne : origin/main existe et la branche main la suit. */
    private void trackRemoteBranchAt(RevCommit pushed) throws Exception {
        RefUpdate update = git.getRepository().updateRef("refs/remotes/origin/main");
        update.setNewObjectId(pushed);
        update.forceUpdate();
        StoredConfig config = git.getRepository().getConfig();
        config.setString("remote", "origin", "url", "https://example.com/demo.git");
        config.setString("remote", "origin", "fetch", "+refs/heads/*:refs/remotes/origin/*");
        config.setString("branch", "main", "remote", "origin");
        config.setString("branch", "main", "merge", "refs/heads/main");
        config.save();
    }

    private GenerationCommand unpushedCommand() {
        return new GenerationCommand(repo, "HEAD", 50, null, AgentMode.SINGLE, Set.of(TestType.UNIT), List.of(),
                false, true);
    }

    private GenerationCommand command(Path path, String ref) {
        return new GenerationCommand(path, ref, 50, null, AgentMode.SINGLE, Set.of(TestType.UNIT), List.of(), false);
    }

    private static String service(String body) {
        return "package com.demo;\n@Service\npublic class PriceService {\n  public int price() { " + body + " }\n}\n";
    }

    private void write(String relative, String content) throws Exception {
        Path file = repo.resolve(relative);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
    }

    private RevCommit commit(String message) throws Exception {
        git.add().addFilepattern(".").call();
        return git.commit().setMessage(message).setAuthor("Test", "test@example.com")
                .setCommitter("Test", "test@example.com").setSign(false).call();
    }

    private static Path realPath(Path p) {
        try {
            return p.toRealPath();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
