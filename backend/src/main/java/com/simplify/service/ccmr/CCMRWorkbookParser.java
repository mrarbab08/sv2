package com.simplify.service.ccmr;

import com.simplify.dto.ccmr.CCMRSheetRowDto;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.*;

/**
 * CCMR workbook: one worksheet per month; sheet name becomes {@code calendarMonth}.
 * Header row is the first row; data begins on row 2.
 */
@Component
public class CCMRWorkbookParser {

    private static final Map<String, String> HEADER_TO_FIELD = new HashMap<>();

    static {
        mapHeader("localid", "local id", "localid");
        mapHeader("firstname", "first name");
        mapHeader("lastname", "last name");
        mapHeader("dateentered", "date entered 9th", "date entered", "date entered 9");
        mapHeader("academycode", "academy", "academy code");
        mapHeader("credits", "credit", "credits");
        mapHeader("ccmrmet", "ccmr met", "ccmrmet");
        mapHeader("plana", "plan a");
        mapHeader("planb", "plan b");
    }

    private static void mapHeader(String fieldKey, String... headerLabels) {
        for (String label : headerLabels) {
            HEADER_TO_FIELD.put(normalizeHeaderKey(label), fieldKey);
        }
    }

    static String normalizeHeaderKey(String s) {
        if (s == null) {
            return "";
        }
        return s.replace("\u00A0", " ")
                .trim()
                .toLowerCase(Locale.ROOT)
                .replaceAll("\\s+", "");
    }

    public List<ParsedCcmrRow> parseWorkbook(InputStream inputStream) throws IOException {
        List<ParsedCcmrRow> out = new ArrayList<>();
        try (Workbook workbook = new XSSFWorkbook(inputStream)) {
            DataFormatter formatter = new DataFormatter();
            FormulaEvaluator evaluator = workbook.getCreationHelper().createFormulaEvaluator();
            for (int i = 0; i < workbook.getNumberOfSheets(); i++) {
                Sheet sheet = workbook.getSheetAt(i);
                if (sheet == null) {
                    continue;
                }
                String calendarMonth = sheet.getSheetName() != null ? sheet.getSheetName().trim() : "";
                if (calendarMonth.isEmpty()) {
                    continue;
                }
                Iterator<Row> it = sheet.iterator();
                if (!it.hasNext()) {
                    continue;
                }
                Row headerRow = it.next();
                Map<Integer, String> indexToField = buildHeaderMap(headerRow, formatter, evaluator);
                if (indexToField.isEmpty()) {
                    continue;
                }
                int excelRowNum = 2;
                while (it.hasNext()) {
                    Row row = it.next();
                    CCMRSheetRowDto dto = mapRow(row, indexToField, formatter, evaluator);
                    if (dto != null && isRowValid(dto)) {
                        out.add(new ParsedCcmrRow(calendarMonth, excelRowNum, dto));
                    }
                    excelRowNum++;
                }
            }
        }
        return out;
    }

    public record ParsedCcmrRow(String calendarMonth, int sheetRow, CCMRSheetRowDto row) {
    }

    private static Map<Integer, String> buildHeaderMap(Row headerRow, DataFormatter formatter, FormulaEvaluator evaluator) {
        Map<Integer, String> indexToField = new HashMap<>();
        short last = headerRow.getLastCellNum();
        for (int c = 0; c < last; c++) {
            String raw = cellString(headerRow.getCell(c), formatter, evaluator);
            String key = normalizeHeaderKey(raw);
            if (key.isEmpty()) {
                continue;
            }
            String field = HEADER_TO_FIELD.get(key);
            if (field == null) {
                field = key;
            }
            indexToField.put(c, field);
        }
        return indexToField;
    }

    private static CCMRSheetRowDto mapRow(
            Row row,
            Map<Integer, String> indexToField,
            DataFormatter formatter,
            FormulaEvaluator evaluator) {
        CCMRSheetRowDto dto = new CCMRSheetRowDto();
        for (Map.Entry<Integer, String> e : indexToField.entrySet()) {
            String value = cellString(row.getCell(e.getKey()), formatter, evaluator);
            if (value == null || value.isBlank()) {
                continue;
            }
            setValue(dto, e.getValue(), value.trim());
        }
        return dto;
    }

    private static void setValue(CCMRSheetRowDto dto, String field, String value) {
        switch (field) {
            case "localid" -> dto.setLocalId(value);
            case "firstname" -> dto.setFirstName(value);
            case "lastname" -> dto.setLastName(value);
            case "dateentered" -> dto.setDateEntered(parseDate(value));
            case "academycode" -> dto.setAcademyCode(value);
            case "credits" -> dto.setCredits(parseDecimal(value));
            case "ccmrmet" -> dto.setCcmrMet(parseYesNo(value));
            case "plana" -> dto.setPlanA(value);
            case "planb" -> dto.setPlanB(value);
            default -> {
                // ignore unknown columns
            }
        }
    }

    private static boolean isRowValid(CCMRSheetRowDto dto) {
        return dto.getLocalId() != null && !dto.getLocalId().isBlank();
    }

    private static String cellString(Cell cell, DataFormatter formatter, FormulaEvaluator evaluator) {
        if (cell == null) {
            return null;
        }
        if (cell.getCellType() == CellType.FORMULA) {
            return formatter.formatCellValue(cell, evaluator);
        }
        return formatter.formatCellValue(cell);
    }

    private static LocalDate parseDate(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String v = value.trim();
        List<DateTimeFormatter> formatters = List.of(
                DateTimeFormatter.ISO_LOCAL_DATE,
                DateTimeFormatter.ofPattern("M/d/yyyy"),
                DateTimeFormatter.ofPattern("MM/dd/yyyy"),
                DateTimeFormatter.ofPattern("M/d/yy"),
                DateTimeFormatter.ofPattern("MM/dd/yy"));
        for (DateTimeFormatter f : formatters) {
            try {
                return LocalDate.parse(v, f);
            } catch (DateTimeParseException ignored) {
                // try next
            }
        }
        return null;
    }

    private static BigDecimal parseDecimal(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return new BigDecimal(value.trim().replace(",", "")).setScale(2, RoundingMode.HALF_UP);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Boolean parseYesNo(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String v = value.trim().toLowerCase(Locale.ROOT);
        if (v.equals("y") || v.equals("yes") || v.equals("true") || v.equals("1")) {
            return true;
        }
        if (v.equals("n") || v.equals("no") || v.equals("false") || v.equals("0")) {
            return false;
        }
        return null;
    }
}
