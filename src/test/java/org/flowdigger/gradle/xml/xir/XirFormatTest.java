/* (C)2026 */
package org.flowdigger.gradle.xml.xir;

import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.List;
import org.flowdigger.xir.XirException;
import org.flowdigger.xir.XirParser;
import org.flowdigger.xir.XirSerializer;
import org.junit.Assert;
import org.junit.Test;
import org.xml.sax.Attributes;
import org.xml.sax.ext.LexicalHandler;
import org.xml.sax.helpers.DefaultHandler;

public class XirFormatTest {

    @Test
    public void parsesXir1DocumentWithNamespacesCommentsAndPi() throws Exception {
        String input =
                "(m:math xmlns:m=http://www.w3.org/1998/Math/MathML id=b1 version=1.0"
                        + " (!this is a comment)"
                        + " (?xml-stylesheet type=text/xsl href=style.xsl)"
                        + " (m:mfrac (m:mi a) (m:mi b)))";

        RecordingHandler handler = new RecordingHandler();
        new XirParser().parse(new StringReader(input), handler, handler);

        Assert.assertTrue(handler.events.contains("spm:m=http://www.w3.org/1998/Math/MathML"));
        Assert.assertTrue(handler.events.contains("start:m:math:id=b1,version=1.0"));
        Assert.assertTrue(handler.events.contains("comment:this is a comment"));
        Assert.assertTrue(
                handler.events.contains("pi:xml-stylesheet:type=text/xsl href=style.xsl"));
        Assert.assertTrue(handler.events.contains("chars:a"));
        Assert.assertTrue(handler.events.contains("chars:b"));
    }

    @Test
    public void serializesXir1AttributesAndProcessingInstructions() throws Exception {
        String input =
                "(book id=b1 version=1.0 (?xml-stylesheet type=text/xsl href=style.xsl)"
                        + " (title XML))";

        StringWriter writer = new StringWriter();
        XirSerializer serializer = new XirSerializer(writer, XirSerializer.OutputFormat.COMPACT);
        new XirParser().parse(new StringReader(input), serializer, serializer);

        String output = writer.toString();
        Assert.assertTrue(output, output.contains("id=b1"));
        Assert.assertTrue(output, output.contains("version=1.0"));
        Assert.assertTrue(
                output, output.contains("(?xml-stylesheet type=text/xsl href=style.xsl)"));
        Assert.assertTrue(output, output.contains("(title \"XML\")"));
    }

    @Test
    public void rejectsObsoleteAtAttributeSyntax() {
        String input = "(book (@id b1) (title XML))";
        Assert.assertThrows(
                XirException.class,
                () -> new XirParser().parse(new StringReader(input), new DefaultHandler()));
    }

    @Test
    public void parsesMixedTextAndPreservesQuotedWhitespace() throws Exception {
        String input = "(book \"before \" (em important) \" after\")";
        RecordingHandler handler = new RecordingHandler();
        new XirParser().parse(new StringReader(input), handler, handler);

        Assert.assertTrue(handler.events.contains("chars:before "));
        Assert.assertTrue(handler.events.contains("chars:important"));
        Assert.assertTrue(handler.events.contains("chars: after"));
    }

    @Test
    public void rejectsXdmMapAndArrayAtSaxBoundary() {
        for (String input : List.of("(book {key=value})", "(book [one two])")) {
            IOException error =
                    Assert.assertThrows(
                            IOException.class,
                            () ->
                                    new XirParser()
                                            .parse(new StringReader(input), new DefaultHandler()));
            Assert.assertTrue(
                    error.getMessage(),
                    error.getMessage()
                            .contains(
                                    "XIR value cannot be represented losslessly as a SAX"
                                            + " document"));
        }
    }

    private static final class RecordingHandler extends DefaultHandler implements LexicalHandler {
        private final List<String> events = new ArrayList<>();

        @Override
        public void startPrefixMapping(String prefix, String uri) {
            events.add("spm:" + prefix + "=" + uri);
        }

        @Override
        public void endPrefixMapping(String prefix) {
            events.add("epm:" + prefix);
        }

        @Override
        public void startElement(String uri, String local, String qName, Attributes attributes) {
            StringBuilder event = new StringBuilder("start:").append(qName);
            for (int i = 0; i < attributes.getLength(); i++) {
                event.append(i == 0 ? ":" : ",")
                        .append(attributes.getQName(i))
                        .append("=")
                        .append(attributes.getValue(i));
            }
            events.add(event.toString());
        }

        @Override
        public void characters(char[] ch, int start, int length) {
            if (length > 0) {
                events.add("chars:" + new String(ch, start, length));
            }
        }

        @Override
        public void comment(char[] ch, int start, int length) {
            events.add("comment:" + new String(ch, start, length));
        }

        @Override
        public void processingInstruction(String target, String data) {
            events.add("pi:" + target + ":" + data);
        }

        @Override
        public void startDTD(String name, String publicId, String systemId) {}

        @Override
        public void endDTD() {}

        @Override
        public void startEntity(String name) {}

        @Override
        public void endEntity(String name) {}

        @Override
        public void startCDATA() {}

        @Override
        public void endCDATA() {}
    }
}
