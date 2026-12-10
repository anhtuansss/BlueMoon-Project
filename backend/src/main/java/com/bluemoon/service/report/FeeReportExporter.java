package com.bluemoon.service.report;

import com.bluemoon.dto.report.FeeReportExportData;
import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.BaseFont;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Dựng file báo cáo thu phí (F07) dạng Excel và PDF từ {@link FeeReportExportData}. */
@Component
public class FeeReportExporter {

    public static final String TITLE = "BÁO CÁO THỐNG KÊ THU PHÍ";
    private static final List<String> HEADERS =
            List.of("Hộ", "Căn hộ", "Loại phí", "Kỳ", "Số tiền (₫)", "Trạng thái", "Ngày nộp");
    private static final int MONEY_COL = 4;
    // Cùng nhãn với trang Khoản thu ở frontend.
    private static final Map<String, String> STATUS_LABELS = Map.of(
            "PAID", "Đã nộp", "UNPAID", "Chờ nộp", "OVERDUE", "Quá hạn", "CANCELLED", "Hủy bỏ");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    public byte[] toXlsx(FeeReportExportData data, LocalDate exportDate) {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("Báo cáo thu phí");
            org.apache.poi.ss.usermodel.Font bold = wb.createFont();
            bold.setBold(true);
            CellStyle boldStyle = wb.createCellStyle();
            boldStyle.setFont(bold);
            CellStyle moneyStyle = wb.createCellStyle();
            moneyStyle.setDataFormat(wb.createDataFormat().getFormat("#,##0"));
            CellStyle boldMoneyStyle = wb.createCellStyle();
            boldMoneyStyle.cloneStyleFrom(moneyStyle);
            boldMoneyStyle.setFont(bold);

            int r = 0;
            text(sheet.createRow(r++), 0, TITLE, boldStyle);
            text(sheet.createRow(r++), 0, "Ngày xuất: " + exportDate.format(DATE), null);
            r++;
            Row header = sheet.createRow(r++);
            for (int c = 0; c < HEADERS.size(); c++) {
                text(header, c, HEADERS.get(c), boldStyle);
            }
            for (FeeReportExportData.Row row : data.rows()) {
                Row x = sheet.createRow(r++);
                List<String> cells = cells(row);
                for (int c = 0; c < cells.size(); c++) {
                    if (c == MONEY_COL) {
                        money(x, c, row.amountDue(), moneyStyle);
                    } else {
                        text(x, c, cells.get(c), null);
                    }
                }
            }
            r++;
            for (Map.Entry<String, BigDecimal> total : totals(data)) {
                Row x = sheet.createRow(r++);
                text(x, MONEY_COL - 1, total.getKey(), boldStyle);
                money(x, MONEY_COL, total.getValue(), boldMoneyStyle);
            }
            for (int c = 0; c < HEADERS.size(); c++) {
                sheet.autoSizeColumn(c);
            }
            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public byte[] toPdf(FeeReportExportData data, LocalDate exportDate) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document doc = new Document(PageSize.A4.rotate(), 30, 30, 30, 30);
        PdfWriter.getInstance(doc, out);
        doc.open();
        BaseFont regular = font("fonts/DejaVuSans.ttf");
        BaseFont boldFont = font("fonts/DejaVuSans-Bold.ttf");
        Font normal = new Font(regular, 9);
        Font bold = new Font(boldFont, 9);

        Paragraph title = new Paragraph(TITLE, new Font(boldFont, 16));
        title.setAlignment(Element.ALIGN_CENTER);
        doc.add(title);
        Paragraph date = new Paragraph("Ngày xuất: " + exportDate.format(DATE), normal);
        date.setAlignment(Element.ALIGN_CENTER);
        date.setSpacingAfter(12);
        doc.add(date);

        PdfPTable table = new PdfPTable(new float[]{3.2f, 1.2f, 2.4f, 1f, 1.6f, 1.2f, 1.2f});
        table.setWidthPercentage(100);
        table.setHeaderRows(1);
        HEADERS.forEach(h -> table.addCell(cell(h, bold, Element.ALIGN_CENTER)));
        for (FeeReportExportData.Row row : data.rows()) {
            List<String> cells = cells(row);
            for (int c = 0; c < cells.size(); c++) {
                table.addCell(cell(cells.get(c), normal, c == MONEY_COL ? Element.ALIGN_RIGHT : Element.ALIGN_LEFT));
            }
        }
        for (Map.Entry<String, BigDecimal> total : totals(data)) {
            PdfPCell label = cell(total.getKey(), bold, Element.ALIGN_RIGHT);
            label.setColspan(MONEY_COL);
            table.addCell(label);
            table.addCell(cell(formatMoney(total.getValue()), bold, Element.ALIGN_RIGHT));
            PdfPCell rest = cell("", normal, Element.ALIGN_LEFT);
            rest.setColspan(HEADERS.size() - MONEY_COL - 1);
            table.addCell(rest);
        }
        doc.add(table);
        doc.close();
        return out.toByteArray();
    }

    private static List<String> cells(FeeReportExportData.Row row) {
        return List.of(
                nz(row.householdName()),
                nz(row.apartmentNumber()),
                nz(row.feeTypeName()),
                formatPeriod(row.feePeriod()),
                formatMoney(row.amountDue()),
                STATUS_LABELS.getOrDefault(row.status(), nz(row.status())),
                row.paidAt() != null ? row.paidAt().format(DATE) : "");
    }

    private static List<Map.Entry<String, BigDecimal>> totals(FeeReportExportData data) {
        return List.of(
                Map.entry("Tổng phải thu", data.totalDue()),
                Map.entry("Đã thu", data.totalCollected()),
                Map.entry("Còn phải thu", data.outstanding()));
    }

    private static void text(Row row, int col, String value, CellStyle style) {
        Cell cell = row.createCell(col);
        cell.setCellValue(value);
        if (style != null) cell.setCellStyle(style);
    }

    private static void money(Row row, int col, BigDecimal value, CellStyle style) {
        Cell cell = row.createCell(col);
        cell.setCellValue(value != null ? value.doubleValue() : 0);
        cell.setCellStyle(style);
    }

    private static PdfPCell cell(String text, Font font, int align) {
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setHorizontalAlignment(align);
        cell.setPadding(4);
        return cell;
    }

    private static BaseFont font(String path) {
        try (InputStream in = FeeReportExporter.class.getClassLoader().getResourceAsStream(path)) {
            if (in == null) throw new IllegalStateException("Thiếu font " + path);
            return BaseFont.createFont(path, BaseFont.IDENTITY_H, BaseFont.EMBEDDED, true, in.readAllBytes(), null);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** "2026-10" -> "10/2026", giống formatPeriod ở frontend. */
    private static String formatPeriod(String period) {
        if (period == null) return "";
        String[] p = period.split("-");
        return p.length == 2 ? p[1] + "/" + p[0] : period;
    }

    private static String formatMoney(BigDecimal value) {
        return NumberFormat.getIntegerInstance(Locale.forLanguageTag("vi-VN")).format(value != null ? value : BigDecimal.ZERO);
    }

    private static String nz(String s) {
        return s != null ? s : "";
    }
}
