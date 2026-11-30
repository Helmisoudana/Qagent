/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.infrastructure.adapter.out.filesystem;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.qagent.application.port.out.TestOutputPort;
import com.qagent.domain.exception.QAgentException;
import com.qagent.domain.model.BugLocation;
import com.qagent.domain.model.CoverageResult;
import com.qagent.domain.model.GeneratedTest;
import com.qagent.domain.model.GenerationReport;
import com.qagent.domain.model.MutationResult;
import com.qagent.domain.model.OutputContext;
import com.qagent.domain.model.QualityReport;
import com.qagent.domain.model.SuspectedBug;
import com.qagent.domain.model.TestStatus;
import com.qagent.infrastructure.config.QAgentProperties;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Structure produite :
 * <pre>
 * {output}/{projet}/{runId}/
 *   unit/src/test/java/{package}/XxxTest.java              tests valides (ou non executes)
 *   integration/src/test/java/{package}/XxxIT.java
 *   suspected-bugs/{unit|integration}/src/test/java/...    tests qui revelent un bug probable du code
 *   rejected/{unit|integration}/src/test/java/...          tests non corriges (+ fichier .error.txt)
 *   to-review/{unit|integration}/src/test/java/...         version complete quand des methodes en echec ont ete
 *                                                          retirees de la version livree (+ fichier .error.txt)
 *   report/qagent-report.json
 *   report/qagent-report.md
 * </pre>
 */
@Component
public class FileSystemTestOutputAdapter implements TestOutputPort {

    private final Path root;
    private final ObjectMapper objectMapper;

    public FileSystemTestOutputAdapter(QAgentProperties properties, ObjectMapper objectMapper) {
        this.root = Path.of(properties.output().directory()).toAbsolutePath().normalize();
        this.objectMapper = objectMapper;
    }

    @Override
    public String resolveOutputDirectory(OutputContext context) {
        return runDirectory(context).toString();
    }

    @Override
    public Path writeTest(OutputContext context, GeneratedTest test) {
        Path target = runDirectory(context).resolve(test.outputFile());
        try {
            Files.createDirectories(target.getParent());
            Files.writeString(target, test.content(), StandardCharsets.UTF_8);
            if (!test.reviewContent().isBlank()) {
                // Version complete (methodes retirees comprises) et erreurs des methodes retirees : rien n'est perdu.
                Path review = runDirectory(context).resolve(test.reviewFile());
                Files.createDirectories(review.getParent());
                Files.writeString(review, test.reviewContent(), StandardCharsets.UTF_8);
                Files.writeString(review.resolveSibling(review.getFileName() + ".error.txt"),
                        test.lastError(), StandardCharsets.UTF_8);
            } else if (!test.lastError().isBlank()) {
                Files.writeString(target.resolveSibling(target.getFileName() + ".error.txt"),
                        test.lastError(), StandardCharsets.UTF_8);
            }
            return target;
        } catch (IOException e) {
            throw new QAgentException("Unable to write " + target + ": " + e.getMessage(), e);
        }
    }

    @Override
    public void writeReport(OutputContext context, GenerationReport report) {
        Path dir = runDirectory(context).resolve("report");
        try {
            Files.createDirectories(dir);

            List<Map<String, Object>> tests = report.tests().stream().map(t -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("source", t.sourcePath());
                m.put("type", t.type().name());
                m.put("testClass", t.testClassName());
                m.put("status", t.status().name());
                m.put("fixAttempts", t.fixAttempts());
                m.put("file", t.outputFile());
                m.put("agents", t.agents().stream().map(Enum::name).toList());
                m.put("suspectedBugs", t.suspectedBugs());
                m.put("autoRepairs", t.autoRepairs());
                m.put("removedTests", t.removedTests());
                m.put("reviewFile", t.reviewContent().isBlank() ? null : t.reviewFile());
                m.put("quality", quality(t.quality()));
                return m;
            }).toList();

            Map<String, Object> json = new LinkedHashMap<>();
            json.put("author", "helmi soudana / QAgent");
            json.put("project", report.projectName());
            json.put("generatedAt", report.generatedAt().toString());
            json.put("mode", report.mode().name());
            json.put("commitsAnalyzed", report.commitsAnalyzed());
            json.put("sourcesAnalyzed", report.sourcesAnalyzed());
            json.put("testsGenerated", report.tests().size());
            json.put("byStatus", countByStatus(report));
            json.put("tests", tests);
            json.put("failures", report.failures());

            objectMapper.writerWithDefaultPrettyPrinter().writeValue(dir.resolve("qagent-report.json").toFile(), json);
            Files.writeString(dir.resolve("qagent-report.md"), markdown(report), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new QAgentException("Unable to write report: " + e.getMessage(), e);
        }
    }

    private static Map<String, Object> quality(QualityReport q) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("measured", q.measured());
        if (!q.note().isBlank()) {
            m.put("note", q.note());
        }
        if (q.measured()) {
            CoverageResult c = q.coverage();
            m.put("lines", Map.of("covered", c.linesCovered(), "total", c.linesTotal()));
            m.put("branches", Map.of("covered", c.branchesCovered(), "total", c.branchesTotal()));
            MutationResult mu = q.mutation();
            m.put("mutation", Map.of("killed", mu.killed(), "total", mu.total()));
            m.put("mutationBefore", Map.of("killed", q.initialMutation().killed(), "total", q.initialMutation().total()));
            m.put("mutationRounds", q.rounds());
            m.put("survivors", mu.survivors());
            m.put("bugLocations", q.bugLocations());
        }
        return m;
    }

    private static String mutationCell(QualityReport q) {
        if (!q.measured() || q.mutation().total() == 0) {
            return "-";
        }
        String now = q.mutation().killed() + "/" + q.mutation().total() + " (" + percent(q.mutation().score()) + ")";
        return q.rounds() == 0 ? now : q.initialMutation().killed() + "/" + q.initialMutation().total() + " -> " + now;
    }

    private static String percent(double value) {
        return value < 0 ? "-" : Math.round(value) + " %";
    }

    private Path runDirectory(OutputContext context) {
        return root.resolve(context.projectName()).resolve(context.runId());
    }

    private static Map<TestStatus, Long> countByStatus(GenerationReport report) {
        Map<TestStatus, Long> counts = new EnumMap<>(TestStatus.class);
        report.tests().forEach(t -> counts.merge(t.status(), 1L, Long::sum));
        return counts;
    }

    private String markdown(GenerationReport r) {
        StringBuilder sb = new StringBuilder();
        sb.append("<!-- Auteur : helmi soudana / QAgent -->\n");
        sb.append("# QAgent report - ").append(r.projectName()).append("\n\n");
        sb.append("- Generated at: ").append(r.generatedAt()).append('\n');
        sb.append("- Mode: ").append(r.mode()).append('\n');
        sb.append("- Commits analysed: ").append(r.commitsAnalyzed()).append('\n');
        sb.append("- Source files processed: ").append(r.sourcesAnalyzed()).append('\n');
        sb.append("- Tests generated: ").append(r.tests().size()).append('\n');
        countByStatus(r).forEach((status, n) -> sb.append("  - ").append(status).append(": ").append(n).append('\n'));
        sb.append('\n');
        sb.append("| Source | Type | Status | Auto-repairs | Fixes | Removed tests | Lines | Branches | Mutation score | Test file | Agents |\n")
                .append("|---|---|---|---|---|---|---|---|---|---|---|\n");
        for (GeneratedTest t : r.tests()) {
            sb.append("| ").append(t.sourcePath())
                    .append(" | ").append(t.type())
                    .append(" | ").append(t.status())
                    .append(" | ").append(t.autoRepairs().size())
                    .append(" | ").append(t.fixAttempts())
                    .append(" | ").append(t.removedTests().size())
                    .append(" | ").append(t.quality().measured() ? percent(t.quality().coverage().linePercent()) : "-")
                    .append(" | ").append(t.quality().measured() ? percent(t.quality().coverage().branchPercent()) : "-")
                    .append(" | ").append(mutationCell(t.quality()))
                    .append(" | ").append(t.outputFile())
                    .append(" | ").append(String.join(" > ", t.agents().stream().map(Enum::name).toList()))
                    .append(" |\n");
        }
        List<GeneratedTest> withBugs = r.tests().stream().filter(t -> !t.suspectedBugs().isEmpty()).toList();
        if (!withBugs.isEmpty()) {
            sb.append("\n## Suspected bugs\n\n");
            for (GeneratedTest t : withBugs) {
                for (SuspectedBug bug : t.suspectedBugs()) {
                    sb.append("- `").append(t.sourceClass()).append("` - test `").append(t.testClassName())
                            .append('.').append(bug.testMethod()).append("`: ").append(bug.reason()).append('\n');
                }
            }
        }
        List<GeneratedTest> located = r.tests().stream().filter(t -> !t.quality().bugLocations().isEmpty()).toList();
        if (!located.isEmpty()) {
            sb.append("\n## Suspected bug locations (surviving mutants checked against the specification)\n\n");
            sb.append("| Class | Line | Current code | Code that follows the specification | Specification | Confirmed by execution |\n");
            sb.append("|---|---|---|---|---|---|\n");
            for (GeneratedTest t : located) {
                for (BugLocation b : t.quality().bugLocations()) {
                    sb.append("| `").append(t.sourceClass()).append('.').append(b.method()).append("()` | ")
                            .append(b.line()).append(" | `").append(b.original().replace("|", "\\|"))
                            .append("` | `").append(b.suggested().replace("|", "\\|")).append("` | ")
                            .append(b.quote().replace("|", "/")).append(" | ")
                            .append(b.confirmed() ? "yes" : "no").append(" |\n");
                }
            }
        }
        if (!r.failures().isEmpty()) {
            sb.append("\n## Failures\n\n");
            r.failures().forEach(f -> sb.append("- ").append(f).append('\n'));
        }
        return sb.toString();
    }
}
