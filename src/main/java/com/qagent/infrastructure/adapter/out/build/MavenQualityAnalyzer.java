/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.infrastructure.adapter.out.build;

import com.qagent.application.port.out.QualityAnalyzerPort;
import com.qagent.domain.exception.QAgentException;
import com.qagent.domain.model.CoverageResult;
import com.qagent.domain.model.GeneratedTest;
import com.qagent.domain.model.MutationResult;
import com.qagent.domain.model.SourceUnit;
import com.qagent.domain.model.SurvivingMutant;
import com.qagent.domain.model.TestWorkspace;
import com.qagent.infrastructure.config.QAgentProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Couverture avec JaCoCo et analyse de mutation avec PIT, lances par Maven dans la copie isolee :
 * <pre>
 * mvn jacoco:prepare-agent test -Dtest=XxxTest jacoco:report      -> target/site/jacoco/jacoco.xml
 * mvn test-compile pitest:mutationCoverage -DtargetClasses=Xxx ... -> target/pit-reports/mutations.xml
 * </pre>
 * Le plugin PIT (et son extension JUnit 5) est ajoute au pom.xml de la copie isolee uniquement.
 */
@Component
public class MavenQualityAnalyzer implements QualityAnalyzerPort {

    private static final Logger log = LoggerFactory.getLogger(MavenQualityAnalyzer.class);
    /** Statuts PIT comptes comme detectes. */
    private static final Set<String> DETECTED = Set.of("KILLED", "TIMED_OUT", "MEMORY_ERROR", "RUN_ERROR");

    private final QAgentProperties.Quality settings;
    private final MavenExecutor maven;

    public MavenQualityAnalyzer(QAgentProperties properties, MavenExecutor maven) {
        this.settings = properties.quality();
        this.maven = maven;
    }

    @Override
    public CoverageResult coverage(TestWorkspace workspace, GeneratedTest test, SourceUnit source) {
        Path dir = workspace.directory();
        String jacoco = "org.jacoco:jacoco-maven-plugin:" + settings.jacocoVersion();
        Path testFile = null;
        try {
            testFile = MavenExecutor.writeTest(dir, test);
            Files.deleteIfExists(dir.resolve("target/jacoco.exec"));
            MavenExecutor.deleteRecursively(dir.resolve("target/site/jacoco"));

            MavenExecutor.Result result = maven.run(dir, settings.timeoutSeconds(),
                    jacoco + ":prepare-agent", "test",
                    "-Dtest=" + MavenExecutor.testPattern(test),
                    "-Dsurefire.failIfNoSpecifiedTests=false",
                    "-Dmaven.test.failure.ignore=true",
                    jacoco + ":report");
            Path report = dir.resolve("target/site/jacoco/jacoco.xml");
            if (result.timedOut() || !Files.isRegularFile(report)) {
                throw new QAgentException("JaCoCo report not produced" + (result.timedOut() ? " (timeout)" : ":\n"
                        + MavenOutputParser.truncate(MavenExecutor.errorLines(result.output()), 1500)));
            }
            return readCoverage(report, internalName(source));
        } catch (IOException e) {
            throw new QAgentException("Unable to measure coverage: " + e.getMessage(), e);
        } finally {
            deleteQuietly(testFile);
        }
    }

    @Override
    public MutationResult mutation(TestWorkspace workspace, GeneratedTest test, SourceUnit source) {
        Path dir = workspace.directory();
        Path testFile = null;
        try {
            addPitestPlugin(dir.resolve("pom.xml"));
            testFile = MavenExecutor.writeTest(dir, test);
            MavenExecutor.deleteRecursively(dir.resolve("target/pit-reports"));

            MavenExecutor.Result result = maven.run(dir, settings.timeoutSeconds(),
                    "test-compile", "org.pitest:pitest-maven:mutationCoverage",
                    "-DtargetClasses=" + qualifiedName(source),
                    "-DtargetTests=" + MavenExecutor.testPattern(test),
                    "-DoutputFormats=XML",
                    "-DtimestampedReports=false",
                    "-DfailWhenNoMutations=false",
                    "-Dthreads=2");
            Path report = dir.resolve("target/pit-reports/mutations.xml");
            if (result.timedOut() || !Files.isRegularFile(report)) {
                throw new QAgentException("PIT report not produced" + (result.timedOut() ? " (timeout)" : ":\n"
                        + MavenOutputParser.truncate(MavenExecutor.errorLines(result.output()), 1500)));
            }
            MutationResult mutation = readMutations(report, qualifiedName(source));
            log.info("{}: mutation score {}/{}", test.testClassName(), mutation.killed(), mutation.total());
            return mutation;
        } catch (IOException e) {
            throw new QAgentException("Unable to run mutation analysis: " + e.getMessage(), e);
        } finally {
            deleteQuietly(testFile);
        }
    }

    /** Compteurs LINE et BRANCH de la classe (enfants directs de l'element class, pas ceux des methodes). */
    static CoverageResult readCoverage(Path report, String internalClassName) {
        Document doc = parse(report);
        NodeList classes = doc.getElementsByTagName("class");
        for (int i = 0; i < classes.getLength(); i++) {
            Element cls = (Element) classes.item(i);
            if (!cls.getAttribute("name").equals(internalClassName)) {
                continue;
            }
            int[] lines = {0, 0};
            int[] branches = {0, 0};
            NodeList children = cls.getChildNodes();
            for (int j = 0; j < children.getLength(); j++) {
                Node child = children.item(j);
                if (child instanceof Element counter && counter.getTagName().equals("counter")) {
                    int missed = Integer.parseInt(counter.getAttribute("missed"));
                    int covered = Integer.parseInt(counter.getAttribute("covered"));
                    if (counter.getAttribute("type").equals("LINE")) {
                        lines = new int[]{covered, covered + missed};
                    } else if (counter.getAttribute("type").equals("BRANCH")) {
                        branches = new int[]{covered, covered + missed};
                    }
                }
            }
            return new CoverageResult(lines[0], lines[1], branches[0], branches[1]);
        }
        return CoverageResult.NONE;
    }

    static MutationResult readMutations(Path report, String qualifiedClassName) {
        Document doc = parse(report);
        NodeList mutations = doc.getElementsByTagName("mutation");
        int killed = 0;
        int total = 0;
        List<SurvivingMutant> survivors = new ArrayList<>();
        for (int i = 0; i < mutations.getLength(); i++) {
            Element mutation = (Element) mutations.item(i);
            String mutatedClass = text(mutation, "mutatedClass");
            if (!mutatedClass.equals(qualifiedClassName) && !mutatedClass.startsWith(qualifiedClassName + "$")) {
                continue;
            }
            total++;
            String status = mutation.getAttribute("status");
            if (DETECTED.contains(status)) {
                killed++;
            } else {
                survivors.add(new SurvivingMutant(text(mutation, "mutatedMethod"),
                        Integer.parseInt(text(mutation, "lineNumber")), text(mutation, "mutator"),
                        text(mutation, "description"), status));
            }
        }
        return new MutationResult(killed, total, survivors);
    }

    /** Ajoute pitest-maven et pitest-junit5-plugin au pom.xml de la copie isolee (une seule fois). */
    void addPitestPlugin(Path pom) throws IOException {
        String content = Files.readString(pom);
        if (content.contains("pitest-maven")) {
            return;
        }
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            Document doc = factory.newDocumentBuilder().parse(pom.toFile());
            Element project = doc.getDocumentElement();
            Element build = child(doc, project, "build");
            Element plugins = child(doc, build, "plugins");

            Element plugin = doc.createElement("plugin");
            append(doc, plugin, "groupId", "org.pitest");
            append(doc, plugin, "artifactId", "pitest-maven");
            append(doc, plugin, "version", settings.pitestVersion());
            Element dependencies = doc.createElement("dependencies");
            Element dependency = doc.createElement("dependency");
            append(doc, dependency, "groupId", "org.pitest");
            append(doc, dependency, "artifactId", "pitest-junit5-plugin");
            append(doc, dependency, "version", settings.pitestJunit5Version());
            dependencies.appendChild(dependency);
            plugin.appendChild(dependencies);
            plugins.appendChild(plugin);

            var transformer = TransformerFactory.newInstance().newTransformer();
            transformer.setOutputProperty(OutputKeys.INDENT, "yes");
            transformer.transform(new DOMSource(doc), new StreamResult(pom.toFile()));
        } catch (Exception e) {
            throw new QAgentException("Unable to add the PIT plugin to the workspace pom.xml: " + e.getMessage(), e);
        }
    }

    private static Element child(Document doc, Element parent, String name) {
        NodeList children = parent.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            if (children.item(i) instanceof Element e && e.getTagName().equals(name)) {
                return e;
            }
        }
        Element created = doc.createElement(name);
        parent.appendChild(created);
        return created;
    }

    private static void append(Document doc, Element parent, String name, String value) {
        Element e = doc.createElement(name);
        e.setTextContent(value);
        parent.appendChild(e);
    }

    private static String text(Element parent, String name) {
        NodeList list = parent.getElementsByTagName(name);
        return list.getLength() == 0 ? "" : list.item(0).getTextContent().strip();
    }

    /** jacoco.xml declare une DTD : on l'accepte sans la telecharger. */
    private static Document parse(Path xml) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
            factory.setExpandEntityReferences(false);
            DocumentBuilder builder = factory.newDocumentBuilder();
            return builder.parse(xml.toFile());
        } catch (Exception e) {
            throw new QAgentException("Unreadable report " + xml.getFileName() + ": " + e.getMessage(), e);
        }
    }

    private static String qualifiedName(SourceUnit source) {
        return source.packageName().isEmpty() ? source.className() : source.packageName() + "." + source.className();
    }

    private static String internalName(SourceUnit source) {
        return qualifiedName(source).replace('.', '/');
    }

    private static void deleteQuietly(Path file) {
        if (file != null) {
            try {
                Files.deleteIfExists(file);
            } catch (IOException e) {
                log.warn("Unable to delete {}: {}", file, e.getMessage());
            }
        }
    }
}
