package com.s3g.trkr;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.StringReader;
import java.math.BigDecimal;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.helpers.DefaultHandler;

/** Import and export the working pattern's tables as a small SpreadsheetML workbook. */
final class TableWorkbook {
    static final String NAME = "Tables.xlsx";
    static final String MIME = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    private static final String MAIN = "http://schemas.openxmlformats.org/spreadsheetml/2006/main";
    private static final String REL = "http://schemas.openxmlformats.org/officeDocument/2006/relationships";
    private static final String PACKAGE_REL = "http://schemas.openxmlformats.org/package/2006/relationships";
    private static final String PREFIX = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>";
    private static final String SHEET_TYPE = "application/vnd.openxmlformats-officedocument.spreadsheetml.";
    private static final int MAX_PART = 1024 * 1024, MAX_WORKBOOK = 16 * 1024 * 1024;

    private enum Table {
        RHYTHM("Rhythm", 1), PITCH("Pitch", 127), VELOCITY("Velocity", 127), PROBABILITY("Probability", 100),
        FX("Repeats", Pattern.FX.length - 1),
        SLICE_A("Slice A", 128), SLICE_B("Slice B", 128), SLICE_X("Slice X", 128), SLICE_Y("Slice Y", 128);

        final String name;
        final int max;

        Table(String name, int max) { this.name = name; this.max = max; }

        private int head() { return ordinal() - SLICE_A.ordinal(); }

        void put(Pattern pattern, int address, int value) {
            switch (this) {
                case RHYTHM: pattern.setGate(address, value != 0); break;
                case PITCH: case VELOCITY: case PROBABILITY: case FX:
                    pattern.set(ordinal() - PITCH.ordinal(), address, value);
                    break;
                default:
                    if (value == 0) pattern.setBlank(head(), address, true);
                    else pattern.setSlice(head(), address, value - 1);
            }
        }

        Object get(Pattern pattern, int address) {
            switch (this) {
                case RHYTHM: return pattern.gate(address) ? "X" : "---";
                case PITCH: case VELOCITY: case PROBABILITY:
                    return pattern.value(ordinal() - PITCH.ordinal(), address);
                case FX: return Pattern.FX[pattern.value(3, address)];
                default: return pattern.blank(head(), address) ? "---" : pattern.slice(head(), address) + 1;
            }
        }

        int parse(String text) {
            String token = text.toUpperCase(Locale.ROOT);
            if (this == RHYTHM) {
                if (token.equals("X") || token.equals("TRUE")) return 1;
                if (rest(token) || token.equals("FALSE")) return 0;
            } else if (this == FX) {
                if (rest(token)) return 0;
                for (int i = 1; i < Pattern.FX.length; ++i) if (Pattern.FX[i].equals(token)) return i;
            }
            boolean slice = head() >= 0;
            if (slice && rest(token)) return 0;
            int number = integer(slice && token.startsWith("S") ? token.substring(1) : token);
            if (number < (slice ? 1 : 0) || number > max) throw new NumberFormatException();
            return number;
        }

        private static boolean rest(String token) {
            return token.equals("---") || token.equals("-") || token.equals("—");
        }
    }

    private static final Table[] TABLES = Table.values();
    private static final String SETUP = "Setup", GRID_OPTIONS = "8, 10, 12, 14, or 16";

    static final class Edit {
        private final int[][] values = new int[TABLES.length][Pattern.CELLS];
        final int size;
        int count;

        private Edit(int size) {
            this.size = size;
            for (int[] sheet : values) Arrays.fill(sheet, -1);
        }

        void apply(Pattern pattern) {
            pattern.setGridSize(size);
            for (Table table : TABLES) {
                for (int c = 0; c < Pattern.CELLS; ++c) {
                    int value = values[table.ordinal()][c];
                    if (value >= 0) table.put(pattern, c, value);
                }
            }
        }
    }

    static void write(OutputStream output, Pattern pattern) throws IOException {
        if (output == null) throw new IOException("Cannot open workbook destination");
        try (ZipOutputStream zip = new ZipOutputStream(output)) {
            StringBuilder types = new StringBuilder("<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">"
                + "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>"
                + "<Default Extension=\"xml\" ContentType=\"application/xml\"/>"
                + "<Override PartName=\"/xl/workbook.xml\" ContentType=\"" + SHEET_TYPE + "sheet.main+xml\"/>");
            StringBuilder book = new StringBuilder("<workbook xmlns=\"" + MAIN + "\" xmlns:r=\"" + REL + "\"><sheets>");
            StringBuilder rels = new StringBuilder("<Relationships xmlns=\"" + PACKAGE_REL + "\">");
            for (int i = 0; i <= TABLES.length; ++i) {
                int index = i + 1;
                String file = "worksheets/sheet" + index + ".xml";
                boolean setup = i == TABLES.length;
                book.append("<sheet name=\"").append(setup ? SETUP : TABLES[i].name)
                    .append("\" sheetId=\"").append(index).append("\" r:id=\"rId").append(index).append("\"/>");
                rels.append(relationship("rId" + index, "worksheet", file));
                types.append("<Override PartName=\"/xl/").append(file).append("\" ContentType=\"")
                    .append(SHEET_TYPE).append("worksheet+xml\"/>");
                entry(zip, "xl/" + file, setup ? setupSheet(pattern.gridSize()) : dataSheet(TABLES[i], pattern));
            }
            entry(zip, "[Content_Types].xml", types.append("</Types>").toString());
            entry(zip, "_rels/.rels", "<Relationships xmlns=\"" + PACKAGE_REL + "\">"
                + relationship("rId1", "officeDocument", "xl/workbook.xml") + "</Relationships>");
            entry(zip, "xl/workbook.xml", book.append("</sheets></workbook>").toString());
            entry(zip, "xl/_rels/workbook.xml.rels", rels.append("</Relationships>").toString());
        }
    }

    private static String relationship(String id, String type, String target) {
        return "<Relationship Id=\"" + id + "\" Type=\"" + REL + "/" + type + "\" Target=\"" + target + "\"/>";
    }

    private static void entry(ZipOutputStream zip, String path, String xml) throws IOException {
        zip.putNextEntry(new ZipEntry(path));
        zip.write((PREFIX + xml).getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    private static String dataSheet(Table table, Pattern pattern) {
        int size = pattern.gridSize();
        StringBuilder xml = startSheet(size, 9);
        for (int y = 0; y < size; ++y) {
            xml.append("<row r=\"").append(y + 1).append("\">");
            for (int x = 0; x < size; ++x)
                cell(xml, address(x, y), table.get(pattern, y * Pattern.COLS + x));
            xml.append("</row>");
        }
        return xml.append("</sheetData></worksheet>").toString();
    }

    private static String setupSheet(int size) {
        StringBuilder xml = startSheet(1, 92);
        xml.append("<row r=\"1\">");
        cell(xml, "A1", "Grid size");
        cell(xml, "B1", size);
        xml.append("</row>");
        String[] help = {
            "B1 accepts " + GRID_OPTIONS + ". Excel cell addresses match the TRKR grid.",
            "In Rhythm, X plays a hit and --- writes a rest. Pitch and Velocity use 0-127.",
            "Probability uses 0-100. Repeats takes ---, REV, RPT2, RPT3, CUT, B01-B08 or GLT. Slices use 1-128 or --- for a rest.",
            "Blank cells are skipped on import. Enter --- on Rhythm to write a rest.",
            "TRKR keeps paths, kit, timing, locks and table values outside the imported area."
        };
        for (int i = 0; i < help.length; ++i) {
            int row = i + 3;
            xml.append("<row r=\"").append(row).append("\">");
            cell(xml, "A" + row, help[i]);
            xml.append("</row>");
        }
        return xml.append("</sheetData></worksheet>").toString();
    }

    private static StringBuilder startSheet(int columns, int width) {
        return new StringBuilder("<worksheet xmlns=\"").append(MAIN)
            .append("\"><cols><col min=\"1\" max=\"").append(columns)
            .append("\" width=\"").append(width).append("\" customWidth=\"1\"/></cols><sheetData>");
    }

    private static void cell(StringBuilder xml, String address, Object value) {
        xml.append("<c r=\"").append(address).append('"');
        if (value instanceof Integer) xml.append("><v>").append(value).append("</v></c>");
        else xml.append(" t=\"inlineStr\"><is><t>").append(value.toString().replace("&", "&amp;")
            .replace("<", "&lt;").replace(">", "&gt;")).append("</t></is></c>");
    }

    static Edit read(InputStream input, int currentSize) throws IOException {
        Map<String, byte[]> parts = readPackage(input);
        Document root = document(parts, "_rels/.rels");
        String book = null;
        for (Element rel : elements(root, "Relationship")) {
            if (rel.getAttribute("Type").endsWith("/officeDocument")) {
                book = target("", rel);
                break;
            }
        }
        if (book == null) throw new IOException("This file has no spreadsheet workbook");
        int slash = book.lastIndexOf('/') + 1;
        String directory = book.substring(0, slash);
        Document rels = document(parts, directory + "_rels/" + book.substring(slash) + ".rels");
        Map<String, String> sheetTargets = new HashMap<>();
        List<String> shared = new ArrayList<>();
        for (Element rel : elements(rels, "Relationship")) {
            String type = rel.getAttribute("Type");
            if (type.endsWith("/worksheet")) sheetTargets.put(rel.getAttribute("Id"), target(book, rel));
            else if (type.endsWith("/sharedStrings")) {
                for (Element item : elements(document(parts, target(book, rel)), "si")) shared.add(textRuns(item));
            }
        }

        Map<String, String> sheets = new HashMap<>();
        for (Element sheet : elements(document(parts, book), "sheet")) {
            String name = sheet.getAttribute("name").trim().toLowerCase(Locale.ROOT);
            String id = sheet.getAttributeNS(REL, "id");
            if (id.isEmpty()) id = sheet.getAttributeNS("http://purl.oclc.org/ooxml/officeDocument/relationships", "id");
            String path = sheetTargets.get(id);
            if (path != null && sheets.put(name, path) != null) throw new IOException("Duplicate sheet " + name);
        }
        String setup = sheets.get(SETUP.toLowerCase(Locale.ROOT));
        int size = currentSize;
        if (setup != null) {
            String value = readCells(parts, setup, shared, SETUP, 1)[1];
            if (value != null && !value.isEmpty()) {
                try { size = integer(value); }
                catch (NumberFormatException | ArithmeticException invalid) { size = 0; }
                if (!Pattern.supportsGridSize(size)) throw new IOException("Setup!B1 must be " + GRID_OPTIONS);
            }
        }
        Edit edit = new Edit(size);
        for (Table table : TABLES) {
            String label = table.name;
            String path = sheets.get(label.toLowerCase(Locale.ROOT));
            if (path == null && table == Table.PROBABILITY) {
                path = sheets.get("chance");
                if (path != null) label = "Chance";
            } else if (path == null && table == Table.FX) {
                path = sheets.get("fx");
                if (path != null) label = "FX";
            }
            if (path == null) continue;
            String[] values = readCells(parts, path, shared, label, -1);
            for (int c = 0; c < values.length; ++c) {
                String value = values[c];
                if (value == null || value.isEmpty()) continue;
                int x = c % Pattern.COLS, y = c / Pattern.COLS;
                String address = label + "!" + address(x, y);
                if (x >= size || y >= size) throw new IOException(address + " is outside the " + size + " × " + size + " grid");
                try { edit.values[table.ordinal()][c] = table.parse(value); }
                catch (NumberFormatException | ArithmeticException invalid) { throw new IOException(address + " has an invalid value"); }
                ++edit.count;
            }
        }
        if (edit.count == 0) throw new IOException("No TRKR table values found. Start with an exported Tables.xlsx");
        return edit;
    }

    private static Map<String, byte[]> readPackage(InputStream input) throws IOException {
        if (input == null) throw new IOException("Cannot open workbook");
        Map<String, byte[]> parts = new HashMap<>();
        try (ZipInputStream zip = new ZipInputStream(input)) {
            byte[] buffer = new byte[8192];
            int total = 0, entries = 0;
            for (ZipEntry entry; (entry = zip.getNextEntry()) != null;) {
                if (++entries > 256) throw new IOException("Workbook has too many parts");
                String path = entry.getName();
                boolean xml = path.endsWith(".xml") || path.endsWith(".rels");
                ByteArrayOutputStream content = xml ? new ByteArrayOutputStream() : null;
                for (int n; (n = zip.read(buffer)) != -1;) {
                    total += n;
                    if (total > MAX_WORKBOOK || (xml && content.size() + n > MAX_PART))
                        throw new IOException("Workbook is too large");
                    if (xml) content.write(buffer, 0, n);
                }
                if (xml && parts.put(path, content.toByteArray()) != null) throw new IOException("Duplicate workbook part");
            }
        }
        return parts;
    }

    private static Document document(Map<String, byte[]> parts, String path) throws IOException {
        byte[] bytes = parts.get(path);
        if (bytes == null) throw new IOException("Missing workbook part " + path);
        boolean utf16 = bytes.length >= 2 && ((bytes[0] == (byte) 0xff && bytes[1] == (byte) 0xfe)
            || (bytes[0] == (byte) 0xfe && bytes[1] == (byte) 0xff));
        String xml = new String(bytes, utf16 ? StandardCharsets.UTF_16 : StandardCharsets.UTF_8);
        if (xml.startsWith("\ufeff")) xml = xml.substring(1);
        if (xml.contains("<!DOCTYPE")) throw new IOException("Workbook contains a document type");
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            DocumentBuilder parser = factory.newDocumentBuilder();
            parser.setErrorHandler(new DefaultHandler());
            parser.setEntityResolver((publicId, systemId) -> { throw new SAXException("External XML reference"); });
            return parser.parse(new InputSource(new StringReader(xml)));
        } catch (SAXException | ParserConfigurationException invalid) {
            throw new IOException("Invalid workbook XML in " + path, invalid);
        }
    }

    private static String target(String parent, Element rel) throws IOException {
        String path;
        try {
            URI uri = URI.create("/" + parent).resolve(rel.getAttribute("Target")).normalize();
            if (uri.isAbsolute() || uri.getAuthority() != null || rel.getAttribute("TargetMode").equals("External"))
                throw new IllegalArgumentException();
            path = uri.getPath();
        } catch (IllegalArgumentException invalid) { throw new IOException("Invalid workbook link"); }
        if (path == null || !path.startsWith("/") || path.startsWith("/../") || path.length() < 2)
            throw new IOException("Invalid workbook part");
        return path.substring(1);
    }

    private static List<Element> elements(Document doc, String name) {
        NodeList nodes = doc.getElementsByTagNameNS("*", name);
        List<Element> result = new ArrayList<>(nodes.getLength());
        for (int i = 0; i < nodes.getLength(); ++i) result.add((Element) nodes.item(i));
        return result;
    }

    private static Element child(Element parent, String name) {
        if (parent == null) return null;
        for (Node node = parent.getFirstChild(); node != null; node = node.getNextSibling())
            if (name.equals(node.getLocalName()) && node instanceof Element) return (Element) node;
        return null;
    }

    private static String textRuns(Element rich) {
        if (rich == null) return "";
        StringBuilder result = new StringBuilder();
        for (Node node = rich.getFirstChild(); node != null; node = node.getNextSibling()) {
            if ("t".equals(node.getLocalName())) result.append(node.getTextContent());
            else if ("r".equals(node.getLocalName()) && node instanceof Element) {
                Element text = child((Element) node, "t");
                if (text != null) result.append(text.getTextContent());
            }
        }
        return result.toString();
    }

    private static String[] readCells(Map<String, byte[]> parts, String path, List<String> shared,
                                      String sheet, int only) throws IOException {
        String[] values = new String[Pattern.CELLS];
        for (Element cell : elements(document(parts, path), "c")) {
            String address = cell.getAttribute("r").toUpperCase(Locale.ROOT);
            int c = index(address);
            if (c < 0 || (only >= 0 && c != only)) continue;
            if (values[c] != null) throw new IOException("Duplicate " + sheet + "!" + address);
            try { values[c] = cellText(cell, shared).trim(); }
            catch (IOException invalid) { throw new IOException(sheet + "!" + address + ": " + invalid.getMessage()); }
        }
        return values;
    }

    private static String cellText(Element cell, List<String> shared) throws IOException {
        String type = cell.getAttribute("t");
        if (type.equals("inlineStr")) return textRuns(child(cell, "is"));
        if (type.equals("e")) throw new IOException("Spreadsheet cell contains an error");
        Element entry = child(cell, "v");
        String value = entry == null ? "" : entry.getTextContent();
        if (value.trim().isEmpty() && child(cell, "f") != null && !type.equals("str"))
            throw new IOException("Save calculated formula results before importing");
        if (!type.equals("s")) return value;
        try { return shared.get(Integer.parseInt(value.trim())); }
        catch (IndexOutOfBoundsException | NumberFormatException invalid) { throw new IOException("Invalid shared string"); }
    }

    private static int index(String address) {
        if (!address.matches("[A-P](?:[1-9]|1[0-6])")) return -1;
        return (Integer.parseInt(address.substring(1)) - 1) * Pattern.COLS + address.charAt(0) - 'A';
    }

    private static String address(int x, int y) { return "" + (char) ('A' + x) + (y + 1); }

    private static int integer(String text) {
        if (text.length() > 32) throw new NumberFormatException();
        return new BigDecimal(text).intValueExact();
    }

    private TableWorkbook() {}
}
