/* (C)2026 */
package org.flowdigger.gradle.xml.xir;

import java.io.StringReader;
import java.io.StringWriter;
import org.flowdigger.xir.XirParser;
import org.flowdigger.xir.XirSerializer;
import org.junit.Assert;
import org.junit.Test;
import org.xml.sax.SAXException;

public class XirSerializerCoverageTest {

    @Test
    public void serializesXir1DocumentWithNamespacesCommentsAndPi() throws Exception {
        String input =
                "(m:book xmlns:m=urn:math id=b1 (!legacy-comment)"
                        + " (?xml-stylesheet type=text/xsl href=style.xsl) (m:title XML))";

        StringWriter writer = new StringWriter();
        XirSerializer serializer = new XirSerializer(writer, XirSerializer.OutputFormat.BEAUTIFIED);

        new XirParser().parse(new StringReader(input), serializer, serializer);
        String output = writer.toString();

        Assert.assertTrue(output, output.contains("xmlns:m=urn:math"));
        Assert.assertTrue(output, output.contains("id=b1"));
        Assert.assertTrue(output, output.contains("(!legacy-comment)"));
        Assert.assertTrue(
                output, output.contains("(?xml-stylesheet type=text/xsl href=style.xsl)"));
        Assert.assertTrue(output, output.contains("(m:title \"XML\")"));
    }

    @Test
    public void rejectsDocumentWithoutOneElement() throws Exception {
        StringWriter writer = new StringWriter();
        XirSerializer serializer = new XirSerializer(writer);

        serializer.startDocument();
        SAXException error = Assert.assertThrows(SAXException.class, serializer::endDocument);
        Assert.assertTrue(error.getMessage().contains("XIR event failed"));
        Assert.assertTrue(error.getCause().getMessage().contains("exactly one element"));
    }

    @Test
    public void preservesRawProcessingInstructionData() throws Exception {
        StringWriter writer = new StringWriter();
        XirSerializer serializer = new XirSerializer(writer);

        serializer.startDocument();
        serializer.startElement("", "root", "root", new org.xml.sax.helpers.AttributesImpl());
        serializer.processingInstruction("target", "raw-data without-equals");
        serializer.endElement("", "root", "root");
        serializer.endDocument();

        Assert.assertTrue(
                writer.toString(), writer.toString().contains("(?target raw-data without-equals)"));
    }
}
