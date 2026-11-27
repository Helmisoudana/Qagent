/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.application.port.out;

import com.qagent.domain.model.GeneratedTest;
import com.qagent.domain.model.GenerationReport;
import com.qagent.domain.model.OutputContext;

import java.nio.file.Path;

public interface TestOutputPort {

    String resolveOutputDirectory(OutputContext context);

    Path writeTest(OutputContext context, GeneratedTest test);

    void writeReport(OutputContext context, GenerationReport report);
}
