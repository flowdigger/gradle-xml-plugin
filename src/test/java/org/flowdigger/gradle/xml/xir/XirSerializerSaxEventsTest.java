/* (C)2026 */
package org.flowdigger.gradle.xml.xir;

import java.io.StringWriter;
import org.flowdigger.xir.XirSerializer;
import org.junit.Assert;
import org.junit.Test;
import org.xml.sax.helpers.AttributesImpl;

public class XirSerializerSaxEventsTest {

    @Test
    public void serializesDirectSaxDocumentEventsAsXir1() throws Exception {
        StringWriter writer = new StringWriter();
        XirSerializer serializer = new XirSerializer(writer, XirSerializer.OutputFormat.BEAUTIFIED);

        serializer.startDocument();
        serializer.startPrefixMapping("m", "urn:math");
        AttributesImpl attributes = new AttributesImpl();
        attributes.addAttribute("", "id", "id", "CDATA", "b1");
        serializer.startElement("urn:math", "book", "m:book", attributes);
        serializer.characters("text".toCharArray(), 0, 4);
        serializer.comment("inside".toCharArray(), 0, 6);
        serializer.processingInstruction("p", "k=v");
        serializer.endElement("urn:math", "book", "m:book");
        serializer.endDocument();

        String output = writer.toString();
        Assert.assertTrue(output, output.contains("(m:book"));
        Assert.assertTrue(output, output.contains("xmlns:m=urn:math"));
        Assert.assertTrue(output, output.contains("id=b1"));
        Assert.assertTrue(output, output.contains("text"));
        Assert.assertTrue(output, output.contains("(!inside)"));
        Assert.assertTrue(output, output.contains("(?p k=v)"));
    }

    @Test
    public void rejectsSkippedEntitiesThatCannotBeRepresentedLosslessly() throws Exception {
        StringWriter writer = new StringWriter();
        XirSerializer serializer = new XirSerializer(writer);

        serializer.startDocument();
        org.xml.sax.SAXException error =
                Assert.assertThrows(
                        org.xml.sax.SAXException.class, () -> serializer.skippedEntity("entity"));
        Assert.assertTrue(error.getMessage().contains("Skipped entity"));
    }
}
