/* (C)2026 */
package org.flowdigger.gradle.xml;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Map;
import javax.xml.transform.Source;
import javax.xml.transform.sax.SAXSource;
import javax.xml.transform.stream.StreamSource;
import net.sf.saxon.s9api.Destination;
import net.sf.saxon.s9api.Processor;
import net.sf.saxon.s9api.QName;
import net.sf.saxon.s9api.SAXDestination;
import net.sf.saxon.s9api.SaxonApiException;
import net.sf.saxon.s9api.Serializer;
import net.sf.saxon.s9api.XdmAtomicValue;
import net.sf.saxon.s9api.XsltCompiler;
import net.sf.saxon.s9api.XsltExecutable;
import net.sf.saxon.s9api.XsltTransformer;
import org.flowdigger.gradle.xml.json.JsonCanonicalSerializer;
import org.flowdigger.gradle.xml.json.JsonCanonicalXmlReader;
import org.flowdigger.gradle.xml.saxon.SaxonXirResolvers;
import org.flowdigger.xir.XirParser;
import org.flowdigger.xir.XirReader;
import org.flowdigger.xir.XirSerializer;
import org.gradle.api.GradleException;
import org.gradle.api.file.ConfigurableFileCollection;
import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.provider.Property;
import org.gradle.api.tasks.Input;
import org.gradle.api.tasks.InputFile;
import org.gradle.api.tasks.InputFiles;
import org.gradle.api.tasks.PathSensitive;
import org.gradle.api.tasks.PathSensitivity;
import org.gradle.work.DisableCachingByDefault;
import org.xml.sax.InputSource;

/**
 * Transforms XML input files using a Saxon XSLT stylesheet.
 *
 * <p>Task behavior (sources, output mapping, parameters, and concurrency) is inherited
 * from {@link AbstractXmlTransformTask}.</p>
 */
@DisableCachingByDefault(
        because = "XSLT transformations depend on external stylesheet and input files")
public abstract class XsltTask extends AbstractXmlTransformTask {

    /**
     * Creates an XSLT transformation task.
     */
    public XsltTask() {
        getXirInputStructuralIndentation().convention(false);
        getStylesheetDependencies()
                .from(
                        getStylesheet()
                                .map(file -> StylesheetDependencies.resolve(file.getAsFile()))
                                .orElse(java.util.Set.of()));
    }

    /**
     * Stylesheet modules reached through {@code xsl:include} and {@code xsl:import}.
     * Resolved automatically from {@link #getStylesheet()}; add further files when the
     * stylesheet reads them by other means.
     *
     * @return stylesheet dependency files
     */
    @InputFiles
    @PathSensitive(PathSensitivity.RELATIVE)
    public abstract ConfigurableFileCollection getStylesheetDependencies();

    @Override
    protected void describeTransformation(Map<String, String> settings) {
        settings.put(
                "xirInputStructuralIndentation",
                String.valueOf(getXirInputStructuralIndentation().get()));
    }

    /**
     * Enables AST-aware parsing of structural indentation in the primary XIR input.
     * Enable only for input produced with XIR structural indentation.
     *
     * @return input structural indentation property, disabled by default
     */
    @Input
    public abstract Property<Boolean> getXirInputStructuralIndentation();

    /**
     * Stylesheet file used to compile the XSLT transformation.
     *
     * @return stylesheet file property
     */
    @InputFile
    @PathSensitive(PathSensitivity.RELATIVE)
    public abstract RegularFileProperty getStylesheet();

    @Override
    protected void transform(File inputFile, File outputFile, Map<String, String> params)
            throws SaxonApiException {
        Processor processor = new Processor(false);
        SaxonXirResolvers.configure(processor);
        XsltCompiler compiler = processor.newXsltCompiler();
        SaxonXirResolvers.configure(compiler);

        XsltExecutable executable = compiler.compile(stylesheetSource());

        if (isXirFile(outputFile)) {
            try {
                if (outputFile.getParentFile() != null) {
                    Files.createDirectories(outputFile.getParentFile().toPath());
                }
                try (java.io.Writer writer =
                        Files.newBufferedWriter(outputFile.toPath(), StandardCharsets.UTF_8)) {
                    XsltTransformer transformer = createTransformer(executable, inputFile, params);
                    Destination destination =
                            new SAXDestination(
                                    new XirSerializer(
                                            writer,
                                            resolveXirOutputFormat(),
                                            XirSerializer.SyntaxMode.CANONICAL,
                                            XirSerializer.AutoTypingMode.STRICT_STRING,
                                            getXirStructuralIndentation().get()));
                    transformer.setDestination(destination);
                    transformer.transform();
                }
            } catch (Exception e) {
                throw new SaxonApiException("Failed to write S-expression output", e);
            }
            return;
        }

        if (shouldAttemptCanonicalJsonOutput(outputFile)) {
            boolean strict = isStrictCanonicalJsonOutput(outputFile);
            try {
                if (outputFile.getParentFile() != null) {
                    Files.createDirectories(outputFile.getParentFile().toPath());
                }
                try (java.io.Writer writer =
                        Files.newBufferedWriter(outputFile.toPath(), StandardCharsets.UTF_8)) {
                    XsltTransformer transformer = createTransformer(executable, inputFile, params);
                    Destination destination =
                            new SAXDestination(
                                    new JsonCanonicalSerializer(writer, resolveXirOutputFormat()));
                    transformer.setDestination(destination);
                    transformer.transform();
                }
                return;
            } catch (Exception e) {
                if (strict) {
                    throw new SaxonApiException("Failed to write canonical JSON output", e);
                }
            }
        }

        XsltTransformer transformer = createTransformer(executable, inputFile, params);
        Serializer serializer = processor.newSerializer(outputFile);
        serializer.setOutputProperty(
                Serializer.Property.METHOD, resolveSerializerMethod(outputFile));
        transformer.setDestination(serializer);
        transformer.transform();
    }

    private XsltTransformer createTransformer(
            XsltExecutable executable, File inputFile, Map<String, String> params) {
        XsltTransformer transformer = executable.load();
        transformer.setSource(sourceFor(inputFile));
        for (Map.Entry<String, String> entry : params.entrySet()) {
            transformer.setParameter(
                    new QName(entry.getKey()), new XdmAtomicValue(entry.getValue()));
        }
        return transformer;
    }

    private Source sourceFor(File inputFile) {
        if (isXirFile(inputFile)) {
            return new SAXSource(
                    new XirReader(
                            XirParser.SyntaxMode.XIR1, getXirInputStructuralIndentation().get()),
                    new InputSource(inputFile.toURI().toString()));
        }
        if (useCanonicalJsonInput(inputFile)) {
            return new SAXSource(
                    new JsonCanonicalXmlReader(), new InputSource(inputFile.toURI().toString()));
        }
        return new StreamSource(inputFile);
    }

    private Source stylesheetSource() {
        File stylesheetFile = getStylesheet().get().getAsFile();
        if (isXirFile(stylesheetFile)) {
            return new SAXSource(
                    new XirReader(), new InputSource(stylesheetFile.toURI().toString()));
        }
        return new StreamSource(stylesheetFile);
    }

    @Override
    protected boolean supportsIncrementalTransforms() {
        return true;
    }

    @Override
    protected long latestDependencyTimestamp(File inputFile) {
        long sourceTimestamp = inputFile.lastModified();
        long stylesheetTimestamp = getStylesheet().get().getAsFile().lastModified();
        for (File dependency : getStylesheetDependencies().getFiles()) {
            stylesheetTimestamp = Math.max(stylesheetTimestamp, dependency.lastModified());
        }
        return Math.max(sourceTimestamp, stylesheetTimestamp);
    }

    /**
     * Sets the XSLT stylesheet in Gradle DSL friendly form.
     *
     * @param path file notation supported by {@code Project.file}
     */
    public void style(Object path) {
        File file = getProject().file(path);
        if (!file.exists()) {
            throw new GradleException("Stylesheet file does not exist: " + file);
        }
        getStylesheet().set(file);
    }
}
