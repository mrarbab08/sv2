package com.simplify.service.growth;

import com.simplify.dto.growth.GrowthSheetRowDto;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Consumer;

/**
 * Parses growth sheet from CSV or Excel (.xlsx). Uses streaming/iterative read
 * where possible to handle 15k+ rows without loading all into memory at once.
 */
@Component
public class GrowthSheetParser {

    private static final Logger log = LoggerFactory.getLogger(GrowthSheetParser.class);
    private static final int BATCH_SIZE = 2_000;

    /** Header name (normalized: trim, lower) -> our field setter key */
    private static final Map<String, String> HEADER_ALIASES = new HashMap<>();

    static {
        // Student (only "Student Name" column with "Last, First" — no separate first/last columns)
        putAliases("local id", "localid", "local_id", "Local ID");
        putAliases("student name", "studentname", "student_name");
        putAliases("grade", "grade code", "gradecode", "grade level", "gradelevel");
        putAliases("subject", "subject code", "subjectcode", "subject area", "subjectarea");
        putAliases("campus id", "campusid", "campus_id", "current campus", "currentcampus");
        // Teacher
        putAliases("teacher id", "teacherid", "instructor id", "instructorid", "instructor_id", "teacher id external", "teacher_id");
        putAliases("instructor", "instructor name", "instructorname", "instructor_name", "current instructor", "currentinstructor", "teacher name", "teachername");  // single column "Last, First" → Teachers table
        // Assessment
        putAliases("staar", "staar score", "staarscore", "staar_score");
        // STAAR Per Level: calculated at runtime, not read from sheet (stored as null on upload)
        putAliases("quarter score", "quarterscore", "quarter_score");
        // Quarter Per Level: calculated at runtime, not read from sheet (null on upload)
        // Demographics
        putAliases("special ed", "specialed", "special_ed", "special ed indicator");
        putAliases("economic disadvantage", "economicdisadvantage");
        putAliases("emergent bilingual", "emergentbilingual");
        putAliases("ethnicity");
        putAliases("test lang", "testlang", "test_lang");
    }

    private static void putAliases(String... keys) {
        String canonical = keys[0].trim().toLowerCase().replace(" ", "");
        for (String k : keys) {
            HEADER_ALIASES.put(k.trim().toLowerCase(), canonical);
        }
    }

    /**
     * Parse input and consume rows in batches. Does not hold all rows in memory.
     */
    public void parse(InputStream inputStream, String fileName, Consumer<List<GrowthSheetRowDto>> batchConsumer) throws IOException {
        if (fileName != null && fileName.toLowerCase().endsWith(".xlsx")) {
            parseExcel(inputStream, batchConsumer);
        } else {
            parseCsv(inputStream, batchConsumer);
        }
    }

    /**
     * Parse entire file into a single list. Use only for smaller files; for 15k+ prefer parse(..., batchConsumer).
     */
    public List<GrowthSheetRowDto> parseAll(InputStream inputStream, String fileName) throws IOException {
        List<GrowthSheetRowDto> all = new ArrayList<>();
        parse(inputStream, fileName, batch -> all.addAll(batch));
        return all;
    }

    private void parseCsv(InputStream inputStream, Consumer<List<GrowthSheetRowDto>> batchConsumer) throws IOException {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(inputStream, StandardCharsets.UTF_8))) {
            String headerLine = reader.readLine();
            if (headerLine == null || headerLine.isBlank()) return;
            List<String> headerNames = parseCsvLine(headerLine);
            if (headerNames.isEmpty()) return;
            Map<Integer, String> indexToField = buildIndexToFieldFromNames(headerNames);
            if (indexToField.isEmpty()) return;
            List<GrowthSheetRowDto> batch = new ArrayList<>(BATCH_SIZE);
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank()) continue;
                List<String> values = parseCsvLine(line);
                GrowthSheetRowDto row = mapCsvValuesToRow(values, indexToField);
                if (row != null && isRowValid(row)) {
                    batch.add(row);
                    if (batch.size() >= BATCH_SIZE) {
                        batchConsumer.accept(batch);
                        batch = new ArrayList<>(BATCH_SIZE);
                    }
                }
            }
            if (!batch.isEmpty()) batchConsumer.accept(batch);
        }
    }

    /** Parse a single CSV line into fields (handles quoted commas). */
    private static List<String> parseCsvLine(String line) {
        List<String> out = new ArrayList<>();
        boolean inQuotes = false;
        StringBuilder field = new StringBuilder();
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"') {
                inQuotes = !inQuotes;
            } else if ((c == ',' && !inQuotes)) {
                out.add(field.toString().trim());
                field.setLength(0);
            } else {
                field.append(c);
            }
        }
        out.add(field.toString().trim());
        return out;
    }

    /** Build column index -> field key from list of header names (as in CSV row). */
    private Map<Integer, String> buildIndexToFieldFromNames(List<String> headerNames) {
        Map<Integer, String> indexToField = new HashMap<>();
        for (int i = 0; i < headerNames.size(); i++) {
            String normalized = trimHeader(headerNames.get(i));
            if (normalized != null) normalized = normalized.toLowerCase();
            String field = normalized == null ? null : HEADER_ALIASES.get(normalized);
            if (field == null && normalized != null) field = normalized.replaceAll("\\s+", "");
            if (field != null) indexToField.put(i, canonicalFieldKey(field));
        }
        return indexToField;
    }

    private GrowthSheetRowDto mapCsvValuesToRow(List<String> values, Map<Integer, String> indexToField) {
        GrowthSheetRowDto dto = new GrowthSheetRowDto();
        for (Map.Entry<Integer, String> e : indexToField.entrySet()) {
            int i = e.getKey();
            if (i >= values.size()) continue;
            String value = values.get(i);
            if (value == null || value.isBlank()) continue;
            setValue(dto, e.getValue(), value.trim());
        }
        return dto;
    }

    private void parseExcel(InputStream inputStream, Consumer<List<GrowthSheetRowDto>> batchConsumer) throws IOException {
        try (Workbook workbook = new XSSFWorkbook(inputStream)) {
            Sheet sheet = workbook.getSheetAt(0);
            Iterator<Row> rowIterator = sheet.iterator();
            if (!rowIterator.hasNext()) return;
            Row headerRow = rowIterator.next();
            Map<Integer, String> indexToField = buildExcelHeaderMap(headerRow);
            log.debug("Excel headers (column index -> field): {}", indexToField);
            List<GrowthSheetRowDto> batch = new ArrayList<>(BATCH_SIZE);
            DataFormatter dataFormatter = new DataFormatter();
            while (rowIterator.hasNext()) {
                Row row = rowIterator.next();
                GrowthSheetRowDto dto = mapExcelRowToDto(row, indexToField, dataFormatter);
                boolean valid = dto != null && isRowValid(dto);
                if (valid) {
                    batch.add(dto);
                    if (batch.size() >= BATCH_SIZE) {
                        batchConsumer.accept(batch);
                        batch = new ArrayList<>(BATCH_SIZE);
                    }
                }
            }
            if (!batch.isEmpty()) {
                batchConsumer.accept(batch);
            }
        }
    }

    /** Strip leading/trailing whitespace (including non-breaking space U+00A0) from header names. */
    private static String trimHeader(String s) {
        if (s == null) return null;
        return s.replaceAll("^[\\s\u00A0\u2007\u202F\uFEFF]+", "").replaceAll("[\\s\u00A0\u2007\u202F\uFEFF]+$", "");
    }

    /** Strip all whitespace (including non-breaking space) so "grade " -> "grade" and setValue matches. */
    private static String canonicalFieldKey(String field) {
        if (field == null) return null;
        return field.replaceAll("[\\s\u00A0\u2007\u202F\uFEFF]+", "");
    }

    /** Build header map by column index 0..lastCellNum so column positions match data rows. Log raw header text for debugging. */
    private Map<Integer, String> buildExcelHeaderMap(Row headerRow) {
        DataFormatter df = new DataFormatter();
        Map<Integer, String> indexToField = new HashMap<>();
        int lastCol = headerRow.getLastCellNum();
        for (int colIndex = 0; colIndex < lastCol; colIndex++) {
            Cell cell = headerRow.getCell(colIndex, Row.MissingCellPolicy.RETURN_BLANK_AS_NULL);
            String rawHeader = cell == null ? "" : getCellString(cell, df);
            String header = trimHeader(rawHeader);
            if (header == null || header.isEmpty()) continue;
            String normalized = header.toLowerCase().replaceAll("[\\s\u00A0\u2007\u202F\uFEFF]+", " ").trim();
            String lookupKey = normalized.replaceAll("[\\s\u00A0\u2007\u202F\uFEFF]+", "");
            String field = HEADER_ALIASES.get(normalized);
            if (field == null) field = HEADER_ALIASES.get(lookupKey);
            if (field == null) field = lookupKey;
            String canonical = canonicalFieldKey(field);
            indexToField.put(colIndex, canonical);
        }
        return indexToField;
    }

    private GrowthSheetRowDto mapExcelRowToDto(Row row, Map<Integer, String> indexToField, DataFormatter df) {
        GrowthSheetRowDto dto = new GrowthSheetRowDto();
        for (Map.Entry<Integer, String> e : indexToField.entrySet()) {
            Cell cell = row.getCell(e.getKey(), Row.MissingCellPolicy.RETURN_BLANK_AS_NULL);
            String value = getCellString(cell, df);
            if (value == null || value.isBlank()) continue;
            setValue(dto, canonicalFieldKey(e.getValue()), value.trim());
        }
        return dto;
    }

    /** Prefer DataFormatter so formula/numeric cells return displayed value (e.g. "5" not "5.0" or formula text). */
    private static String getCellString(Cell cell, DataFormatter dataFormatter) {
        if (cell == null) return null;
        if (dataFormatter != null) {
            return dataFormatter.formatCellValue(cell);
        }
        return getCellString(cell);
    }

    private static String getCellString(Cell cell) {
        if (cell == null) return null;
        return switch (cell.getCellType()) {
            case STRING -> cell.getStringCellValue();
            case NUMERIC -> Double.valueOf(cell.getNumericCellValue()).longValue() == cell.getNumericCellValue()
                    ? String.valueOf((long) cell.getNumericCellValue())
                    : String.valueOf(cell.getNumericCellValue());
            case BOOLEAN -> String.valueOf(cell.getBooleanCellValue());
            case FORMULA -> cell.getCellFormula();
            default -> null;
        };
    }

    private static void setValue(GrowthSheetRowDto dto, String field, String value) {
        String key = canonicalFieldKey(field);
        if (key == null || key.isEmpty()) return;
        switch (key.toLowerCase()) {
            case "localid" -> dto.setLocalId(trimMax(value, 50));
            case "studentname" -> setFirstAndLastNameFromStudentName(dto, value);
            case "grade" -> dto.setGradeCode(trimMax(normalizeNumericString(value), 10));
            case "subject" -> dto.setSubjectCode(trimMax(normalizeNumericString(value), 20));
            case "campusid" -> dto.setCampusId(trimMax(value, 50));
            case "teacherid" -> dto.setTeacherIdExternal(trimMax(value, 50));
            case "instructor", "instructorname" -> setTeacherFirstAndLastNameFromInstructor(dto, value);
            case "staar" -> dto.setStaar(parseSheetPercentage(value));
            case "quarterscore" -> dto.setQuarterScore(parseSheetPercentage(value));
            case "specialed" -> dto.setSpecialEdIndicator(parseBool(value));
            case "economicdisadvantage" -> dto.setEconomicDisadvantage(parseBool(value));
            case "emergentbilingual" -> dto.setEmergentBilingual(trimMax(value, 100));
            case "ethnicity" -> dto.setEthnicity(trimMax(value, 100));
            case "testlang" -> dto.setTestLang(trimMax(value, 50));
            default -> {}
        }
    }

    /** Single column "Student Name" (e.g. "Last, First") → split and set FirstName, LastName on DTO for Students table. */
    private static void setFirstAndLastNameFromStudentName(GrowthSheetRowDto dto, String value) {
        if (value == null || value.isBlank()) return;
        String[] parts = value.split(",", 2);
        String last = parts[0].trim();
        String first = parts.length > 1 ? parts[1].trim() : last;
        dto.setLastName(trimMax(last, 100));
        dto.setFirstName(trimMax(first, 100));
    }

    /** Single column "Instructor" (e.g. "Last, First") → split and set Teacher FirstName, LastName on DTO for Teachers table. */
    private static void setTeacherFirstAndLastNameFromInstructor(GrowthSheetRowDto dto, String value) {
        if (value == null || value.isBlank()) return;
        String[] parts = value.split(",", 2);
        String last = parts[0].trim();
        String first = parts.length > 1 ? parts[1].trim() : last;
        dto.setTeacherLastName(trimMax(last, 100));
        dto.setTeacherFirstName(trimMax(first, 100));
    }

    private static String trimMax(String s, int max) {
        if (s == null) return null;
        String t = s.trim();
        return t.length() <= max ? t : t.substring(0, max);
    }


    /**
     * Sheet sends percentages (e.g. 59.46%, 44%): strip '%' and store as point values for STAAR / Quarter Score.
     * Blank or invalid → null.
     */
    private static BigDecimal parseSheetPercentage(String value) {
        if (value == null) return null;
        String t = value.trim();
        if (t.isEmpty()) return null;
        t = t.replace('\uFF05', '%').trim();
        boolean hasPercentSuffix = t.endsWith("%");
        if (hasPercentSuffix) {
            t = t.substring(0, t.length() - 1).trim();
        }
        t = t.replace("%", "").trim();
        if (t.isEmpty()) return null;
        if (t.contains(",") && !t.contains(".")) {
            t = t.replace(",", ".");
        } else {
            t = t.replace(",", "");
        }
        try {
            return new BigDecimal(t).setScale(4, RoundingMode.HALF_UP);
        } catch (NumberFormatException e) {
            log.debug("Unparseable percentage (STAAR / Quarter score): {}", value);
            return null;
        }
    }

    /** Excel often gives "5.0" for number 5; return "5" so it matches grade/subject codes. */
    private static String normalizeNumericString(String value) {
        if (value == null || value.isBlank()) return value;
        String t = value.trim();
        if (t.contains(".")) {
            try {
                double d = Double.parseDouble(t);
                if (d == Math.floor(d) && !Double.isInfinite(d)) {
                    return String.valueOf((long) d);
                }
            } catch (NumberFormatException ignored) { }
        }
        return t;
    }

    private static Boolean parseBool(String s) {
        if (s == null || s.isBlank()) return null;
        return switch (s.trim().toLowerCase()) {
            case "1", "true", "yes" -> Boolean.TRUE;
            case "0", "false", "no" -> Boolean.FALSE;
            default -> null;
        };
    }

    private static boolean isRowValid(GrowthSheetRowDto row) {
        return row.getLocalId() != null && !row.getLocalId().isBlank()
                && row.getFirstName() != null && !row.getFirstName().isBlank()
                && row.getLastName() != null && !row.getLastName().isBlank()
                && row.getGradeCode() != null && !row.getGradeCode().isBlank()
                && row.getSubjectCode() != null && !row.getSubjectCode().isBlank();
    }
}
