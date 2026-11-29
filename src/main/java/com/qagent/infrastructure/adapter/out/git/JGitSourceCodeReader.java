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
import com.qagent.infrastructure.adapter.out.parser.JavaSignatureExtractor;
import org.eclipse.jgit.lib.ObjectId;
import org.eclipse.jgit.lib.Repository;
import org.eclipse.jgit.revwalk.RevCommit;
import org.eclipse.jgit.revwalk.RevWalk;
import org.eclipse.jgit.storage.file.FileRepositoryBuilder;
import org.eclipse.jgit.treewalk.TreeWalk;
import org.eclipse.jgit.treewalk.filter.PathSuffixFilter;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Lit le contenu d'un fichier tel qu'il est dans un commit (equivalent de git show commit:chemin)
 * et joint les signatures des types du projet qu'il utilise.
 */
@Component
public class JGitSourceCodeReader implements SourceCodeReaderPort {

    private static final String MAIN_JAVA = "src/main/java/";
    private static final int MAX_DEPENDENCIES = 12;
    private static final int MAX_DEPENDENCIES_CHARS = 8000;

    private final JavaParserTypeAnalyzer analyzer;
    private final JavaSignatureExtractor signatures;
    /** Pour chaque commit : nom complet de classe -> chemin du fichier dans le depot. */
    private final Map<String, Map<String, String>> typeIndexByCommit = new ConcurrentHashMap<>();

    public JGitSourceCodeReader(JavaParserTypeAnalyzer analyzer, JavaSignatureExtractor signatures) {
        this.analyzer = analyzer;
        this.signatures = signatures;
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

            Optional<String> content = readFile(repo, commit, path);
            if (content.isEmpty()) {
                return Optional.empty();
            }
            JavaTypeInfo type = analyzer.analyze(path, content.get());
            String dependencies = dependencies(repo, commit, type, content.get());
            String qualified = type.packageName().isEmpty() ? type.className() : type.packageName() + "." + type.className();
            String specification = signatures.specification(qualified, content.get()).orElse("");
            return Optional.of(new SourceUnit(path, type.packageName(), type.className(), content.get(),
                    SourceClassifier.classify(type), SourceClassifier.isTestable(type), dependencies, specification));
        } catch (IOException e) {
            throw new QAgentException("Unable to read " + path + " at " + commitId + ": " + e.getMessage(), e);
        }
    }

    /**
     * Signatures des types du projet utilises : imports explicites, imports avec * et types du meme package
     * cites dans le code. Les types hors projet (JDK, Spring...) sont ignores.
     */
    private String dependencies(Repository repo, RevCommit commit, JavaTypeInfo type, String content) throws IOException {
        Map<String, String> index = typeIndexByCommit.computeIfAbsent(commit.getName(), c -> buildIndex(repo, commit));
        Set<String> referenced = signatures.referencedTypeNames(content);

        Set<String> wanted = new LinkedHashSet<>();
        for (String imported : signatures.imports(content)) {
            if (index.containsKey(imported)) {
                wanted.add(imported);
            }
        }
        List<String> packages = new ArrayList<>(signatures.wildcardImports(content));
        packages.add(type.packageName());
        for (String pkg : packages) {
            for (String name : referenced) {
                String candidate = pkg.isEmpty() ? name : pkg + "." + name;
                if (index.containsKey(candidate)) {
                    wanted.add(candidate);
                }
            }
        }
        wanted.remove(type.packageName().isEmpty() ? type.className() : type.packageName() + "." + type.className());

        StringBuilder sb = new StringBuilder();
        int count = 0;
        for (String qualified : wanted) {
            if (count >= MAX_DEPENDENCIES || sb.length() >= MAX_DEPENDENCIES_CHARS) {
                break;
            }
            Optional<String> dependency = readFile(repo, commit, index.get(qualified))
                    .flatMap(code -> signatures.signature(qualified, code));
            if (dependency.isPresent()) {
                sb.append(dependency.get()).append('\n');
                count++;
            }
        }
        return sb.toString().strip();
    }

    private static Map<String, String> buildIndex(Repository repo, RevCommit commit) {
        Map<String, String> index = new LinkedHashMap<>();
        try (TreeWalk tree = new TreeWalk(repo)) {
            tree.addTree(commit.getTree());
            tree.setRecursive(true);
            tree.setFilter(PathSuffixFilter.create(".java"));
            while (tree.next()) {
                String file = tree.getPathString();
                int idx = file.indexOf(MAIN_JAVA);
                if (idx >= 0) {
                    String qualified = file.substring(idx + MAIN_JAVA.length(), file.length() - ".java".length())
                            .replace('/', '.');
                    index.putIfAbsent(qualified, file);
                }
            }
        } catch (IOException e) {
            throw new QAgentException("Unable to index the sources of " + commit.getName() + ": " + e.getMessage(), e);
        }
        return index;
    }

    private static Optional<String> readFile(Repository repo, RevCommit commit, String path) throws IOException {
        try (TreeWalk tree = TreeWalk.forPath(repo, path, commit.getTree())) {
            if (tree == null) {
                return Optional.empty();
            }
            return Optional.of(new String(repo.open(tree.getObjectId(0)).getBytes(), StandardCharsets.UTF_8));
        }
    }
}
