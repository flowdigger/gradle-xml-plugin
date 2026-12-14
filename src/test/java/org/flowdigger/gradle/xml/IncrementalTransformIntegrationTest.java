/* (C)2026 */
package org.flowdigger.gradle.xml;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import org.gradle.testkit.runner.BuildResult;
import org.gradle.testkit.runner.GradleRunner;
import org.gradle.testkit.runner.TaskOutcome;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class IncrementalTransformIntegrationTest {
    @Rule public final TemporaryFolder project = new TemporaryFolder();

    @Test
    public void xsltTracksIndividualInputsAndSharedChanges() throws IOException {
        verifyIncremental(
                "XsltTask",
                "stylesheet",
                "transform.xsl",
                "<xsl:stylesheet version='3.0' xmlns:xsl='http://www.w3.org/1999/XSL/Transform'>"
                        + "<xsl:mode on-no-match='shallow-copy'/></xsl:stylesheet>");
    }

    @Test
    public void xqueryTracksIndividualInputsAndSharedChanges() throws IOException {
        verifyIncremental("XQueryTask", "queryFile", "transform.xq", "/*");
    }

    @Test
    public void xsltReusesCurrentOutputsWhenGradleCannotRunIncrementally() throws IOException {
        write("settings.gradle", "rootProject.name = 'reuse-transform'");
        write(
                "build.gradle",
                """
                plugins { id 'org.flowdigger.xml' }
                tasks.register('transform', org.flowdigger.gradle.xml.XsltTask) {
                    stylesheet.set(file('xsl/transform.xsl'))
                    source(fileTree('inputs') { include '**/*.xml' })
                    outputDir.set(layout.buildDirectory.dir('outputs'))
                    outputExtension.set('.xir')
                    replaceExistingOutputs.set(true)
                    workers.set(providers.gradleProperty('workers').map { it.toInteger() }.orElse(1))
                }
                """);
        write(
                "xsl/transform.xsl",
                "<xsl:stylesheet version='3.0' xmlns:xsl='http://www.w3.org/1999/XSL/Transform'>"
                        + "<xsl:include href='lib/copy.xsl'/></xsl:stylesheet>");
        write(
                "xsl/lib/copy.xsl",
                "<xsl:stylesheet version='3.0' xmlns:xsl='http://www.w3.org/1999/XSL/Transform'>"
                        + "<xsl:mode on-no-match='shallow-copy'/></xsl:stylesheet>");
        write("inputs/a.xml", "<a>one</a>");
        write("inputs/b.xml", "<b>two</b>");

        assertEquals(TaskOutcome.SUCCESS, run().task(":transform").getOutcome());
        File a = file("build/outputs/a.xir");
        File b = file("build/outputs/b.xir");
        String oldB = Files.readString(b.toPath());
        assertTrue(a.setLastModified(1000000000000L));
        assertTrue(b.setLastModified(1000000000000L));

        // A changed task input makes Gradle execute the task; unchanged outputs are kept.
        BuildResult reused = run("-Pworkers=2");
        assertEquals(TaskOutcome.SUCCESS, reused.task(":transform").getOutcome());
        assertTrue(reused.getOutput().contains("transform: reusing 2 of 2"));
        assertEquals(1000000000000L, a.lastModified());
        assertEquals(1000000000000L, b.lastModified());

        write("inputs/a.xml", "<a>changed</a>");
        BuildResult partial = run("-Pworkers=1");
        assertTrue(partial.getOutput().contains("transform: reusing 1 of 2"));
        assertTrue(Files.readString(a.toPath()).contains("changed"));
        assertEquals(1000000000000L, b.lastModified());

        Files.writeString(b.toPath(), "tampered", StandardCharsets.UTF_8);
        BuildResult restored = run("-Pworkers=2");
        assertTrue(restored.getOutput().contains("transform: reusing 1 of 2"));
        assertEquals(oldB, Files.readString(b.toPath()));

        assertTrue(file("inputs/b.xml").delete());
        run("-Pworkers=1");
        assertFalse(b.exists());
        write("inputs/b.xml", "<b>two</b>");
        run("-Pworkers=2");
        assertTrue(b.setLastModified(1000000000000L));

        write(
                "xsl/lib/copy.xsl",
                "<xsl:stylesheet version='3.0'"
                        + " xmlns:xsl='http://www.w3.org/1999/XSL/Transform'><xsl:mode"
                        + " on-no-match='shallow-copy'/><!-- changed --></xsl:stylesheet>");
        BuildResult included = run("-Pworkers=1");
        assertEquals(TaskOutcome.SUCCESS, included.task(":transform").getOutcome());
        assertFalse(included.getOutput().contains("reusing"));
        assertTrue(b.lastModified() > 1000000000000L);
    }

    @Test
    public void replacementRejectsOverwritingInputEvenWhenErrorsAreNonfatal() throws IOException {
        write("settings.gradle", "rootProject.name = 'safe-transform'");
        write(
                "build.gradle",
                """
                plugins { id 'org.flowdigger.xml' }
                tasks.register('transform', org.flowdigger.gradle.xml.XsltTask) {
                    stylesheet.set(file('transform.xsl'))
                    source(fileTree('inputs') { include '**/*.xml' })
                    outputDir.set(layout.projectDirectory.dir('inputs'))
                    replaceExistingOutputs.set(true)
                    failOnError.set(false)
                }
                """);
        write(
                "transform.xsl",
                "<xsl:stylesheet version='3.0' xmlns:xsl='http://www.w3.org/1999/XSL/Transform'>"
                        + "<xsl:mode on-no-match='shallow-copy'/></xsl:stylesheet>");
        write("inputs/a.xml", "<a>keep</a>");
        BuildResult result =
                GradleRunner.create()
                        .withProjectDir(project.getRoot())
                        .withPluginClasspath()
                        .withArguments("transform", "--stacktrace")
                        .buildAndFail();
        assertTrue(result.getOutput().contains("Invalid output path"));
        assertEquals("<a>keep</a>", Files.readString(file("inputs/a.xml").toPath()));
    }

    private void verifyIncremental(String type, String property, String script, String content)
            throws IOException {
        write("settings.gradle", "rootProject.name = 'incremental-transform'");
        write(
                "build.gradle",
                """
                plugins { id 'org.flowdigger.xml' }
                tasks.register('transform', org.flowdigger.gradle.xml.%s) {
                    %s.set(file('%s'))
                    source(fileTree('inputs') { include '**/*.xml' })
                    outputDir.set(layout.buildDirectory.dir('outputs'))
                    outputExtension.set('.xir')
                    inputs.file('shared.txt')
                    force.set(providers.gradleProperty('force').map { it.toBoolean() }.orElse(false))
                    replaceExistingOutputs.set(true)
                }
                """
                        .formatted(type, property, script));
        write(script, content);
        write("shared.txt", "shared");
        write("inputs/a.xml", "<a>one</a>");
        write("inputs/b.xml", "<b>two</b>");

        assertEquals(TaskOutcome.SUCCESS, run().task(":transform").getOutcome());
        assertEquals(TaskOutcome.UP_TO_DATE, run().task(":transform").getOutcome());
        File a = file("build/outputs/a.xir");
        File b = file("build/outputs/b.xir");
        String oldB = Files.readString(b.toPath());
        assertTrue(b.setLastModified(1000000000000L));
        write("inputs/a.xml", "<a>changed</a>");
        BuildResult changed = run();
        assertEquals(TaskOutcome.SUCCESS, changed.task(":transform").getOutcome());
        assertTrue(Files.readString(a.toPath()).contains("changed"));
        assertEquals(oldB, Files.readString(b.toPath()));
        assertEquals(1000000000000L, b.lastModified());
        assertFalse(changed.getOutput().contains(file("inputs/b.xml").getCanonicalPath() + " ->"));

        write("inputs/c.xml", "<c>new</c>");
        run();
        assertTrue(file("build/outputs/c.xir").isFile());
        assertEquals(1000000000000L, b.lastModified());

        write(script, content + "\n");
        run();
        assertTrue(b.lastModified() > 1000000000000L);
        assertTrue(b.setLastModified(1000000000000L));
        write("shared.txt", "changed");
        run();
        assertTrue(b.lastModified() > 1000000000000L);
        assertTrue(b.setLastModified(1000000000000L));
        run("-Pforce=true");
        assertTrue(b.lastModified() > 1000000000000L);
        assertTrue(b.setLastModified(1000000000000L));
        run("-Pforce=true");
        assertTrue(b.lastModified() > 1000000000000L);
        assertTrue(b.setLastModified(1000000000000L));
        run("--rerun-tasks");
        assertTrue(b.lastModified() > 1000000000000L);
        assertTrue(b.delete());
        run();
        assertTrue(b.isFile());
        Files.writeString(b.toPath(), "tampered", StandardCharsets.UTF_8);
        run();
        assertEquals(oldB, Files.readString(b.toPath()));
        write("inputs/a.xml", "<broken>");
        BuildResult failure =
                GradleRunner.create()
                        .withProjectDir(project.getRoot())
                        .withPluginClasspath()
                        .withArguments("transform", "--configuration-cache")
                        .buildAndFail();
        assertTrue(failure.getOutput().contains("[FAILURE]"));
        write("inputs/a.xml", "<a>recovered</a>");
        run();
        assertTrue(Files.readString(a.toPath()).contains("recovered"));
    }

    private File file(String path) {
        return new File(project.getRoot(), path);
    }

    private void write(String path, String content) throws IOException {
        File file = file(path);
        Files.createDirectories(file.toPath().getParent());
        Files.writeString(file.toPath(), content, StandardCharsets.UTF_8);
    }

    private BuildResult run(String... args) {
        java.util.List<String> arguments = new java.util.ArrayList<>();
        arguments.add("transform");
        arguments.add("--configuration-cache");
        java.util.Collections.addAll(arguments, args);
        return GradleRunner.create()
                .withProjectDir(project.getRoot())
                .withPluginClasspath()
                .withArguments(arguments)
                .build();
    }
}
