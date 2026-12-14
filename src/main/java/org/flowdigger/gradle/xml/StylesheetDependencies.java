/* (C)2026 */
package org.flowdigger.gradle.xml;

import java.io.File;
import java.io.InputStream;
import java.net.URI;
import java.nio.file.Files;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import javax.xml.XMLConstants;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamReader;

/**
 * Resolves local files reached through {@code xsl:include} and {@code xsl:import}.
 */
final class StylesheetDependencies {
    private static final String XSL_NS = "http://www.w3.org/1999/XSL/Transform";

    private StylesheetDependencies() {}

    /**
     * Returns the transitive local include/import closure of a stylesheet, excluding the
     * stylesheet itself. Unreadable or non-XML modules are ignored.
     *
     * @param stylesheet root stylesheet
     * @return dependency files in discovery order
     */
    static Set<File> resolve(File stylesheet) {
        Set<File> seen = new LinkedHashSet<>();
        Deque<File> pending = new ArrayDeque<>();
        File root = canonical(stylesheet);
        seen.add(root);
        pending.add(root);
        while (!pending.isEmpty()) {
            File current = pending.poll();
            for (File dependency : directDependencies(current)) {
                if (seen.add(dependency)) {
                    pending.add(dependency);
                }
            }
        }
        seen.remove(root);
        return seen;
    }

    private static Set<File> directDependencies(File stylesheet) {
        Set<File> result = new LinkedHashSet<>();
        if (!stylesheet.isFile()
                || stylesheet.getName().toLowerCase(Locale.ROOT).endsWith(".xir")) {
            return result;
        }
        XMLInputFactory factory = XMLInputFactory.newFactory();
        factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
        URI base = stylesheet.toURI();
        try (InputStream in = Files.newInputStream(stylesheet.toPath())) {
            XMLStreamReader reader = factory.createXMLStreamReader(in);
            try {
                while (reader.hasNext()) {
                    if (reader.next() != XMLStreamConstants.START_ELEMENT
                            || !XSL_NS.equals(reader.getNamespaceURI())) {
                        continue;
                    }
                    String name = reader.getLocalName();
                    if (!"include".equals(name) && !"import".equals(name)) {
                        continue;
                    }
                    String href = reader.getAttributeValue(XMLConstants.NULL_NS_URI, "href");
                    File file = toLocalFile(base, href);
                    if (file != null) {
                        result.add(file);
                    }
                }
            } finally {
                reader.close();
            }
        } catch (Exception ignored) {
            // Saxon reports malformed stylesheets; dependency discovery is best effort.
        }
        return result;
    }

    private static File toLocalFile(URI base, String href) {
        if (href == null || href.isBlank()) {
            return null;
        }
        try {
            URI resolved = base.resolve(href.trim());
            if (!"file".equalsIgnoreCase(resolved.getScheme())) {
                return null;
            }
            File file = canonical(new File(resolved));
            return file.isFile() ? file : null;
        } catch (Exception e) {
            return null;
        }
    }

    private static File canonical(File file) {
        try {
            return file.getCanonicalFile();
        } catch (Exception e) {
            return file.getAbsoluteFile();
        }
    }
}
