package com.paylink.integration.aquaco;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Document;
import org.w3c.dom.NodeList;

/** Builds and safely parses the SOAP 1.1 messages described in docs/billers/aquaco.md. */
final class AquaCoSoapSupport {

    private static final String SOAP_NS = "http://schemas.xmlsoap.org/soap/envelope/";
    private static final String TNS = "http://aquaco.eg/billing/v1";

    private AquaCoSoapSupport() {}

    static String request(String operation, String... fields) {
        StringBuilder xml =
                new StringBuilder(
                        "<soapenv:Envelope xmlns:soapenv=\""
                                + SOAP_NS
                                + "\" xmlns:tns=\""
                                + TNS
                                + "\"><soapenv:Header/><soapenv:Body><tns:");
        xml.append(operation).append("Request>");
        for (int i = 0; i < fields.length; i += 2) {
            xml.append("<tns:").append(fields[i]).append(">");
            xml.append(escape(fields[i + 1]));
            xml.append("</tns:").append(fields[i]).append(">");
        }
        xml.append("</tns:").append(operation).append("Request></soapenv:Body></soapenv:Envelope>");
        return xml.toString();
    }

    static Document parse(String xml) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            return factory.newDocumentBuilder()
                    .parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception exception) {
            throw new IllegalArgumentException("Invalid AquaCo SOAP response", exception);
        }
    }

    static String value(Document document, String localName) {
        NodeList nodes = document.getElementsByTagNameNS("*", localName);
        if (nodes.getLength() == 0) return null;
        return nodes.item(0).getTextContent().trim();
    }

    static boolean hasFault(Document document) {
        NodeList nodes = document.getElementsByTagNameNS(SOAP_NS, "Fault");
        return nodes.getLength() > 0;
    }

    private static String escape(String value) {
        return value.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&apos;");
    }
}
