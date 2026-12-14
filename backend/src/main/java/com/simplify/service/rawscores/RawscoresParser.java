package com.simplify.service.rawscores;

import com.simplify.dto.rawscores.RawscoresRowDto;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * Parses Rawscores CSV or Excel (.xlsx).
 * <p>
 * Expected Excel column headers (exact labels):
 * Subject, Grade, Test Lang,
 * High Not Meet GL, Approch GL, High Approch GL, Meet GL, Master GL,
 * High Not Meet GL Latest, Approch GL Latest, High Approch GL Latest, Meet GL Latest, Master GL Latest.
 * Matching is case-insensitive; extra spaces collapsed. Alternate spellings (e.g. "Approach" vs "Approch") are accepted for CSV/legacy files.
 */
@Component
public class RawscoresParser {

    private static final Logger log = LoggerFactory.getLogger(RawscoresParser.class);

    private static final Map<String, String> HEADER_ALIASES = new HashMap<>();

    static {
        // First alias per call = exact Excel header from the Rawscores sheet template.
        putAliases("subjectcode", "Subject", "subject", "subject code", "subjectcode", "Subject Code", "subject area", "subjectarea");
        putAliases("gradecode", "Grade", "grade", "grade code", "gradecode", "Grade Code", "grade level", "gradelevel");
        putAliases("testlang", "Test Lang", "test lang", "testlang", "Test Language", "test language", "test_language", "language");
        putAliases("highnotmeetgl", "High Not Meet GL", "high not meet gl", "highnotmeetgl", "high not meet");
        putAliases("approachgl", "Approch GL", "approch gl", "approchgl", "Approach GL", "approach gl", "approachgl");
        putAliases("highapproachgl", "High Approch GL", "high approch gl", "highapprochgl", "High Approach GL", "high approach gl", "highapproachgl");
        putAliases("meetgl", "Meet GL", "meet gl", "meetgl");
        putAliases("mastergl", "Master GL", "master gl", "mastergl", "masters gl", "mastersgl");
        putAliases("highnotmeetgllatest", "High Not Meet GL Latest", "high not meet gl latest", "highnotmeetgllatest", "high not meet latest", "high not meet gl * latest", "high not meet * latest");
        putAliases("approachgllatest", "Approch GL Latest", "approch gl latest", "approchgllatest", "Approach GL Latest", "approach gl latest", "approachgllatest", "approach gl * latest", "approch gl * latest");
        putAliases("highapproachgllatest", "High Approch GL Latest", "high approch gl latest", "highapproachgllatest", "High Approach GL Latest", "high approach gl latest", "high approach gl * latest");
        putAliases("meetgllatest", "Meet GL Latest", "meet gl latest", "meetgllatest", "meet gl * latest");
        putAliases("mastergllatest", "Master GL Latest", "master gl latest", "mastergllatest", "masters gl latest", "master gl * latest");
    }

    private static void putAliases(String canonicalKey, String... keys) {
        for (String k : keys) {
            String n = normalizeHeaderKey(k);
            HEADER_ALIASES.put(n, canonicalKey);
        }
        HEADER_ALIASES.put(normalizeHeaderKey(canonicalKey), canonicalKey);
    }

    private static String normalizeHeaderKey(String s) {
        if (s == null) return "";
        return s.toLowerCase(Locale.ROOT).replace("*", " ").replaceAll("\\s+", " ").trim();
    }

    public List<RawscoresRowDto> parseAll(InputStream inputStream, String fileName) throws IOException {
        List<RawscoresRowDto> all = new ArrayList<>();
        if (fileName != null && fileName.toLowerCase(Locale.ROOT).endsWith(".xlsx")) {
            parseExcel(inputStream, all);
        } else {
            parseCsv(inputStream, all);
        }
        return all;
    }

    private void parseCsv(InputStream inputStream, List<RawscoresRowDto> out) throws IOException {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(inputStream, StandardCharsets.UTF_8))) {
            String headerLine = reader.readLine();
            if (headerLine == null || headerLine.isBlank()) return;
            List<String> headerNames = parseCsvLine(headerLine);
            Map<Integer, String> indexToField = buildIndexToField(headerNames);
            if (indexToField.isEmpty()) {
                log.warn("Rawscores CSV: no recognized headers");
                return;
            }
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank()) continue;
                List<String> values = parseCsvLine(line);
                RawscoresRowDto row = mapRow(values, indexToField);
                if (row != null && isRowValid(row)) out.add(row);
            }
        }
    }

    private void parseExcel(InputStream inputStream, List<RawscoresRowDto> out) throws IOException {
        try (Workbook workbook = new XSSFWorkbook(inputStream)) {
            Sheet sheet = workbook.getSheetAt(0);
            Iterator<Row> it = sheet.iterator();
            if (!it.hasNext()) return;
            Row headerRow = it.next();
            Map<Integer, String> indexToField = buildExcelHeaderMap(headerRow);
            log.info("Rawscores Excel column map: {}", indexToField);
            DataFormatter df = new DataFormatter();
            while (it.hasNext()) {
                Row row = it.next();
                RawscoresRowDto dto = mapExcelRow(row, indexToField, df);
                if (dto != null && isRowValid(dto)) out.add(dto);
            }
        }
    }

    private static List<String> parseCsvLine(String line) {
        List<String> fields = new ArrayList<>();
        boolean inQuotes = false;
        StringBuilder field = new StringBuilder();
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"') {
                inQuotes = !inQuotes;
            } else if (c == ',' && !inQuotes) {
                fields.add(field.toString().trim());
                field.setLength(0);
            } else {
                field.append(c);
            }
        }
        fields.add(field.toString().trim());
        return fields;
    }

    private Map<Integer, String> buildIndexToField(List<String> headerNames) {
        Map<Integer, String> map = new HashMap<>();
        for (int i = 0; i < headerNames.size(); i++) {
            String canon = resolveHeaderField(trimHeader(headerNames.get(i)));
            if (canon != null) map.put(i, canon);
        }
        return map;
    }

    private Map<Integer, String> buildExcelHeaderMap(Row headerRow) {
        DataFormatter df = new DataFormatter();
        Map<Integer, String> map = new HashMap<>();
        int last = headerRow.getLastCellNum();
        for (int c = 0; c < last; c++) {
            Cell cell = headerRow.getCell(c, Row.MissingCellPolicy.RETURN_BLANK_AS_NULL);
            String raw = cell == null ? "" : getCellString(cell, df);
            String canon = resolveHeaderField(trimHeader(raw));
            if (canon != null) map.put(c, canon);
        }
        return map;
    }

    private static String resolveHeaderField(String header) {
        if (header == null || header.isBlank()) return null;
        String key = normalizeHeaderKey(header);
        String field = HEADER_ALIASES.get(key);
        if (field == null) {
            String compact = key.replace(" ", "");
            field = HEADER_ALIASES.get(compact);
        }
        return field;
    }

    private static String trimHeader(String s) {
        if (s == null) return null;
        return s.replaceAll("^[\\s\u00A0\u2007\u202F\uFEFF]+", "").replaceAll("[\\s\u00A0\u2007\u202F\uFEFF]+$", "");
    }

    private RawscoresRowDto mapRow(List<String> values, Map<Integer, String> indexToField) {
        RawscoresRowDto dto = new RawscoresRowDto();
        for (Map.Entry<Integer, String> e : indexToField.entrySet()) {
            int i = e.getKey();
            if (i >= values.size()) continue;
            String v = values.get(i);
            if (v == null || v.isBlank()) continue;
            applyField(dto, e.getValue(), v.trim());
        }
        return dto;
    }

    private RawscoresRowDto mapExcelRow(Row row, Map<Integer, String> indexToField, DataFormatter df) {
        RawscoresRowDto dto = new RawscoresRowDto();
        for (Map.Entry<Integer, String> e : indexToField.entrySet()) {
            Cell cell = row.getCell(e.getKey(), Row.MissingCellPolicy.RETURN_BLANK_AS_NULL);
            String v = getCellString(cell, df);
            if (v == null || v.isBlank()) continue;
            applyField(dto, e.getValue(), v.trim());
        }
        return dto;
    }

    private static String getCellString(Cell cell, DataFormatter df) {
        if (cell == null) return null;
        if (df != null) return df.formatCellValue(cell);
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

    private static void applyField(RawscoresRowDto dto, String field, String value) {
        switch (field) {
            case "subjectcode" -> dto.setSubjectCode(trimMax(value, 20));
            case "gradecode" -> dto.setGradeCode(trimMax(normalizeNumericString(value), 10));
            case "testlang" -> dto.setTestLang(trimMax(value, 50));
            case "highnotmeetgl" -> dto.setHighNotMeetGL(parseTinyInt(value));
            case "approachgl" -> dto.setApproachGL(parseTinyInt(value));
            case "highapproachgl" -> dto.setHighApproachGL(parseTinyInt(value));
            case "meetgl" -> dto.setMeetGL(parseTinyInt(value));
            case "mastergl" -> dto.setMasterGL(parseTinyInt(value));
            case "highnotmeetgllatest" -> dto.setHighNotMeetGLLatest(parseTinyInt(value));
            case "approachgllatest" -> dto.setApproachGLLatest(parseTinyInt(value));
            case "highapproachgllatest" -> dto.setHighApproachGLLatest(parseTinyInt(value));
            case "meetgllatest" -> dto.setMeetGLLatest(parseTinyInt(value));
            case "mastergllatest" -> dto.setMasterGLLatest(parseTinyInt(value));
            default -> { }
        }
    }

    private static String trimMax(String s, int max) {
        if (s == null) return null;
        String t = s.trim();
        return t.length() <= max ? t : t.substring(0, max);
    }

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

    private static Integer parseTinyInt(String s) {
        if (s == null || s.isBlank()) return null;
        try {
            int v = (int) Double.parseDouble(s.trim());
            if (v < 0 || v > 255) return null;
            return v;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    static boolean isRowValid(RawscoresRowDto row) {
        return row.getSubjectCode() != null && !row.getSubjectCode().isBlank()
                && row.getGradeCode() != null && !row.getGradeCode().isBlank()
                && row.getTestLang() != null && !row.getTestLang().isBlank();
    }
}
