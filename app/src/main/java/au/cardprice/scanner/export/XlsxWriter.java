package au.cardprice.scanner.export;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Writes a small, real Excel (.xlsx) file with no extra libraries.
 * Line totals and the grand total are Excel formulas, so editing a quantity
 * or price in Excel updates the totals.
 */
public final class XlsxWriter {

    /** One card in the list. Prices are USD; null = no price from that store. */
    public static final class Row {
        public final String name, setCode, setName, rarity;
        public final int qty;
        public final Double tcgPrice, ttPrice;

        public Row(String name, String setCode, String setName, String rarity, int qty,
                   Double tcgPrice, Double ttPrice) {
            this.name = name; this.setCode = setCode; this.setName = setName; this.rarity = rarity;
            this.qty = qty; this.tcgPrice = tcgPrice; this.ttPrice = ttPrice;
        }
    }

    private XlsxWriter() {}

    /**
     * @param useTrollToad true = "Price used" column takes Troll and Toad, false = TCGplayer
     * @param dateText     shown in the sheet's subtitle, e.g. "16 Dec 2026"
     */
    public static void write(OutputStream out, List<Row> rows, boolean useTrollToad, String dateText)
            throws IOException {
        ZipOutputStream zip = new ZipOutputStream(out);
        put(zip, "[Content_Types].xml",
            "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
          + "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">"
          + "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>"
          + "<Default Extension=\"xml\" ContentType=\"application/xml\"/>"
          + "<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>"
          + "<Override PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>"
          + "<Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/>"
          + "</Types>");
        put(zip, "_rels/.rels",
            "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
          + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
          + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/>"
          + "</Relationships>");
        put(zip, "xl/workbook.xml",
            "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
          + "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" "
          + "xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">"
          + "<sheets><sheet name=\"Card list\" sheetId=\"1\" r:id=\"rId1\"/></sheets>"
          + "<calcPr calcId=\"191029\" fullCalcOnLoad=\"1\"/>"
          + "</workbook>");
        put(zip, "xl/_rels/workbook.xml.rels",
            "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
          + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
          + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet1.xml\"/>"
          + "<Relationship Id=\"rId2\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/>"
          + "</Relationships>");
        put(zip, "xl/styles.xml", STYLES);
        put(zip, "xl/worksheets/sheet1.xml", sheet(rows, useTrollToad, dateText));
        zip.finish();
        zip.flush();
    }

    // Style ids (cellXfs order below)
    private static final int S_TITLE = 1, S_MUTED = 2, S_HEAD = 3, S_HEAD_NUM = 4, S_TEXT = 5,
        S_MONEY = 6, S_INT = 7, S_TOTAL_LABEL = 8, S_TOTAL_MONEY = 9, S_TOTAL_INT = 10, S_USED = 11;

    private static final String STYLES =
        "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
      + "<styleSheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">"
      + "<numFmts count=\"1\"><numFmt numFmtId=\"164\" formatCode=\"&quot;$&quot;#,##0.00\"/></numFmts>"
      + "<fonts count=\"4\">"
      +   "<font><sz val=\"11\"/><name val=\"Calibri\"/></font>"
      +   "<font><b/><sz val=\"16\"/><name val=\"Calibri\"/></font>"
      +   "<font><sz val=\"10\"/><color rgb=\"FF666666\"/><name val=\"Calibri\"/></font>"
      +   "<font><b/><sz val=\"11\"/><name val=\"Calibri\"/></font>"
      + "</fonts>"
      + "<fills count=\"4\">"
      +   "<fill><patternFill patternType=\"none\"/></fill>"
      +   "<fill><patternFill patternType=\"gray125\"/></fill>"
      +   "<fill><patternFill patternType=\"solid\"><fgColor rgb=\"FFDDF7EA\"/><bgColor indexed=\"64\"/></patternFill></fill>"
      +   "<fill><patternFill patternType=\"solid\"><fgColor rgb=\"FFF2F2F2\"/><bgColor indexed=\"64\"/></patternFill></fill>"
      + "</fills>"
      + "<borders count=\"2\">"
      +   "<border><left/><right/><top/><bottom/><diagonal/></border>"
      +   "<border><left/><right/><top style=\"thin\"><color rgb=\"FF999999\"/></top><bottom style=\"thin\"><color rgb=\"FF999999\"/></bottom><diagonal/></border>"
      + "</borders>"
      + "<cellStyleXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/></cellStyleXfs>"
      + "<cellXfs count=\"12\">"
      +   "<xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\"/>"                                         // 0 default
      +   "<xf numFmtId=\"0\" fontId=\"1\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyFont=\"1\"/>"                          // 1 title
      +   "<xf numFmtId=\"0\" fontId=\"2\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyFont=\"1\"/>"                          // 2 muted
      +   "<xf numFmtId=\"0\" fontId=\"3\" fillId=\"3\" borderId=\"1\" xfId=\"0\" applyFont=\"1\" applyFill=\"1\" applyBorder=\"1\"/>" // 3 head
      +   "<xf numFmtId=\"0\" fontId=\"3\" fillId=\"3\" borderId=\"1\" xfId=\"0\" applyFont=\"1\" applyFill=\"1\" applyBorder=\"1\" applyAlignment=\"1\"><alignment horizontal=\"right\"/></xf>" // 4 head num
      +   "<xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\"/>"                                         // 5 text
      +   "<xf numFmtId=\"164\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyNumberFormat=\"1\"/>"                 // 6 money
      +   "<xf numFmtId=\"1\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyNumberFormat=\"1\"/>"                   // 7 int
      +   "<xf numFmtId=\"0\" fontId=\"3\" fillId=\"2\" borderId=\"1\" xfId=\"0\" applyFont=\"1\" applyFill=\"1\" applyBorder=\"1\"/>" // 8 total label
      +   "<xf numFmtId=\"164\" fontId=\"3\" fillId=\"2\" borderId=\"1\" xfId=\"0\" applyNumberFormat=\"1\" applyFont=\"1\" applyFill=\"1\" applyBorder=\"1\"/>" // 9 total money
      +   "<xf numFmtId=\"1\" fontId=\"3\" fillId=\"2\" borderId=\"1\" xfId=\"0\" applyNumberFormat=\"1\" applyFont=\"1\" applyFill=\"1\" applyBorder=\"1\"/>"   // 10 total int
      +   "<xf numFmtId=\"164\" fontId=\"3\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyNumberFormat=\"1\" applyFont=\"1\"/>"  // 11 price used (bold)
      + "</cellXfs>"
      + "<cellStyles count=\"1\"><cellStyle name=\"Normal\" xfId=\"0\" builtinId=\"0\"/></cellStyles>"
      + "</styleSheet>";

    private static final String[] HEADERS = {
        "Card", "Set code", "Set", "Rarity", "Qty",
        "TCGplayer (USD)", "Troll and Toad (USD)", "Price used", "Line total"
    };

    private static String sheet(List<Row> rows, boolean useTrollToad, String dateText) {
        StringBuilder sb = new StringBuilder(4096);
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
          .append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">")
          .append("<sheetPr><pageSetUpPr fitToPage=\"1\"/></sheetPr>")
          .append("<sheetViews><sheetView workbookViewId=\"0\"><pane ySplit=\"4\" topLeftCell=\"A5\" activePane=\"bottomLeft\" state=\"frozen\"/></sheetView></sheetViews>")
          .append("<sheetFormatPr defaultRowHeight=\"15\"/>")
          .append("<cols>")
          .append("<col min=\"1\" max=\"1\" width=\"34\" customWidth=\"1\"/>")
          .append("<col min=\"2\" max=\"2\" width=\"13\" customWidth=\"1\"/>")
          .append("<col min=\"3\" max=\"3\" width=\"28\" customWidth=\"1\"/>")
          .append("<col min=\"4\" max=\"4\" width=\"20\" customWidth=\"1\"/>")
          .append("<col min=\"5\" max=\"5\" width=\"6\" customWidth=\"1\"/>")
          .append("<col min=\"6\" max=\"7\" width=\"22\" customWidth=\"1\"/>")
          .append("<col min=\"8\" max=\"9\" width=\"14\" customWidth=\"1\"/>")
          .append("</cols><sheetData>");

        String source = useTrollToad ? "Troll and Toad" : "TCGplayer";
        sb.append("<row r=\"1\" ht=\"22\" customHeight=\"1\">");
        str(sb, "A1", "Yu-Gi-Oh card list", S_TITLE);
        sb.append("</row><row r=\"2\">");
        str(sb, "A2", "Exported " + dateText + ". Total uses " + source
            + " prices (USD). Change a Qty or price and the totals update.", S_MUTED);
        sb.append("</row>");

        sb.append("<row r=\"4\">");
        for (int i = 0; i < HEADERS.length; i++) {
            str(sb, col(i) + "4", HEADERS[i], i >= 4 ? S_HEAD_NUM : S_HEAD);
        }
        sb.append("</row>");

        int r = 5;
        double grand = 0;
        int cards = 0;
        for (Row row : rows) {
            Double used = useTrollToad ? row.ttPrice : row.tcgPrice;
            double line = used == null ? 0 : used * row.qty;
            grand += line;
            cards += row.qty;
            sb.append("<row r=\"").append(r).append("\">");
            str(sb, "A" + r, row.name, S_TEXT);
            str(sb, "B" + r, row.setCode, S_TEXT);
            str(sb, "C" + r, row.setName, S_TEXT);
            str(sb, "D" + r, row.rarity, S_TEXT);
            num(sb, "E" + r, row.qty, S_INT);
            if (row.tcgPrice != null) num(sb, "F" + r, row.tcgPrice, S_MONEY);
            if (row.ttPrice != null) num(sb, "G" + r, row.ttPrice, S_MONEY);
            String src = (useTrollToad ? "G" : "F") + r;
            formula(sb, "H" + r, "IF(" + src + "=\"\",\"\"," + src + ")", used, S_USED);
            formula(sb, "I" + r, "IF(H" + r + "=\"\",0,E" + r + "*H" + r + ")", line, S_MONEY);
            sb.append("</row>");
            r++;
        }
        int last = r - 1;
        int t = r + 1; // one blank row before total
        sb.append("<row r=\"").append(t).append("\">");
        str(sb, "A" + t, "Total (" + source + ")", S_TOTAL_LABEL);
        for (String c : new String[]{"B", "C", "D"}) str(sb, c + t, "", S_TOTAL_LABEL);
        if (rows.isEmpty()) {
            num(sb, "E" + t, 0, S_TOTAL_INT);
            for (String c : new String[]{"F", "G", "H"}) str(sb, c + t, "", S_TOTAL_LABEL);
            num(sb, "I" + t, 0, S_TOTAL_MONEY);
        } else {
            formula(sb, "E" + t, "SUM(E5:E" + last + ")", (double) cards, S_TOTAL_INT);
            for (String c : new String[]{"F", "G", "H"}) str(sb, c + t, "", S_TOTAL_LABEL);
            formula(sb, "I" + t, "SUM(I5:I" + last + ")", grand, S_TOTAL_MONEY);
        }
        sb.append("</row>");
        sb.append("</sheetData>")
          .append("<pageMargins left=\"0.5\" right=\"0.5\" top=\"0.6\" bottom=\"0.6\" header=\"0.3\" footer=\"0.3\"/>")
          .append("<pageSetup orientation=\"landscape\" fitToWidth=\"1\" fitToHeight=\"0\"/>")
          .append("</worksheet>");
        return sb.toString();
    }

    private static String col(int i) { return String.valueOf((char) ('A' + i)); }

    private static void str(StringBuilder sb, String ref, String value, int style) {
        sb.append("<c r=\"").append(ref).append("\" s=\"").append(style).append("\" t=\"inlineStr\"><is><t xml:space=\"preserve\">")
          .append(esc(value == null ? "" : value)).append("</t></is></c>");
    }

    private static void num(StringBuilder sb, String ref, double value, int style) {
        sb.append("<c r=\"").append(ref).append("\" s=\"").append(style).append("\"><v>")
          .append(fmt(value)).append("</v></c>");
    }

    private static void formula(StringBuilder sb, String ref, String f, Double cached, int style) {
        sb.append("<c r=\"").append(ref).append("\" s=\"").append(style).append("\"");
        if (cached == null) {
            sb.append(" t=\"str\"><f>").append(esc(f)).append("</f><v></v></c>");
        } else {
            sb.append("><f>").append(esc(f)).append("</f><v>").append(fmt(cached)).append("</v></c>");
        }
    }

    private static String fmt(double v) {
        if (v == Math.rint(v) && Math.abs(v) < 1e15) return String.valueOf((long) v);
        return String.format(Locale.US, "%.4f", v);
    }

    private static String esc(String s) {
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '&': b.append("&amp;"); break;
                case '<': b.append("&lt;"); break;
                case '>': b.append("&gt;"); break;
                case '"': b.append("&quot;"); break;
                default:
                    if (c < 0x20 && c != '\t' && c != '\n' && c != '\r') break; // invalid in XML
                    b.append(c);
            }
        }
        return b.toString();
    }

    private static void put(ZipOutputStream zip, String name, String text) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(text.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }
}
