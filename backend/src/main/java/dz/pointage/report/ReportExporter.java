package dz.pointage.report;

import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

/** Writes report tables to Excel (Apache POI) and PDF (OpenPDF). */
@Component
public class ReportExporter {

    /** A table: title, column headers, the keys to read in each row map, and the rows. */
    public record Table(String title, List<String> headers, List<String> keys, List<Map<String, Object>> rows) {}

    /** A whole report: title, subtitle lines and tables. */
    public record Report(String title, List<String> subtitle, List<Table> tables) {}

    public byte[] xlsx(Report report) {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            CellStyle header = wb.createCellStyle();
            var bold = wb.createFont();
            bold.setBold(true);
            bold.setColor(IndexedColors.WHITE.getIndex());
            header.setFont(bold);
            header.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
            header.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            CellStyle titleStyle = wb.createCellStyle();
            var titleFont = wb.createFont();
            titleFont.setBold(true);
            titleFont.setFontHeightInPoints((short) 14);
            titleStyle.setFont(titleFont);

            for (Table t : report.tables()) {
                Sheet s = wb.createSheet(safeSheetName(t.title()));
                int r = 0;
                Row tr = s.createRow(r++);
                tr.createCell(0).setCellValue(report.title() + " — " + t.title());
                tr.getCell(0).setCellStyle(titleStyle);
                for (String line : report.subtitle()) s.createRow(r++).createCell(0).setCellValue(line);
                r++;
                Row h = s.createRow(r++);
                for (int c = 0; c < t.headers().size(); c++) {
                    h.createCell(c).setCellValue(t.headers().get(c));
                    h.getCell(c).setCellStyle(header);
                }
                for (Map<String, Object> row : t.rows()) {
                    Row x = s.createRow(r++);
                    for (int c = 0; c < t.keys().size(); c++) {
                        Object v = row.get(t.keys().get(c));
                        if (v instanceof Number n) x.createCell(c).setCellValue(n.doubleValue());
                        else if (v != null) x.createCell(c).setCellValue(v.toString());
                    }
                }
                s.createFreezePane(0, r - t.rows().size());
                for (int c = 0; c < t.headers().size(); c++) {
                    s.setColumnWidth(c, Math.min(60, Math.max(12, t.headers().get(c).length() + 4)) * 256);
                }
            }
            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Excel export failed", e);
        }
    }

    public byte[] pdf(Report report) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document doc = new Document(PageSize.A4.rotate(), 28, 28, 28, 28);
        PdfWriter.getInstance(doc, out);
        doc.open();
        Font h1 = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16, new Color(30, 58, 95));
        Font h2 = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 12, new Color(30, 58, 95));
        Font small = FontFactory.getFont(FontFactory.HELVETICA, 9, Color.DARK_GRAY);
        Font th = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8, Color.WHITE);
        Font td = FontFactory.getFont(FontFactory.HELVETICA, 8, Color.BLACK);
        doc.add(new Paragraph(report.title(), h1));
        for (String line : report.subtitle()) doc.add(new Paragraph(line, small));
        for (Table t : report.tables()) {
            Paragraph title = new Paragraph(t.title(), h2);
            title.setSpacingBefore(14);
            title.setSpacingAfter(6);
            doc.add(title);
            if (t.rows().isEmpty()) {
                doc.add(new Paragraph("No data for this period.", small));
                continue;
            }
            PdfPTable table = new PdfPTable(t.headers().size());
            table.setWidthPercentage(100);
            table.setHeaderRows(1);
            for (String h : t.headers()) {
                PdfPCell c = new PdfPCell(new Phrase(h, th));
                c.setBackgroundColor(new Color(30, 58, 95));
                c.setPadding(4);
                table.addCell(c);
            }
            boolean alt = false;
            for (Map<String, Object> row : t.rows()) {
                for (String k : t.keys()) {
                    Object v = row.get(k);
                    PdfPCell c = new PdfPCell(new Phrase(v == null ? "—" : format(v), td));
                    c.setPadding(3);
                    if (v instanceof Number) c.setHorizontalAlignment(Element.ALIGN_RIGHT);
                    if (alt) c.setBackgroundColor(new Color(243, 246, 250));
                    table.addCell(c);
                }
                alt = !alt;
            }
            doc.add(table);
        }
        doc.close();
        return out.toByteArray();
    }

    private static String format(Object v) {
        if (v instanceof Double d) return d == Math.rint(d) ? String.valueOf(d.longValue()) : String.format("%.1f", d);
        return v.toString();
    }

    private static String safeSheetName(String s) {
        String n = s.replaceAll("[\\\\/?*\\[\\]:]", " ");
        return n.length() > 31 ? n.substring(0, 31) : n;
    }
}
