package com.simplify.service.attendance;

import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Reads district campus-attendance workbooks: <strong>header on Excel row 6</strong> (1-based),
 * first data row is row 7. Each worksheet is one campus; the sheet name is treated as {@code campusCode}.
 */
@Component
public class CampusAttendanceExcelParser {

    /** 1-based row 6 → 0-based index 5 */
    private static final int HEADER_ROW_INDEX = 5;
    /** 1-based row 7 → 0-based index 6 */
    private static final int FIRST_DATA_ROW_INDEX = 6;

    public List<ParsedCampusSheet> parseWorkbook(InputStream inputStream) throws IOException {
        List<ParsedCampusSheet> out = new ArrayList<>();
        try (Workbook workbook = new XSSFWorkbook(inputStream)) {
            DataFormatter formatter = new DataFormatter();
            FormulaEvaluator evaluator = workbook.getCreationHelper().createFormulaEvaluator();
            for (int i = 0; i < workbook.getNumberOfSheets(); i++) {
                Sheet sheet = workbook.getSheetAt(i);
                if (sheet == null) {
                    continue;
                }
                String tabName = sheet.getSheetName() != null ? sheet.getSheetName().trim() : "";
                if (tabName.isEmpty()) {
                    continue;
                }
                HeaderColumns cols = resolveHeaderColumns(sheet.getRow(HEADER_ROW_INDEX), formatter, evaluator);
                List<ParsedAttendanceRow> rows = parseDataRows(sheet, cols, formatter, evaluator);
                out.add(new ParsedCampusSheet(tabName, rows));
            }
        }
        return out;
    }

    private static HeaderColumns resolveHeaderColumns(Row headerRow, DataFormatter formatter, FormulaEvaluator evaluator) {
        if (headerRow == null) {
            return HeaderColumns.empty();
        }
        Integer dateCol = null;
        Integer dayOfWeekCol = null;
        Integer adaCol = null;
        Integer enrollmentCol = null;
        Integer absentCountCol = null;

        short last = headerRow.getLastCellNum();
        for (int c = 0; c < last; c++) {
            String raw = cellString(headerRow.getCell(c), formatter, evaluator);
            String n = normalizeHeader(raw);
            if (n.isEmpty()) {
                continue;
            }
            if (dateCol == null && isAttendanceDateHeader(n)) {
                dateCol = c;
                continue;
            }
            if (dayOfWeekCol == null && isDayOfWeekHeader(n)) {
                dayOfWeekCol = c;
                continue;
            }
            if (adaCol == null && isAdaHeader(n)) {
                adaCol = c;
                continue;
            }
            if (enrollmentCol == null && n.contains("enrollment")) {
                enrollmentCol = c;
                continue;
            }
            if (absentCountCol == null && isAbsentCountHeader(n)) {
                absentCountCol = c;
            }
        }
        return new HeaderColumns(dateCol, dayOfWeekCol, adaCol, enrollmentCol, absentCountCol);
    }

    private static boolean isAttendanceDateHeader(String n) {
        if (n.contains("update") || n.contains("modified")) {
            return false;
        }
        return n.contains("attendance date")
                || n.equals("date")
                || (n.contains("date") && n.contains("month"));
    }

    private static boolean isDayOfWeekHeader(String n) {
        return n.contains("day of week") || n.equals("dow") || n.equals("weekday")
                || (n.contains("day") && n.contains("week") && !n.contains("date"));
    }

    private static boolean isAdaHeader(String n) {
        return n.contains("campus ada") || n.contains("ada %") || (n.contains("ada") && !n.contains("goal"));
    }

    private static boolean isAbsentCountHeader(String n) {
        if (n.contains("no.") && n.contains("student") && n.contains("absent")) {
            return false;
        }
        return n.contains("# students absent")
                || n.contains("# student absent")
                || (n.contains("students absent") && !n.contains("no."))
                || n.equals("# absent")
                || (n.contains("count") && n.contains("absent") && !n.contains("goal"));
    }

    private static String normalizeHeader(String raw) {
        if (raw == null) {
            return "";
        }
        return raw.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    }

    private List<ParsedAttendanceRow> parseDataRows(Sheet sheet, HeaderColumns cols, DataFormatter formatter, FormulaEvaluator evaluator) {
        List<ParsedAttendanceRow> rows = new ArrayList<>();
        if (cols.dateCol() == null) {
            return rows;
        }
        int lastRow = sheet.getLastRowNum();
        for (int r = FIRST_DATA_ROW_INDEX; r <= lastRow; r++) {
            Row row = sheet.getRow(r);
            if (row == null) {
                continue;
            }
            LocalDate date = readDate(row.getCell(cols.dateCol()), formatter, evaluator);
            if (date == null) {
                continue;
            }
            String dow = cols.dayOfWeekCol() != null ? trimToNull(cellString(row.getCell(cols.dayOfWeekCol()), formatter, evaluator)) : null;
            BigDecimal ada = cols.adaCol() != null ? readAdaCell(row.getCell(cols.adaCol()), formatter, evaluator) : null;
            Integer enrollment = cols.enrollmentCol() != null ? readInteger(row.getCell(cols.enrollmentCol()), formatter, evaluator) : null;
            Integer absent = cols.absentCountCol() != null ? readInteger(row.getCell(cols.absentCountCol()), formatter, evaluator) : null;
            rows.add(new ParsedAttendanceRow(date, dow, ada, enrollment, absent));
        }
        return rows;
    }

    private static String cellString(Cell cell, DataFormatter formatter, FormulaEvaluator evaluator) {
        if (cell == null) {
            return "";
        }
        if (cell.getCellType() == CellType.FORMULA) {
            return formatter.formatCellValue(cell, evaluator).trim();
        }
        return formatter.formatCellValue(cell).trim();
    }

    private static CellType effectiveType(Cell cell) {
        if (cell.getCellType() == CellType.FORMULA) {
            return cell.getCachedFormulaResultType();
        }
        return cell.getCellType();
    }

    private static LocalDate readDate(Cell cell, DataFormatter formatter, FormulaEvaluator evaluator) {
        if (cell == null || effectiveType(cell) == CellType.BLANK) {
            return null;
        }
        if (effectiveType(cell) == CellType.NUMERIC && DateUtil.isCellDateFormatted(cell)) {
            return cell.getDateCellValue().toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
        }
        String s = cellString(cell, formatter, evaluator);
        if (s.isEmpty()) {
            return null;
        }
        if (effectiveType(cell) == CellType.NUMERIC) {
            double n = cell.getNumericCellValue();
            if (n > 20000 && n < 60000) {
                return DateUtil.getJavaDate(n).toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
            }
        }
        List<String> patterns = List.of(
                "M/d/yyyy", "MM/dd/yyyy", "yyyy-MM-dd", "M/d/yy", "d/M/yyyy", "dd/MM/yyyy"
        );
        for (String p : patterns) {
            try {
                java.time.format.DateTimeFormatter f = java.time.format.DateTimeFormatter.ofPattern(p, Locale.US);
                return LocalDate.parse(s, f);
            } catch (Exception ignored) {
            }
        }
        return null;
    }

    /**
     * Campus ADA is stored like {@code 92.80}. Excel may store {@code 0.928} as fraction or {@code 92.8} as value.
     */
    private static BigDecimal readAdaCell(Cell cell, DataFormatter formatter, FormulaEvaluator evaluator) {
        if (cell == null || effectiveType(cell) == CellType.BLANK) {
            return null;
        }
        if (effectiveType(cell) == CellType.NUMERIC) {
            double d = cell.getNumericCellValue();
            if (!Double.isNaN(d) && d >= 0 && d <= 1.0000001d) {
                return BigDecimal.valueOf(d * 100).setScale(2, RoundingMode.HALF_UP);
            }
            return BigDecimal.valueOf(d).setScale(2, RoundingMode.HALF_UP);
        }
        String s = cellString(cell, formatter, evaluator).replace(",", "").trim();
        if (s.isEmpty()) {
            return null;
        }
        boolean percent = s.contains("%");
        s = s.replace("%", "").trim();
        try {
            BigDecimal v = new BigDecimal(s);
            if (percent && v.abs().compareTo(BigDecimal.valueOf(1.5)) <= 0) {
                v = v.multiply(BigDecimal.valueOf(100));
            }
            return v.setScale(2, RoundingMode.HALF_UP);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Integer readInteger(Cell cell, DataFormatter formatter, FormulaEvaluator evaluator) {
        if (cell == null || effectiveType(cell) == CellType.BLANK) {
            return null;
        }
        if (effectiveType(cell) == CellType.NUMERIC) {
            return (int) Math.round(cell.getNumericCellValue());
        }
        String s = cellString(cell, formatter, evaluator).replace(",", "").trim();
        if (s.isEmpty()) {
            return null;
        }
        try {
            return (int) Math.round(Double.parseDouble(s));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String trimToNull(String s) {
        if (s == null || s.isBlank()) {
            return null;
        }
        String t = s.trim();
        return t.length() > 20 ? t.substring(0, 20) : t;
    }

    public record ParsedCampusSheet(String sheetTabName, List<ParsedAttendanceRow> rows) {}

    public record ParsedAttendanceRow(
            LocalDate attendanceDate,
            String dayOfWeek,
            BigDecimal campusAda,
            Integer enrollment,
            Integer absentCount
    ) {}

    private record HeaderColumns(
            Integer dateCol,
            Integer dayOfWeekCol,
            Integer adaCol,
            Integer enrollmentCol,
            Integer absentCountCol
    ) {
        static HeaderColumns empty() {
            return new HeaderColumns(null, null, null, null, null);
        }
    }
}
