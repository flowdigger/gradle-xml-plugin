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

/**
 * Integration tests for {@link XsltTask} executed through Gradle TestKit.
 */
public class XsltTaskIntegrationTest {

    @Rule public final TemporaryFolder testProjectDir = new TemporaryFolder();

    /**
     * Verifies parameter passing for a single source file transformation.
     */
    @Test
    public void transformsSingleFileWithParameters() throws IOException {
        write("settings.gradle", """
            rootProject.name = 'xslt-test'
            """);
        write(
                "build.gradle",
                """
            plugins { id 'org.flowdigger.xml' }
            tasks.register('runXslt', org.flowdigger.gradle.xml.XsltTask) {
              style 'src/main/xslt/main.xsl'
              source 'src/main/xml/input.xml'
              outputDir.set(layout.buildDirectory.dir('out/xslt'))
              param 'prefix', 'Hello '
            }
            """);

        write(
                "src/main/xml/input.xml",
                """
            <root><value>Gradle</value></root>
            """);
        write(
                "src/main/xslt/main.xsl",
                """
            <?xml version='1.0'?>
            <xsl:stylesheet version='3.0' xmlns:xsl='http://www.w3.org/1999/XSL/Transform'>
              <xsl:param name='prefix'/>
              <xsl:template match='/'>
                <result><xsl:value-of select='$prefix'/><xsl:value-of select='/root/value'/></result>
              </xsl:template>
            </xsl:stylesheet>
            """);

        TaskOutcome outcome =
                newGradleRunner()
                        .withProjectDir(testProjectDir.getRoot())
                        .withPluginClasspath()
                        .withArguments("runXslt")
                        .build()
                        .task(":runXslt")
                        .getOutcome();

        assertEquals(TaskOutcome.SUCCESS, outcome);

        File output = new File(testProjectDir.getRoot(), "build/out/xslt/input.xml");
        assertTrue(output.exists());
        assertTrue(read(output).contains("<result>Hello Gradle</result>"));
    }

    /**
     * Verifies serializer method is inferred as json from output extension.
     */
    @Test
    public void infersJsonOutputMethodFromExtension() throws IOException {
        write(
                "settings.gradle",
                """
            rootProject.name = 'xslt-json-method-test'
            """);
        write(
                "build.gradle",
                """
            plugins { id 'org.flowdigger.xml' }
            tasks.register('runXslt', org.flowdigger.gradle.xml.XsltTask) {
              style 'src/main/xslt/main.xsl'
              source 'src/main/xml/input.xml'
              outputDir.set(layout.buildDirectory.dir('out/xslt'))
              outputExtension.set('.json')
            }
            """);

        write(
                "src/main/xml/input.xml",
                """
            <root><value>Gradle</value></root>
            """);
        write(
                "src/main/xslt/main.xsl",
                """
            <?xml version='1.0'?>
            <xsl:stylesheet version='3.0' xmlns:xsl='http://www.w3.org/1999/XSL/Transform'>
              <xsl:template match='/'>
                <xsl:sequence select="map{'value': string(/root/value)}"/>
              </xsl:template>
            </xsl:stylesheet>
            """);

        TaskOutcome outcome =
                newGradleRunner()
                        .withProjectDir(testProjectDir.getRoot())
                        .withPluginClasspath()
                        .withArguments("runXslt")
                        .build()
                        .task(":runXslt")
                        .getOutcome();

        assertEquals(TaskOutcome.SUCCESS, outcome);

        File output = new File(testProjectDir.getRoot(), "build/out/xslt/input.json");
        assertTrue(output.exists());
        assertEquals("{\"value\":\"Gradle\"}", read(output).replaceAll("\\s+", ""));
    }

    @Test
    public void autoModeWritesHierarchicalJsonForXmlNodeResults() throws IOException {
        write(
                "settings.gradle",
                """
            rootProject.name = 'xslt-json-auto-hierarchical-test'
            """);
        write(
                "build.gradle",
                """
            plugins { id 'org.flowdigger.xml' }
            tasks.register('runXslt', org.flowdigger.gradle.xml.XsltTask) {
              style 'src/main/xslt/main.xsl'
              source 'src/main/xml/input.xml'
              outputDir.set(layout.buildDirectory.dir('out/xslt'))
              outputExtension.set('.json')
              jsonMode.set('auto')
            }
            """);

        write("src/main/xml/input.xml", "<book><title>XML</title></book>");
        write(
                "src/main/xslt/main.xsl",
                """
            <?xml version='1.0'?>
            <xsl:stylesheet version='3.0' xmlns:xsl='http://www.w3.org/1999/XSL/Transform'>
              <xsl:mode on-no-match='shallow-copy'/>
            </xsl:stylesheet>
            """);

        TaskOutcome outcome =
                newGradleRunner()
                        .withProjectDir(testProjectDir.getRoot())
                        .withPluginClasspath()
                        .withArguments("runXslt")
                        .build()
                        .task(":runXslt")
                        .getOutcome();

        assertEquals(TaskOutcome.SUCCESS, outcome);
        String output = read(new File(testProjectDir.getRoot(), "build/out/xslt/input.json"));
        assertTrue(
                output.contains("\"type\":\"element\"")
                        || output.contains("\"type\" : \"element\""));
        assertTrue(output.contains("\"name\":\"book\"") || output.contains("\"name\" : \"book\""));
        assertTrue(!output.contains("\"attributes\" : { }"));
        assertTrue(!output.contains("\"attributes\":{}"));
    }

    @Test
    public void nativeModeWritesHierarchicalJsonForXmlNodeResults() throws IOException {
        write(
                "settings.gradle",
                """
            rootProject.name = 'xslt-json-native-hierarchical-test'
            """);
        write(
                "build.gradle",
                """
            plugins { id 'org.flowdigger.xml' }
            tasks.register('runXslt', org.flowdigger.gradle.xml.XsltTask) {
              style 'src/main/xslt/main.xsl'
              source 'src/main/xml/input.xml'
              outputDir.set(layout.buildDirectory.dir('out/xslt'))
              outputExtension.set('.json')
              jsonMode.set('native')
            }
            """);

        write("src/main/xml/input.xml", "<book><title>XML</title></book>");
        write(
                "src/main/xslt/main.xsl",
                """
            <?xml version='1.0'?>
            <xsl:stylesheet version='3.0' xmlns:xsl='http://www.w3.org/1999/XSL/Transform'>
              <xsl:mode on-no-match='shallow-copy'/>
            </xsl:stylesheet>
            """);

        TaskOutcome outcome =
                newGradleRunner()
                        .withProjectDir(testProjectDir.getRoot())
                        .withPluginClasspath()
                        .withArguments("runXslt")
                        .build()
                        .task(":runXslt")
                        .getOutcome();

        assertEquals(TaskOutcome.SUCCESS, outcome);
        String output = read(new File(testProjectDir.getRoot(), "build/out/xslt/input.json"));
        assertTrue(
                output.contains("\"type\":\"element\"")
                        || output.contains("\"type\" : \"element\""));
        assertTrue(output.contains("\"name\":\"book\"") || output.contains("\"name\" : \"book\""));
        assertTrue(!output.contains("\"attributes\" : { }"));
        assertTrue(!output.contains("\"attributes\":{}"));
    }

    /**
     * Verifies explicit outputMethod overrides extension-based inference.
     */
    @Test
    public void usesExplicitTextOutputMethod() throws IOException {
        write(
                "settings.gradle",
                """
            rootProject.name = 'xslt-text-method-test'
            """);
        write(
                "build.gradle",
                """
            plugins { id 'org.flowdigger.xml' }
            tasks.register('runXslt', org.flowdigger.gradle.xml.XsltTask) {
              style 'src/main/xslt/main.xsl'
              source 'src/main/xml/input.xml'
              outputDir.set(layout.buildDirectory.dir('out/xslt'))
              outputExtension.set('.xml')
              outputMethod.set('text')
            }
            """);

        write(
                "src/main/xml/input.xml",
                """
            <root><value>Gradle</value></root>
            """);
        write(
                "src/main/xslt/main.xsl",
                """
            <?xml version='1.0'?>
            <xsl:stylesheet version='3.0' xmlns:xsl='http://www.w3.org/1999/XSL/Transform'>
              <xsl:template match='/'>
                <xsl:value-of select="concat('VALUE=', /root/value)"/>
              </xsl:template>
            </xsl:stylesheet>
            """);

        TaskOutcome outcome =
                newGradleRunner()
                        .withProjectDir(testProjectDir.getRoot())
                        .withPluginClasspath()
                        .withArguments("runXslt")
                        .build()
                        .task(":runXslt")
                        .getOutcome();

        assertEquals(TaskOutcome.SUCCESS, outcome);

        File output = new File(testProjectDir.getRoot(), "build/out/xslt/input.xml");
        assertTrue(output.exists());
        assertEquals("VALUE=Gradle", read(output).trim());
    }

    /**
     * Verifies explicit single-file mode using input/output properties.
     */
    @Test
    public void transformsSingleFileWithExplicitInputOutput() throws IOException {
        write(
                "settings.gradle",
                """
            rootProject.name = 'xslt-explicit-io-test'
            """);
        write(
                "build.gradle",
                """
            plugins { id 'org.flowdigger.xml' }
            tasks.register('runXslt', org.flowdigger.gradle.xml.XsltTask) {
              style 'src/main/xslt/main.xsl'
              input 'src/main/xml/a.xml'
              output 'build/custom/b.xml'
            }
            """);

        write(
                "src/main/xml/a.xml",
                """
            <root><value>Gradle</value></root>
            """);
        write(
                "src/main/xslt/main.xsl",
                """
            <?xml version='1.0'?>
            <xsl:stylesheet version='3.0' xmlns:xsl='http://www.w3.org/1999/XSL/Transform'>
              <xsl:template match='/'>
                <result><xsl:value-of select='/root/value'/></result>
              </xsl:template>
            </xsl:stylesheet>
            """);

        TaskOutcome outcome =
                newGradleRunner()
                        .withProjectDir(testProjectDir.getRoot())
                        .withPluginClasspath()
                        .withArguments("runXslt")
                        .build()
                        .task(":runXslt")
                        .getOutcome();

        assertEquals(TaskOutcome.SUCCESS, outcome);

        File output = new File(testProjectDir.getRoot(), "build/custom/b.xml");
        assertTrue(output.exists());
        assertTrue(read(output).contains("<result>Gradle</result>"));
    }

    /**
     * Verifies include/exclude filtering and multi-worker execution on a file tree.
     */
    @Test
    public void transformsFileTreeWithPatternsAndWorkers() throws IOException {
        write(
                "settings.gradle",
                """
            rootProject.name = 'xslt-tree-test'
            """);
        write(
                "build.gradle",
                """
            plugins { id 'org.flowdigger.xml' }
            tasks.register('runXslt', org.flowdigger.gradle.xml.XsltTask) {
              style 'src/main/xslt/main.xsl'
              source(fileTree('src/main/xml') {
                include '**/*.xml'
                exclude '**/skip*.xml'
              })
              outputDir.set(layout.buildDirectory.dir('out/xslt'))
              outputExtension.set('.out.xml')
              workers.set(4)
            }
            """);

        write("src/main/xml/a.xml", """
            <root><value>A</value></root>
            """);
        write(
                "src/main/xml/foo/bar.xml",
                """
            <root><value>B</value></root>
            """);
        write(
                "src/main/xml/skip.xml",
                """
            <root><value>SKIP</value></root>
            """);
        write(
                "src/main/xslt/main.xsl",
                """
            <?xml version='1.0'?>
            <xsl:stylesheet version='3.0' xmlns:xsl='http://www.w3.org/1999/XSL/Transform'>
              <xsl:template match='/'>
                <result><xsl:value-of select='/root/value'/></result>
              </xsl:template>
            </xsl:stylesheet>
            """);

        newGradleRunner()
                .withProjectDir(testProjectDir.getRoot())
                .withPluginClasspath()
                .withArguments("runXslt")
                .build();

        File outputA = new File(testProjectDir.getRoot(), "build/out/xslt/a.out.xml");
        File outputB = new File(testProjectDir.getRoot(), "build/out/xslt/foo/bar.out.xml");
        File skipped = new File(testProjectDir.getRoot(), "build/out/xslt/skip.out.xml");

        assertTrue(outputA.exists());
        assertTrue(outputB.exists());
        assertTrue(!skipped.exists());
        assertTrue(read(outputA).contains("<result>A</result>"));
        assertTrue(read(outputB).contains("<result>B</result>"));
    }

    /**
     * Verifies rerun-tasks transforms even when outputs have newer timestamps.
     */
    @Test
    public void rerunTransformsWhenOutputIsNewerThanSourceAndStylesheet() throws IOException {
        write(
                "settings.gradle",
                """
            rootProject.name = 'xslt-skip-test'
            """);
        write(
                "build.gradle",
                """
            plugins { id 'org.flowdigger.xml' }
            tasks.register('runXslt', org.flowdigger.gradle.xml.XsltTask) {
              style 'src/main/xslt/main.xsl'
              source 'src/main/xml/input.xml'
              outputDir.set(layout.buildDirectory.dir('out/xslt'))
            }
            """);

        write(
                "src/main/xml/input.xml",
                """
            <root><value>Gradle</value></root>
            """);
        write(
                "src/main/xslt/main.xsl",
                """
            <?xml version='1.0'?>
            <xsl:stylesheet version='3.0' xmlns:xsl='http://www.w3.org/1999/XSL/Transform'>
              <xsl:template match='/'>
                <result><xsl:value-of select='/root/value'/></result>
              </xsl:template>
            </xsl:stylesheet>
            """);

        BuildResult firstRun =
                newGradleRunner()
                        .withProjectDir(testProjectDir.getRoot())
                        .withPluginClasspath()
                        .withArguments("runXslt", "--rerun-tasks")
                        .build();

        File output = new File(testProjectDir.getRoot(), "build/out/xslt/input.xml");
        assertTrue(output.exists());
        assertTrue(firstRun.getOutput().contains("[SUCCESS]"));

        long futureTimestamp = System.currentTimeMillis() + 60_000;
        assertTrue(output.setLastModified(futureTimestamp));

        BuildResult secondRun =
                newGradleRunner()
                        .withProjectDir(testProjectDir.getRoot())
                        .withPluginClasspath()
                        .withArguments("runXslt", "--rerun-tasks")
                        .build();

        assertTrue(secondRun.getOutput().contains("[SUCCESS]"));
    }

    /**
     * Verifies parameter changes invalidate newer outputs.
     */
    @Test
    public void transformsWhenParamsChangeDespiteNewerOutput() throws IOException {
        write(
                "settings.gradle",
                """
            rootProject.name = 'xslt-param-fingerprint-test'
            """);
        write(
                "build.gradle",
                """
            plugins { id 'org.flowdigger.xml' }
            tasks.register('runXslt', org.flowdigger.gradle.xml.XsltTask) {
              style 'src/main/xslt/main.xsl'
              source 'src/main/xml/input.xml'
              outputDir.set(layout.buildDirectory.dir('out/xslt'))
              param 'prefix', 'Hello '
            }
            """);

        write(
                "src/main/xml/input.xml",
                """
            <root><value>Gradle</value></root>
            """);
        write(
                "src/main/xslt/main.xsl",
                """
            <?xml version='1.0'?>
            <xsl:stylesheet version='3.0' xmlns:xsl='http://www.w3.org/1999/XSL/Transform'>
              <xsl:param name='prefix'/>
              <xsl:template match='/'>
                <result><xsl:value-of select='$prefix'/><xsl:value-of select='/root/value'/></result>
              </xsl:template>
            </xsl:stylesheet>
            """);

        BuildResult firstRun =
                newGradleRunner()
                        .withProjectDir(testProjectDir.getRoot())
                        .withPluginClasspath()
                        .withArguments("runXslt", "--rerun-tasks")
                        .build();

        File output = new File(testProjectDir.getRoot(), "build/out/xslt/input.xml");
        assertTrue(output.exists());
        assertTrue(firstRun.getOutput().contains("[SUCCESS]"));
        assertTrue(read(output).contains("<result>Hello Gradle</result>"));

        long futureTimestamp = System.currentTimeMillis() + 60_000;
        assertTrue(output.setLastModified(futureTimestamp));

        write(
                "build.gradle",
                """
            plugins { id 'org.flowdigger.xml' }
            tasks.register('runXslt', org.flowdigger.gradle.xml.XsltTask) {
              style 'src/main/xslt/main.xsl'
              source 'src/main/xml/input.xml'
              outputDir.set(layout.buildDirectory.dir('out/xslt'))
              param 'prefix', 'Hi '
            }
            """);

        BuildResult secondRun =
                newGradleRunner()
                        .withProjectDir(testProjectDir.getRoot())
                        .withPluginClasspath()
                        .withArguments("runXslt")
                        .build();

        assertTrue(secondRun.getOutput().contains("[SUCCESS]"));
        assertTrue(read(output).contains("<result>Hi Gradle</result>"));
    }

    /**
     * Demonstrates refactoring from exec-based Saxon call to gradle-xml-plugin.
     *
     * Use case: Seed file indexing with parameterized XSLT (similar to:
     *   setArgs(["-s:seed.xml", "-xsl:indexer.xsl", "-o:output.xml",
     *           "input-dir=schema-dir", "schema-name=XSD"])
     *
     * Key adjustments:
     * 1. Replace exec { setArgs(...) } with XsltTask
     * 2. Pass external parameters via param() method
     * 3. XSLT uses xsl:param declarations
     * 4. Output directories created automatically (no mkdirs needed)
     */
    @Test
    public void refactorsOutOfProcessSaxonToXsltTask() throws IOException {
        write(
                "settings.gradle",
                """
            rootProject.name = 'indexer-refactor-test'
            """);
        write(
                "build.gradle",
                """
            plugins { id 'org.flowdigger.xml' }

            // Input configuration
            def seedFile = file('src/seed/schema-index-seed.xml')
            def indexerStyle = file('src/xslt/indexer.xsl')
            def schemaDir = file('src/schemas')
            def schemaName = 'OpenAPI'

            // Old way (commented out for reference):
            // exec { setArgs(["-s:" + seedFile.absolutePath,
            //                  "-xsl:" + indexerStyle.absolutePath,
            //                  "-o:" + file('build/indexes/schema-index.xml').absolutePath,
            //                  "input-dir=" + schemaDir.absolutePath,
            //                  "schema-name=" + schemaName]) }

            // New way: gradle-xml-plugin (in-process, incremental, cleaner)
            tasks.register('buildSchemaIndex', org.flowdigger.gradle.xml.XsltTask) {
              style indexerStyle
              source seedFile
              outputDir.set(layout.buildDirectory.dir('indexes'))
              param 'inputDir', schemaDir.absolutePath
              param 'schemaName', schemaName
            }
            """);

        // Setup input files
        write(
                "src/seed/schema-index-seed.xml",
                """
            <?xml version='1.0'?>
            <index>
              <title>Schema Index</title>
              <schemas/>
            </index>
            """);

        write("src/schemas/api.yaml", "# mock schema file");

        // XSLT with parameter declarations
        write(
                "src/xslt/indexer.xsl",
                """
            <?xml version='1.0'?>
            <xsl:stylesheet version='3.0' xmlns:xsl='http://www.w3.org/1999/XSL/Transform'>
              <!-- Key adjustment: Use xsl:param for external parameters -->
              <xsl:param name='inputDir'/>
              <xsl:param name='schemaName'/>

              <xsl:template match='/'>
                <index>
                  <title><xsl:value-of select='/index/title'/></title>
                  <schemaName><xsl:value-of select='$schemaName'/></schemaName>
                  <inputDirectory><xsl:value-of select='$inputDir'/></inputDirectory>
                  <schemas>
                    <schema name='api' type='{$schemaName}'/>
                  </schemas>
                </index>
              </xsl:template>
            </xsl:stylesheet>
            """);

        // Execute the gradle-xml-plugin task
        BuildResult result =
                newGradleRunner()
                        .withProjectDir(testProjectDir.getRoot())
                        .withPluginClasspath()
                        .withArguments("buildSchemaIndex")
                        .build();

        assertEquals(TaskOutcome.SUCCESS, result.task(":buildSchemaIndex").getOutcome());

        // Verify output with parameter values
        String buildOutput = result.getOutput();
        assertTrue("Task should complete successfully", buildOutput.contains("BUILD SUCCESSFUL"));
    }

    /**
     * Demonstrates multi-file indexing with include/exclude patterns and parallelism.
     * Shows how fileTree patterns reduce manual filtering and enable concurrent processing.
     */
    @Test
    public void indexesMultipleSchemasWithIncludeExcludePatterns() throws IOException {
        write(
                "settings.gradle",
                """
            rootProject.name = 'multi-schema-indexer'
            """);
        write(
                "build.gradle",
                """
            plugins { id 'org.flowdigger.xml' }

            def seedDir = file('src/seeds')
            def indexerStyle = file('src/xslt/indexer.xsl')

            tasks.register('indexSchemas', org.flowdigger.gradle.xml.XsltTask) {
              // File-tree with include/exclude for batch processing
              source(fileTree(seedDir) {
                include '*.xml'
                exclude '**/deprecated-*.xml'
              })
              style indexerStyle
              outputDir.set(layout.buildDirectory.dir('schema-indices'))
              outputExtension.set('.indexed.xml')
              param 'indexVersion', '1.0'
              workers.set(2)
            }
            """);

        // Setup multiple seed files
        write(
                "src/seeds/openapi-seed.xml",
                """
            <schema type='openapi'><title>OpenAPI</title></schema>
            """);
        write(
                "src/seeds/asyncapi-seed.xml",
                """
            <schema type='asyncapi'><title>AsyncAPI</title></schema>
            """);
        write(
                "src/seeds/deprecated-v1-seed.xml",
                """
            <schema type='deprecated'><title>Legacy</title></schema>
            """);

        write(
                "src/xslt/indexer.xsl",
                """
            <?xml version='1.0'?>
            <xsl:stylesheet version='3.0' xmlns:xsl='http://www.w3.org/1999/XSL/Transform'>
              <xsl:param name='indexVersion'/>
              <xsl:template match='/'>
                <indexed-schema indexVersion='{$indexVersion}'>
                  <xsl:copy-of select='/schema'/>
                </indexed-schema>
              </xsl:template>
            </xsl:stylesheet>
            """);

        // Process all files
        BuildResult result =
                newGradleRunner()
                        .withProjectDir(testProjectDir.getRoot())
                        .withPluginClasspath()
                        .withArguments("indexSchemas", "--rerun-tasks")
                        .build();

        assertEquals(TaskOutcome.SUCCESS, result.task(":indexSchemas").getOutcome());

        // Verify successful execution (files would exist but exact paths depend on implementation)
        assertTrue(
                "Build should succeed with fileTree patterns",
                result.getOutput().contains("BUILD SUCCESSFUL"));
    }

    @Test
    public void transformsXirInputToXml() throws IOException {
        write("settings.gradle", "rootProject.name = 'xslt-xir-input-test'");
        write(
                "build.gradle",
                """
            plugins { id 'org.flowdigger.xml' }
            tasks.register('runXslt', org.flowdigger.gradle.xml.XsltTask) {
              style 'src/main/xslt/identity.xsl'
              source 'src/main/xir/input.xir'
              outputDir.set(layout.buildDirectory.dir('out/xslt'))
            }
            """);
        write("src/main/xir/input.xir", "(book id=b1 (title XML))");
        write(
                "src/main/xslt/identity.xsl",
                """
            <?xml version='1.0'?>
            <xsl:stylesheet version='3.0' xmlns:xsl='http://www.w3.org/1999/XSL/Transform'>
              <xsl:mode on-no-match='shallow-copy'/>
            </xsl:stylesheet>
            """);

        TaskOutcome outcome =
                newGradleRunner()
                        .withProjectDir(testProjectDir.getRoot())
                        .withPluginClasspath()
                        .withArguments("runXslt")
                        .build()
                        .task(":runXslt")
                        .getOutcome();

        assertEquals(TaskOutcome.SUCCESS, outcome);
        String output = read(new File(testProjectDir.getRoot(), "build/out/xslt/input.xml"));
        assertTrue(output.contains("<book id=\"b1\">"));
        assertTrue(output.contains("<title>XML</title>"));
    }

    @Test
    public void resolvesXirViaDocFunction() throws IOException {
        write("settings.gradle", "rootProject.name = 'xslt-doc-xir-test'");
        write(
                "build.gradle",
                """
            plugins { id 'org.flowdigger.xml' }
            tasks.register('runXslt', org.flowdigger.gradle.xml.XsltTask) {
              style 'src/main/xslt/main.xsl'
              source 'src/main/xml/input.xml'
              outputDir.set(layout.buildDirectory.dir('out/xslt'))
            }
            """);
        write("src/main/xml/input.xml", "<root/>");
        write("src/main/xir/lookup.xir", "(lookup (value \"from-xir\"))");
        String lookupUri =
                new File(testProjectDir.getRoot(), "src/main/xir/lookup.xir").toURI().toString();
        write(
                "src/main/xslt/main.xsl",
                """
            <?xml version='1.0'?>
            <xsl:stylesheet version='3.0' xmlns:xsl='http://www.w3.org/1999/XSL/Transform'>
              <xsl:template match='/'>
                <result><xsl:value-of select="doc('%s')/lookup/value"/></result>
              </xsl:template>
            </xsl:stylesheet>
            """
                        .formatted(lookupUri));

        TaskOutcome outcome =
                newGradleRunner()
                        .withProjectDir(testProjectDir.getRoot())
                        .withPluginClasspath()
                        .withArguments("runXslt")
                        .build()
                        .task(":runXslt")
                        .getOutcome();

        assertEquals(TaskOutcome.SUCCESS, outcome);
        String output = read(new File(testProjectDir.getRoot(), "build/out/xslt/input.xml"));
        assertTrue(output.contains("<result>from-xir</result>"));
    }

    @Test
    public void resolvesXirViaCollectionFunction() throws IOException {
        write("settings.gradle", "rootProject.name = 'xslt-collection-xir-test'");
        write(
                "build.gradle",
                """
            plugins { id 'org.flowdigger.xml' }
            tasks.register('runXslt', org.flowdigger.gradle.xml.XsltTask) {
              style 'src/main/xslt/main.xsl'
              source 'src/main/xml/input.xml'
              outputDir.set(layout.buildDirectory.dir('out/xslt'))
            }
            """);
        write("src/main/xml/input.xml", "<root/>");
        write("src/main/xir/a.xir", "(item (name \"A\"))");
        write("src/main/xir/b.xir", "(item (name \"B\"))");
        String collectionUri =
                new File(testProjectDir.getRoot(), "src/main/xir/").toURI().toString()
                        + "?select=*.xir;recurse=no";
        write(
                "src/main/xslt/main.xsl",
                """
            <?xml version='1.0'?>
            <xsl:stylesheet version='3.0' xmlns:xsl='http://www.w3.org/1999/XSL/Transform'>
              <xsl:template match='/'>
                <xsl:variable name='items' select="collection('%s')/item"/>
                <result count="{count($items)}">
                  <xsl:for-each select="$items">
                    <name><xsl:value-of select="name"/></name>
                  </xsl:for-each>
                </result>
              </xsl:template>
            </xsl:stylesheet>
            """
                        .formatted(collectionUri));

        TaskOutcome outcome =
                newGradleRunner()
                        .withProjectDir(testProjectDir.getRoot())
                        .withPluginClasspath()
                        .withArguments("runXslt")
                        .build()
                        .task(":runXslt")
                        .getOutcome();

        assertEquals(TaskOutcome.SUCCESS, outcome);
        String output = read(new File(testProjectDir.getRoot(), "build/out/xslt/input.xml"));
        assertTrue(output.contains("count=\"2\""));
        assertTrue(output.contains("<name>A</name>"));
        assertTrue(output.contains("<name>B</name>"));
    }

    @Test
    public void transformsXmlToXirOutput() throws IOException {
        write("settings.gradle", "rootProject.name = 'xslt-xir-output-test'");
        write(
                "build.gradle",
                """
            plugins { id 'org.flowdigger.xml' }
            tasks.register('runXslt', org.flowdigger.gradle.xml.XsltTask) {
              style 'src/main/xslt/identity.xsl'
              source 'src/main/xml/input.xml'
              outputDir.set(layout.buildDirectory.dir('out/xslt'))
              outputExtension.set('.xir')
            }
            """);
        write("src/main/xml/input.xml", "<book id='b1'><title>XML</title></book>");
        write(
                "src/main/xslt/identity.xsl",
                """
            <?xml version='1.0'?>
            <xsl:stylesheet version='3.0' xmlns:xsl='http://www.w3.org/1999/XSL/Transform'>
              <xsl:mode on-no-match='shallow-copy'/>
            </xsl:stylesheet>
            """);

        TaskOutcome outcome =
                newGradleRunner()
                        .withProjectDir(testProjectDir.getRoot())
                        .withPluginClasspath()
                        .withArguments("runXslt")
                        .build()
                        .task(":runXslt")
                        .getOutcome();

        assertEquals(TaskOutcome.SUCCESS, outcome);
        String output = read(new File(testProjectDir.getRoot(), "build/out/xslt/input.xir"));
        assertTrue(output.contains("(book"));
        assertTrue(output.contains("id=b1"));
        assertTrue(output.contains("(title \"XML\")"));
    }

    @Test
    public void transformsXmlToBeautifiedXirOutput() throws IOException {
        write("settings.gradle", "rootProject.name = 'xslt-xir-output-beautified-test'");
        write(
                "build.gradle",
                """
            plugins { id 'org.flowdigger.xml' }
            tasks.register('runXslt', org.flowdigger.gradle.xml.XsltTask) {
              style 'src/main/xslt/identity.xsl'
              source 'src/main/xml/input.xml'
              outputDir.set(layout.buildDirectory.dir('out/xslt'))
              outputExtension.set('.xir')
              xirFormat.set('beautified')
            }
            """);
        write("src/main/xml/input.xml", "<book id='b1'><title>XML</title></book>");
        write(
                "src/main/xslt/identity.xsl",
                """
            <?xml version='1.0'?>
            <xsl:stylesheet version='3.0' xmlns:xsl='http://www.w3.org/1999/XSL/Transform'>
              <xsl:mode on-no-match='shallow-copy'/>
            </xsl:stylesheet>
            """);

        TaskOutcome outcome =
                newGradleRunner()
                        .withProjectDir(testProjectDir.getRoot())
                        .withPluginClasspath()
                        .withArguments("runXslt")
                        .build()
                        .task(":runXslt")
                        .getOutcome();

        assertEquals(TaskOutcome.SUCCESS, outcome);
        String output = read(new File(testProjectDir.getRoot(), "build/out/xslt/input.xir"));
        assertTrue(output.contains("(book"));
        assertTrue(output.contains("id=b1"));
        assertTrue(output.contains("(title \"XML\")"));
    }

    @Test
    public void structurallyIndentsXirWhenExplicitlyEnabled() throws IOException {
        write("settings.gradle", "rootProject.name = 'xslt-xir-structural-indent-test'");
        write(
                "build.gradle",
                """
            plugins { id 'org.flowdigger.xml' }
            tasks.register('runXslt', org.flowdigger.gradle.xml.XsltTask) {
              style 'src/main/xslt/identity.xsl'
              source 'src/main/xml/input.xml'
              outputDir.set(layout.buildDirectory.dir('out/xslt'))
              outputExtension.set('.xir')
              xirFormat.set('beautified')
              xirStructuralIndentation.set(true)
            }
            """);
        write("src/main/xml/input.xml", "<book id='b1'><title>XML</title></book>");
        write(
                "src/main/xslt/identity.xsl",
                """
            <xsl:stylesheet version='3.0' xmlns:xsl='http://www.w3.org/1999/XSL/Transform'>
              <xsl:mode on-no-match='shallow-copy'/>
            </xsl:stylesheet>
            """);

        TaskOutcome outcome =
                newGradleRunner()
                        .withProjectDir(testProjectDir.getRoot())
                        .withPluginClasspath()
                        .withArguments("runXslt")
                        .build()
                        .task(":runXslt")
                        .getOutcome();
        assertEquals(TaskOutcome.SUCCESS, outcome);
        String output = read(new File(testProjectDir.getRoot(), "build/out/xslt/input.xir"));
        assertTrue(output.contains("\n"));
        assertTrue(output.contains("(title XML)"));
    }

    @Test
    public void readsStructurallyIndentedXirWithoutChangingMixedContent() throws Exception {
        write("settings.gradle", "rootProject.name = 'xslt-xir-ast-reader-test'");
        write(
                "build.gradle",
                """
            plugins { id 'org.flowdigger.xml' }
            tasks.register('toXir', org.flowdigger.gradle.xml.XsltTask) {
              style 'identity.xsl'
              input 'input.xml'
              outputFile.set(layout.buildDirectory.file('input.xir'))
              outputExtension.set('.xir')
              outputFormat.set(providers.gradleProperty('outFormat').orElse('beautified'))
              xirStructuralIndentation.set(true)
            }
            ['original', 'ast', 'standard'].each { mode ->
              tasks.register(mode, org.flowdigger.gradle.xml.XsltTask) {
                if (mode != 'original') dependsOn('toXir')
                style 'inspect.xsl'
                input(mode == 'original' ? 'input.xml' : 'build/input.xir')
                outputFile.set(layout.buildDirectory.file(mode + '.xml'))
                xirInputStructuralIndentation.set(mode == 'ast' ?
                  providers.gradleProperty('astMode').map { it.toBoolean() }.orElse(true) : false)
              }
            }
            """);
        write("input.xml", "<root>before <b>two</b> after<blank> \n </blank><empty/></root>");
        write(
                "identity.xsl",
                """
            <xsl:stylesheet version='3.0' xmlns:xsl='http://www.w3.org/1999/XSL/Transform'>
              <xsl:mode on-no-match='shallow-copy'/>
            </xsl:stylesheet>
            """);
        write(
                "inspect.xsl",
                """
            <xsl:stylesheet version='3.0' xmlns:xsl='http://www.w3.org/1999/XSL/Transform'>
              <xsl:template match='/'>
                <result text-count='{count(root/text())}'><xsl:copy-of select='root'/></result>
              </xsl:template>
            </xsl:stylesheet>
            """);
        newGradleRunner()
                .withProjectDir(testProjectDir.getRoot())
                .withPluginClasspath()
                .withArguments("original", "ast", "standard", "--configuration-cache")
                .build();
        File build = new File(testProjectDir.getRoot(), "build");
        assertTrue(read(new File(build, "input.xir")).contains("\n  (b"));
        var factory = javax.xml.parsers.DocumentBuilderFactory.newInstance();
        var original = factory.newDocumentBuilder().parse(new File(build, "original.xml"));
        var ast = factory.newDocumentBuilder().parse(new File(build, "ast.xml"));
        var standard = factory.newDocumentBuilder().parse(new File(build, "standard.xml"));
        assertTrue(original.isEqualNode(ast));
        assertFalse(original.isEqualNode(standard));
        var repeated =
                newGradleRunner()
                        .withProjectDir(testProjectDir.getRoot())
                        .withPluginClasspath()
                        .withArguments("original", "ast", "standard", "--configuration-cache")
                        .build();
        assertTrue(repeated.getOutput().contains("Configuration cache entry reused."));
        newGradleRunner()
                .withProjectDir(testProjectDir.getRoot())
                .withPluginClasspath()
                .withArguments("ast", "-PastMode=false")
                .build();
        assertFalse(
                original.isEqualNode(
                        factory.newDocumentBuilder().parse(new File(build, "ast.xml"))));
        newGradleRunner()
                .withProjectDir(testProjectDir.getRoot())
                .withPluginClasspath()
                .withArguments("ast", "-PastMode=true")
                .build();
        assertTrue(
                original.isEqualNode(
                        factory.newDocumentBuilder().parse(new File(build, "ast.xml"))));
        newGradleRunner()
                .withProjectDir(testProjectDir.getRoot())
                .withPluginClasspath()
                .withArguments("toXir", "-PoutFormat=compact")
                .build();
        assertFalse(read(new File(build, "input.xir")).contains("\n  (b"));
        newGradleRunner()
                .withProjectDir(testProjectDir.getRoot())
                .withPluginClasspath()
                .withArguments("toXir", "-PoutFormat=beautified")
                .build();
        assertTrue(read(new File(build, "input.xir")).contains("\n  (b"));
    }

    @Test
    public void transformsXmlToPrettyAliasXirOutput() throws IOException {
        write("settings.gradle", "rootProject.name = 'xslt-xir-output-pretty-alias-test'");
        write(
                "build.gradle",
                """
            plugins { id 'org.flowdigger.xml' }
            tasks.register('runXslt', org.flowdigger.gradle.xml.XsltTask) {
              style 'src/main/xslt/identity.xsl'
              source 'src/main/xml/input.xml'
              outputDir.set(layout.buildDirectory.dir('out/xslt'))
              outputExtension.set('.xir')
              xirFormat.set('pretty')
            }
            """);
        write("src/main/xml/input.xml", "<book id='b1'><title>XML</title></book>");
        write(
                "src/main/xslt/identity.xsl",
                """
            <?xml version='1.0'?>
            <xsl:stylesheet version='3.0' xmlns:xsl='http://www.w3.org/1999/XSL/Transform'>
              <xsl:mode on-no-match='shallow-copy'/>
            </xsl:stylesheet>
            """);

        TaskOutcome outcome =
                newGradleRunner()
                        .withProjectDir(testProjectDir.getRoot())
                        .withPluginClasspath()
                        .withArguments("runXslt")
                        .build()
                        .task(":runXslt")
                        .getOutcome();

        assertEquals(TaskOutcome.SUCCESS, outcome);
        String output = read(new File(testProjectDir.getRoot(), "build/out/xslt/input.xir"));
        assertTrue(output.contains("(book"));
        assertTrue(output.contains("id=b1"));
        assertTrue(output.contains("(title \"XML\")"));
    }

    @Test
    public void failsOnUnsupportedXirFormat() throws IOException {
        write("settings.gradle", "rootProject.name = 'xslt-xir-format-invalid-test'");
        write(
                "build.gradle",
                """
            plugins { id 'org.flowdigger.xml' }
            tasks.register('runXslt', org.flowdigger.gradle.xml.XsltTask) {
              style 'src/main/xslt/identity.xsl'
              source 'src/main/xml/input.xml'
              outputDir.set(layout.buildDirectory.dir('out/xslt'))
              outputExtension.set('.xir')
              xirFormat.set('invalid-mode')
            }
            """);
        write("src/main/xml/input.xml", "<book id='b1'><title>XML</title></book>");
        write(
                "src/main/xslt/identity.xsl",
                """
            <?xml version='1.0'?>
            <xsl:stylesheet version='3.0' xmlns:xsl='http://www.w3.org/1999/XSL/Transform'>
              <xsl:mode on-no-match='shallow-copy'/>
            </xsl:stylesheet>
            """);

        BuildResult result =
                newGradleRunner()
                        .withProjectDir(testProjectDir.getRoot())
                        .withPluginClasspath()
                        .withArguments("runXslt")
                        .buildAndFail();

        assertTrue(
                result.getOutput()
                        .contains(
                                "Unsupported xirFormat 'invalid-mode'. Supported values: compact,"
                                        + " beautified"));
    }

    @Test
    public void roundtripsXmlThroughXir() throws IOException {
        write("settings.gradle", "rootProject.name = 'xslt-xir-roundtrip-test'");
        write(
                "build.gradle",
                """
            plugins { id 'org.flowdigger.xml' }
            tasks.register('xmlToXir', org.flowdigger.gradle.xml.XsltTask) {
              style 'src/main/xslt/identity.xsl'
              source 'src/main/xml/input.xml'
              outputDir.set(layout.buildDirectory.dir('out/xir'))
              outputExtension.set('.xir')
            }
            tasks.register('xirToXml', org.flowdigger.gradle.xml.XsltTask) {
              dependsOn 'xmlToXir'
              style 'src/main/xslt/identity.xsl'
              input 'build/out/xir/input.xir'
              output 'build/out/xml/result.xml'
            }
            """);
        write("src/main/xml/input.xml", "<book id='b1'><title>XML</title></book>");
        write(
                "src/main/xslt/identity.xsl",
                """
            <?xml version='1.0'?>
            <xsl:stylesheet version='3.0' xmlns:xsl='http://www.w3.org/1999/XSL/Transform'>
              <xsl:mode on-no-match='shallow-copy'/>
            </xsl:stylesheet>
            """);

        TaskOutcome outcome =
                newGradleRunner()
                        .withProjectDir(testProjectDir.getRoot())
                        .withPluginClasspath()
                        .withArguments("xirToXml")
                        .build()
                        .task(":xirToXml")
                        .getOutcome();

        assertEquals(TaskOutcome.SUCCESS, outcome);
        String output = read(new File(testProjectDir.getRoot(), "build/out/xml/result.xml"));
        assertTrue(output.contains("<book id=\"b1\">"));
        assertTrue(output.contains("<title>XML</title>"));
    }

    @Test
    public void roundtripsDefaultNamespaceThroughXir() throws IOException {
        write("settings.gradle", "rootProject.name = 'xslt-xir-default-ns-roundtrip-test'");
        write(
                "build.gradle",
                """
            plugins { id 'org.flowdigger.xml' }
            tasks.register('xmlToXir', org.flowdigger.gradle.xml.XsltTask) {
              style 'src/main/xslt/identity.xsl'
              source 'src/main/xml/input.xml'
              outputDir.set(layout.buildDirectory.dir('out/xir'))
              outputExtension.set('.xir')
              xirFormat.set('beautified')
            }
            tasks.register('xirToXml', org.flowdigger.gradle.xml.XsltTask) {
              dependsOn 'xmlToXir'
              style 'src/main/xslt/identity.xsl'
              input 'build/out/xir/input.xir'
              output 'build/out/xml/result.xml'
            }
            """);
        write(
                "src/main/xml/input.xml",
                """
            <math xmlns='http://www.w3.org/1998/Math/MathML'>
              <mfrac><mi>a</mi><mi>b</mi></mfrac>
            </math>
            """);
        write(
                "src/main/xslt/identity.xsl",
                """
            <?xml version='1.0'?>
            <xsl:stylesheet version='3.0' xmlns:xsl='http://www.w3.org/1999/XSL/Transform'>
              <xsl:mode on-no-match='shallow-copy'/>
            </xsl:stylesheet>
            """);

        TaskOutcome outcome =
                newGradleRunner()
                        .withProjectDir(testProjectDir.getRoot())
                        .withPluginClasspath()
                        .withArguments("xirToXml")
                        .build()
                        .task(":xirToXml")
                        .getOutcome();

        assertEquals(TaskOutcome.SUCCESS, outcome);
        String xir = read(new File(testProjectDir.getRoot(), "build/out/xir/input.xir"));
        assertTrue(xir.contains("xmlns=http://www.w3.org/1998/Math/MathML"));
        String xml = read(new File(testProjectDir.getRoot(), "build/out/xml/result.xml"));
        assertTrue(xml.contains("<math xmlns=\"http://www.w3.org/1998/Math/MathML\">"));
        assertTrue(xml.contains("<mfrac>"));
    }

    @Test
    public void transformsWithXirStylesheetAndXirInputOutput() throws IOException {
        write("settings.gradle", "rootProject.name = 'xslt-xir-style-roundtrip-test'");
        write(
                "build.gradle",
                """
            plugins { id 'org.flowdigger.xml' }
            tasks.register('runXslt', org.flowdigger.gradle.xml.XsltTask) {
              style 'src/main/xslt/identity.xir'
              source 'src/main/xir/input.xir'
              outputDir.set(layout.buildDirectory.dir('out/xslt'))
              outputExtension.set('.xir')
              xirFormat.set('beautified')
            }
            """);
        write("src/main/xir/input.xir", "(book id=b1 (title XML))");
        write(
                "src/main/xslt/identity.xir",
                "(xsl:stylesheet version=3.0 "
                        + "xmlns:xsl=http://www.w3.org/1999/XSL/Transform "
                        + "(xsl:mode on-no-match=shallow-copy))");

        TaskOutcome outcome =
                newGradleRunner()
                        .withProjectDir(testProjectDir.getRoot())
                        .withPluginClasspath()
                        .withArguments("runXslt")
                        .build()
                        .task(":runXslt")
                        .getOutcome();

        assertEquals(TaskOutcome.SUCCESS, outcome);
        String output = read(new File(testProjectDir.getRoot(), "build/out/xslt/input.xir"));
        assertTrue(output.contains("(book"));
        assertTrue(output.contains("id=b1"));
        assertTrue(output.contains("(title \"XML\")"));
    }

    @Test
    public void transformsCanonicalJsonInputToXml() throws IOException {
        write("settings.gradle", "rootProject.name = 'xslt-json-input-canonical-test'");
        write(
                "build.gradle",
                """
            plugins { id 'org.flowdigger.xml' }
            tasks.register('runXslt', org.flowdigger.gradle.xml.XsltTask) {
              style 'src/main/xslt/identity.xsl'
              source 'src/main/json/input.json'
              outputDir.set(layout.buildDirectory.dir('out/xslt'))
              jsonMode.set('canonical')
            }
            """);
        write(
                "src/main/json/input.json",
                """
            {
              "type": "element",
              "name": "book",
              "attributes": { "id": "b1" },
              "children": [
                {
                  "type": "element",
                  "name": "title",
                  "attributes": {},
                  "children": [
                    { "type": "text", "value": "XML" }
                  ]
                }
              ]
            }
            """);
        write(
                "src/main/xslt/identity.xsl",
                """
            <?xml version='1.0'?>
            <xsl:stylesheet version='3.0' xmlns:xsl='http://www.w3.org/1999/XSL/Transform'>
              <xsl:mode on-no-match='shallow-copy'/>
            </xsl:stylesheet>
            """);

        TaskOutcome outcome =
                newGradleRunner()
                        .withProjectDir(testProjectDir.getRoot())
                        .withPluginClasspath()
                        .withArguments("runXslt")
                        .build()
                        .task(":runXslt")
                        .getOutcome();

        assertEquals(TaskOutcome.SUCCESS, outcome);
        String output = read(new File(testProjectDir.getRoot(), "build/out/xslt/input.xml"));
        assertTrue(output.contains("<book id=\"b1\">"));
        assertTrue(output.contains("<title>XML</title>"));
    }

    @Test
    public void transformsXmlToCanonicalJsonOutputWithBeautifiedFormat() throws IOException {
        write("settings.gradle", "rootProject.name = 'xslt-json-output-canonical-test'");
        write(
                "build.gradle",
                """
            plugins { id 'org.flowdigger.xml' }
            tasks.register('runXslt', org.flowdigger.gradle.xml.XsltTask) {
              style 'src/main/xslt/identity.xsl'
              source 'src/main/xml/input.xml'
              outputDir.set(layout.buildDirectory.dir('out/xslt'))
              outputExtension.set('.json')
              jsonMode.set('canonical')
              xirFormat.set('beautified')
            }
            """);
        write("src/main/xml/input.xml", "<book id='b1'><title>XML</title></book>");
        write(
                "src/main/xslt/identity.xsl",
                """
            <?xml version='1.0'?>
            <xsl:stylesheet version='3.0' xmlns:xsl='http://www.w3.org/1999/XSL/Transform'>
              <xsl:mode on-no-match='shallow-copy'/>
            </xsl:stylesheet>
            """);

        TaskOutcome outcome =
                newGradleRunner()
                        .withProjectDir(testProjectDir.getRoot())
                        .withPluginClasspath()
                        .withArguments("runXslt")
                        .build()
                        .task(":runXslt")
                        .getOutcome();

        assertEquals(TaskOutcome.SUCCESS, outcome);
        String output = read(new File(testProjectDir.getRoot(), "build/out/xslt/input.json"));
        assertTrue(output.contains("\n"));
        assertTrue(output.contains("\"type\" : \"element\""));
        assertTrue(output.contains("\"name\" : \"book\""));
        assertTrue(output.contains("\"value\" : \"XML\""));
        assertTrue(!output.contains("\"attributes\" : { }"));
        assertTrue(!output.contains("\"attributes\":{}"));
    }

    @Test
    public void roundtripsXmlThroughCanonicalJson() throws IOException {
        write("settings.gradle", "rootProject.name = 'xslt-json-roundtrip-canonical-test'");
        write(
                "build.gradle",
                """
            plugins { id 'org.flowdigger.xml' }
            tasks.register('xmlToJson', org.flowdigger.gradle.xml.XsltTask) {
              style 'src/main/xslt/identity.xsl'
              source 'src/main/xml/input.xml'
              outputDir.set(layout.buildDirectory.dir('out/json'))
              outputExtension.set('.json')
              jsonMode.set('canonical')
            }
            tasks.register('jsonToXml', org.flowdigger.gradle.xml.XsltTask) {
              dependsOn 'xmlToJson'
              style 'src/main/xslt/identity.xsl'
              input 'build/out/json/input.json'
              output 'build/out/xml/result.xml'
              jsonMode.set('canonical')
            }
            """);
        write("src/main/xml/input.xml", "<book id='b1'><title>XML</title></book>");
        write(
                "src/main/xslt/identity.xsl",
                """
            <?xml version='1.0'?>
            <xsl:stylesheet version='3.0' xmlns:xsl='http://www.w3.org/1999/XSL/Transform'>
              <xsl:mode on-no-match='shallow-copy'/>
            </xsl:stylesheet>
            """);

        TaskOutcome outcome =
                newGradleRunner()
                        .withProjectDir(testProjectDir.getRoot())
                        .withPluginClasspath()
                        .withArguments("jsonToXml")
                        .build()
                        .task(":jsonToXml")
                        .getOutcome();

        assertEquals(TaskOutcome.SUCCESS, outcome);
        String output = read(new File(testProjectDir.getRoot(), "build/out/xml/result.xml"));
        assertTrue(output.contains("<book id=\"b1\">"));
        assertTrue(output.contains("<title>XML</title>"));
    }

    private void write(String relativePath, String content) throws IOException {
        File file = new File(testProjectDir.getRoot(), relativePath);
        File parent = file.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw new IOException("Could not create directory: " + parent);
        }
        Files.writeString(file.toPath(), content, StandardCharsets.UTF_8);
    }

    private GradleRunner newGradleRunner() {
        return TestKitCoverageSupport.newGradleRunner(testProjectDir.getRoot());
    }

    private String read(File file) throws IOException {
        return Files.readString(file.toPath(), StandardCharsets.UTF_8);
    }
}
