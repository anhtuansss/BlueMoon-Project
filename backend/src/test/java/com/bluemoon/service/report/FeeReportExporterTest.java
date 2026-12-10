package com.bluemoon.service.report;

import com.bluemoon.dto.report.FeeReportExportData;
import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class FeeReportExporterTest {

    private final FeeReportExporter exporter = new FeeReportExporter();
    private final LocalDate exportDate = LocalDate.of(2026, 12, 10);
    private final FeeReportExportData data = new FeeReportExportData(List.of(
            new FeeReportExportData.Row("Hộ Nguyễn Văn An", "A-101", "Phí quản lý", "2026-10",
                    new BigDecimal("420000"), "PAID", LocalDateTime.of(2026, 10, 15, 9, 0)),
            new FeeReportExportData.Row("Hộ Trần Thị Bình", "A-102", "Phí dịch vụ", "2026-10",
                    new BigDecimal("1560000"), "OVERDUE", null)),
            new BigDecimal("1980000"), new BigDecimal("420000"), new BigDecimal("1560000"));

    @Test
    void xlsxHasBoldTitleNumericMoneyAndTotals() throws Exception {
        byte[] file = exporter.toXlsx(data, exportDate);
        assertTrue(file.length > 0);

        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(file))) {
            Sheet sheet = wb.getSheetAt(0);
            assertEquals(FeeReportExporter.TITLE, sheet.getRow(0).getCell(0).getStringCellValue());
            assertTrue(wb.getFontAt(sheet.getRow(0).getCell(0).getCellStyle().getFontIndex()).getBold());
            assertEquals("Ngày xuất: 10/12/2026", sheet.getRow(1).getCell(0).getStringCellValue());

            Row first = sheet.getRow(4);
            assertEquals("Hộ Nguyễn Văn An", first.getCell(0).getStringCellValue());
            assertEquals("10/2026", first.getCell(3).getStringCellValue());
            assertEquals(420000, first.getCell(4).getNumericCellValue());
            assertEquals("#,##0", first.getCell(4).getCellStyle().getDataFormatString());
            assertEquals("Quá hạn", sheet.getRow(5).getCell(5).getStringCellValue());

            assertEquals("Tổng phải thu", sheet.getRow(7).getCell(3).getStringCellValue());
            assertEquals(1980000, sheet.getRow(7).getCell(4).getNumericCellValue());
            assertEquals(420000, sheet.getRow(8).getCell(4).getNumericCellValue());
            assertEquals(1560000, sheet.getRow(9).getCell(4).getNumericCellValue());
        }
    }

    @Test
    void pdfIsLandscapeA4WithEmbeddedFontAndReadableVietnamese() throws Exception {
        byte[] file = exporter.toPdf(data, exportDate);
        assertTrue(file.length > 0);

        PdfReader reader = new PdfReader(file);
        try {
            assertTrue(reader.getPageSizeWithRotation(1).getWidth() > reader.getPageSizeWithRotation(1).getHeight());
            String text = new PdfTextExtractor(reader).getTextFromPage(1);
            for (String expected : List.of(FeeReportExporter.TITLE, "Ngày xuất: 10/12/2026", "Hộ Nguyễn Văn An",
                    "Hộ Trần Thị Bình", "Phí quản lý", "Quá hạn", "Đã nộp", "Tổng phải thu", "Còn phải thu",
                    "1.980.000", "1.560.000")) {
                assertTrue(text.contains(expected), () -> "Thiếu \"" + expected + "\" trong PDF: " + text);
            }
        } finally {
            reader.close();
        }
        assertTrue(new String(file, java.nio.charset.StandardCharsets.ISO_8859_1).contains("DejaVuSans"));
    }
}
