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

    /** Store names, in column order. Must match PriceSource order in the app. */
    public static final String[] STORES = {"TCGplayer", "Troll and Toad", "Cardmarket", "Teroy's Cards"};

    /** One card in the list. prices[i] is USD from STORES[i]; null = no price from that store. */
    public static final class Row {
        public final String name, setCode, setName, rarity;
        public final int qty;
        public final Double[] prices;

        public Row(String name, String setCode, String setName, String rarity, int qty, Double[] prices) {
            this.name = name; this.setCode = setCode; this.setName = setName; this.rarity = rarity;
            this.qty = qty; this.prices = prices;
        }
    }

    private XlsxWriter() {}

    /**
     * @param main     index into STORES of the chosen store; if it has no price, the lowest other store is used
     * @param dateText shown in the sheet's subtitle, e.g. "16 Dec 2026"
     */
    public static void write(OutputStream out, List<Row> rows, int main, String dateText)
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
        put(zip, "xl/worksheets/sheet1.xml", sheet(rows, main, dateText));
        zip.finish();
        zip.flush();
    }

    // Style ids (cellXfs order below)
    private static final int S_TITLE = 1, S_MUTED = 2, S_HEAD = 3, S_HEAD_NUM = 4, S_TEXT = 5,
        S_MONEY = 6, S_INT = 7, S_TOTAL_LABEL = 8, S_TOTAL_MONEY = 9, S_TOTAL_INT = 10, S_USED = 11, S_FROM = 12, S_HEAD_FROM = 13;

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
      + "<cellXfs count=\"14\">"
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
      +   "<xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyAlignment=\"1\"><alignment horizontal=\"left\" indent=\"2\"/></xf>" // 12 price from
      +   "<xf numFmtId=\"0\" fontId=\"3\" fillId=\"3\" borderId=\"1\" xfId=\"0\" applyFont=\"1\" applyFill=\"1\" applyBorder=\"1\" applyAlignment=\"1\"><alignment horizontal=\"left\" indent=\"2\"/></xf>" // 13 head price from
      + "</cellXfs>"
      + "<cellStyles count=\"1\"><cellStyle name=\"Normal\" xfId=\"0\" builtinId=\"0\"/></cellStyles>"
      + "</styleSheet>";

    private static String sheet(List<Row> rows, int main, String dateText) {
        String[] headers = {"Card", "Set code", "Set", "Rarity", "Qty",
            STORES[0], STORES[1], STORES[2], STORES[3], "Price used", "Price from", "Line total"};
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
          .append("<col min=\"4\" max=\"4\" width=\"22\" customWidth=\"1\"/>")
          .append("<col min=\"5\" max=\"5\" width=\"6\" customWidth=\"1\"/>")
          .append("<col min=\"6\" max=\"9\" width=\"15\" customWidth=\"1\"/>")
          .append("<col min=\"10\" max=\"10\" width=\"12\" customWidth=\"1\"/>")
          .append("<col min=\"11\" max=\"11\" width=\"15\" customWidth=\"1\"/>")
          .append("<col min=\"12\" max=\"12\" width=\"12\" customWidth=\"1\"/>")
          .append("</cols><sheetData>");

        String source = STORES[main];
        char mainCol = (char) ('F' + main);
        sb.append("<row r=\"1\" ht=\"22\" customHeight=\"1\">");
        str(sb, "A1", "Yu-Gi-Oh card list", S_TITLE);
        sb.append("</row><row r=\"2\">");
        str(sb, "A2", "Exported " + dateText + ". All prices in USD. Uses " + source
            + " prices; if " + source + " has none, the lowest other store is used. "
            + "Change a Qty or price and the totals update.", S_MUTED);
        sb.append("</row>");

        sb.append("<row r=\"4\">");
        for (int i = 0; i < headers.length; i++) {
            str(sb, col(i) + "4", headers[i], i == 10 ? S_HEAD_FROM : (i >= 4 ? S_HEAD_NUM : S_HEAD));
        }
        sb.append("</row>");

        int r = 5;
        double grand = 0;
        for (Row row : rows) {
            // Work out the cached values the same way the formulas do.
            Double used = row.prices[main];
            int from = main;
            if (used == null) {
                for (int i = 0; i < STORES.length; i++) {
                    Double p = row.prices[i];
                    if (p != null && (used == null || p < used)) { used = p; from = i; }
                }
            }
            double line = used == null ? 0 : used * row.qty;
            grand += line;

            sb.append("<row r=\"").append(r).append("\">");
            str(sb, "A" + r, row.name, S_TEXT);
            str(sb, "B" + r, row.setCode, S_TEXT);
            str(sb, "C" + r, row.setName, S_TEXT);
            str(sb, "D" + r, row.rarity, S_TEXT);
            num(sb, "E" + r, row.qty, S_INT);
            for (int i = 0; i < STORES.length; i++) {
                if (row.prices[i] != null) num(sb, (char) ('F' + i) + "" + r, row.prices[i], S_MONEY);
            }
            String m = mainCol + "" + r;
            String range = "F" + r + ":I" + r;
            formula(sb, "J" + r,
                "IF(" + m + "<>\"\"," + m + ",IF(COUNT(" + range + ")=0,\"\",MIN(" + range + ")))",
                used, S_USED);
            formulaText(sb, "K" + r,
                "IF(J" + r + "=\"\",\"\",IF(" + m + "<>\"\",\"" + source.replace("\"", "\"\"") + "\","
                    + "INDEX($F$4:$I$4,MATCH(J" + r + "," + range + ",0))))",
                used == null ? "" : STORES[from], S_FROM);
            formula(sb, "L" + r, "IF(J" + r + "=\"\",0,E" + r + "*J" + r + ")", line, S_MONEY);
            sb.append("</row>");
            r++;
        }
        int last = r - 1;
        int t = r + 1; // one blank row before total
        sb.append("<row r=\"").append(t).append("\">");
        str(sb, "A" + t, "Total", S_TOTAL_LABEL);
        for (char c = 'B'; c <= 'K'; c++) str(sb, c + "" + t, "", S_TOTAL_LABEL);
        if (rows.isEmpty()) {
            num(sb, "L" + t, 0, S_TOTAL_MONEY);
        } else {
            formula(sb, "L" + t, "SUM(L5:L" + last + ")", grand, S_TOTAL_MONEY);
        }
        sb.append("</row>");
        sb.append("</sheetData>")
          .append("<pageMargins left=\"0.4\" right=\"0.4\" top=\"0.6\" bottom=\"0.6\" header=\"0.3\" footer=\"0.3\"/>")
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

    private static void formulaText(StringBuilder sb, String ref, String f, String cached, int style) {
        sb.append("<c r=\"").append(ref).append("\" s=\"").append(style).append("\" t=\"str\"><f>")
          .append(esc(f)).append("</f><v>").append(esc(cached)).append("</v></c>");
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
