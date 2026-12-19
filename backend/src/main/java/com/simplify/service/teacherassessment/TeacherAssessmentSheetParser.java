package com.simplify.service.teacherassessment;

import com.simplify.dto.teacherassessment.TeacherAssessmentSheetRowDto;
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
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.*;

/**
 * Parses teacher assessment CSV or Excel (.xlsx). Expected sheet columns include Evaluation Id, Teacher Id (optional),
 * names, Subject, Grade, Evaluation Date, appraiser fields, Campus Code, Walkthrough 1–3, Observation 1–2, Summative.
 * Average Score is not parsed from a sheet column; it is computed on upload as the average of walkthrough and observation scores.
 */
@Component
public class TeacherAssessmentSheetParser {

    private static final Logger log = LoggerFactory.getLogger(TeacherAssessmentSheetParser.class);

    private static final Map<String, String> HEADER_TO_FIELD = new HashMap<>();

    static {
        mapHeader("evaluationid", "evaluation id");
        mapHeader("teacherid", "teacher id", "staff id");
        mapHeader("teacherfirstname", "teacher first name", "staff first name");
        mapHeader("teacherlastname", "teacher last name", "staff last name");
        mapHeader("subjects", "subject");
        mapHeader("grade", "grade", "grade level");
        mapHeader("evaluationdate", "evaluation date");
        mapHeader("appraiserfirstname", "appraiser first name");
        mapHeader("appraiserlastname", "appraiser last name");
        mapHeader("appraisertitle", "appraiser title");
        mapHeader("campuscode", "campus code", "campus");
        mapHeader("walkthrough1score", "walkthrough 1 score", "walkthrough 1", "walkthrough1");
        mapHeader("walkthrough2score", "walkthrough 2 score", "walkthrough 2", "walkthrough2");
        mapHeader("walkthrough3score", "walkthrough 3 score", "walkthrough 3", "walkthrough3");
        mapHeader("observation1score", "observation 1 score", "observation 1", "observation1");
        mapHeader("observation2score", "observation 2 score", "observation 2", "observation2");
        mapHeader("summativescore", "summative score", "summative");
    }

    private static void mapHeader(String fieldKey, String... headerLabels) {
        for (String label : headerLabels) {
            HEADER_TO_FIELD.put(normalizeHeaderKey(label), fieldKey);
        }
    }

    static String normalizeHeaderKey(String s) {
        if (s == null) return "";
        return s.replace("\u00A0", " ")
                .trim()
                .toLowerCase(Locale.ROOT)
                .replaceAll("\\s+", "");
    }

    public List<TeacherAssessmentSheetRowDto> parseAll(InputStream inputStream, String fileName) throws IOException {
        if (fileName != null && fileName.toLowerCase(Locale.ROOT).endsWith(".xlsx")) {
            return parseExcel(inputStream);
        }
        return parseCsv(inputStream);
    }

    private List<TeacherAssessmentSheetRowDto> parseCsv(InputStream inputStream) throws IOException {
        List<TeacherAssessmentSheetRowDto> out = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(inputStream, StandardCharsets.UTF_8))) {
            String headerLine = reader.readLine();
            if (headerLine == null || headerLine.isBlank()) {
                return out;
            }
            List<String> headerNames = parseCsvLine(headerLine);
            Map<Integer, String> indexToField = buildIndexToField(headerNames);
            if (indexToField.isEmpty()) {
                log.warn("Teacher assessment CSV: no recognized headers");
                return out;
            }
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank()) continue;
                List<String> values = parseCsvLine(line);
                TeacherAssessmentSheetRowDto row = mapValues(values, indexToField);
                if (row != null) {
                    out.add(row);
                }
            }
        }
        return out;
    }

    private List<TeacherAssessmentSheetRowDto> parseExcel(InputStream inputStream) throws IOException {
        List<TeacherAssessmentSheetRowDto> out = new ArrayList<>();
        try (Workbook workbook = new XSSFWorkbook(inputStream)) {
            Sheet sheet = workbook.getSheetAt(0);
            Iterator<Row> it = sheet.iterator();
            if (!it.hasNext()) return out;
            Row headerRow = it.next();
            Map<Integer, String> indexToField = buildExcelHeaderMap(headerRow);
            if (indexToField.isEmpty()) {
                log.warn("Teacher assessment Excel: no recognized headers");
                return out;
            }
            DataFormatter formatter = new DataFormatter();
            while (it.hasNext()) {
                Row row = it.next();
                TeacherAssessmentSheetRowDto dto = mapExcelRow(row, indexToField, formatter);
                if (dto != null) {
                    out.add(dto);
                }
            }
        }
        return out;
    }

    private Map<Integer, String> buildIndexToField(List<String> headerNames) {
        Map<Integer, String> map = new HashMap<>();
        for (int i = 0; i < headerNames.size(); i++) {
            String nk = normalizeHeaderKey(headerNames.get(i));
            if (nk.isEmpty()) continue;
            if (nk.contains("average")) {
                continue;
            }
            String field = HEADER_TO_FIELD.get(nk);
            if (field == null) {
                continue;
            }
            map.put(i, field);
        }
        return map;
    }

    private Map<Integer, String> buildExcelHeaderMap(Row headerRow) {
        Map<Integer, String> map = new HashMap<>();
        DataFormatter df = new DataFormatter();
        int last = headerRow.getLastCellNum();
        for (int col = 0; col < last; col++) {
            Cell cell = headerRow.getCell(col, Row.MissingCellPolicy.RETURN_BLANK_AS_NULL);
            String raw = cell == null ? "" : df.formatCellValue(cell);
            String nk = normalizeHeaderKey(raw);
            if (nk.isEmpty()) continue;
            if (nk.contains("average")) {
                continue;
            }
            String field = HEADER_TO_FIELD.get(nk);
            if (field == null) {
                continue;
            }
            map.put(col, field);
        }
        return map;
    }

    private TeacherAssessmentSheetRowDto mapValues(List<String> values, Map<Integer, String> indexToField) {
        TeacherAssessmentSheetRowDto dto = new TeacherAssessmentSheetRowDto();
        for (Map.Entry<Integer, String> e : indexToField.entrySet()) {
            int i = e.getKey();
            if (i >= values.size()) continue;
            String v = values.get(i);
            if (v == null || v.isBlank()) continue;
            applyField(dto, e.getValue(), v.trim());
        }
        return dto;
    }

    private TeacherAssessmentSheetRowDto mapExcelRow(Row row, Map<Integer, String> indexToField, DataFormatter df) {
        TeacherAssessmentSheetRowDto dto = new TeacherAssessmentSheetRowDto();
        for (Map.Entry<Integer, String> e : indexToField.entrySet()) {
            Cell cell = row.getCell(e.getKey(), Row.MissingCellPolicy.RETURN_BLANK_AS_NULL);
            String v = cell == null ? null : df.formatCellValue(cell);
            if (v == null || v.isBlank()) continue;
            applyField(dto, e.getValue(), v.trim());
        }
        return dto;
    }

    private void applyField(TeacherAssessmentSheetRowDto dto, String field, String value) {
        switch (field) {
            case "evaluationid" -> dto.setEvaluationId(trimMax(value, 50));
            case "teacherid" -> dto.setTeacherIdExternal(trimMax(value, 50));
            case "teacherfirstname" -> dto.setTeacherFirstName(trimMax(value, 100));
            case "teacherlastname" -> dto.setTeacherLastName(trimMax(value, 100));
            case "subjects" -> dto.setSubjects(trimMax(value, 100));
            case "grade" -> dto.setGrade(trimMax(value, 50));
            case "evaluationdate" -> dto.setEvaluationDate(parseLocalDate(value));
            case "appraiserfirstname" -> dto.setAppraiserFirstName(trimMax(value, 100));
            case "appraiserlastname" -> dto.setAppraiserLastName(trimMax(value, 100));
            case "appraisertitle" -> dto.setAppraiserTitle(trimMax(value, 100));
            case "campuscode" -> dto.setCampusCode(trimMax(value, 50));
            case "walkthrough1score" -> dto.setWalkthrough1Score(parseScore(value));
            case "walkthrough2score" -> dto.setWalkthrough2Score(parseScore(value));
            case "walkthrough3score" -> dto.setWalkthrough3Score(parseScore(value));
            case "observation1score" -> dto.setObservation1Score(parseScore(value));
            case "observation2score" -> dto.setObservation2Score(parseScore(value));
            case "summativescore" -> dto.setSummativeScore(parseScore(value));
            default -> {}
        }
    }

    private static String trimMax(String s, int max) {
        if (s == null) return null;
        String t = s.trim();
        return t.length() <= max ? t : t.substring(0, max);
    }

    private static final DateTimeFormatter[] DATE_FORMATTERS = {
            DateTimeFormatter.ISO_LOCAL_DATE,
            DateTimeFormatter.ofPattern("M/d/yyyy"),
            DateTimeFormatter.ofPattern("MM/dd/yyyy"),
            DateTimeFormatter.ofPattern("d/M/yyyy"),
            DateTimeFormatter.ofPattern("M/d/yy"),
            DateTimeFormatter.ofPattern("MM/dd/yy"),
    };

    static LocalDate parseLocalDate(String value) {
        if (value == null || value.isBlank()) return null;
        String t = value.trim();
        if (t.length() >= 10 && t.charAt(4) == '-' && t.charAt(7) == '-') {
            try {
                if (t.length() > 10 && t.contains(" ")) {
                    return java.time.LocalDateTime.parse(t.replace(" ", "T")).toLocalDate();
                }
                return LocalDate.parse(t.substring(0, 10));
            } catch (DateTimeParseException ignored) {
            }
        }
        for (DateTimeFormatter f : DATE_FORMATTERS) {
            try {
                return LocalDate.parse(t, f);
            } catch (DateTimeParseException ignored) {
            }
        }
        log.debug("Unparseable evaluation date: {}", value);
        return null;
    }

    static BigDecimal parseScore(String value) {
        if (value == null || value.isBlank()) return null;
        String t = value.trim().replace("%", "").trim();
        try {
            return new BigDecimal(t).setScale(2, RoundingMode.HALF_UP);
        } catch (NumberFormatException e) {
            log.debug("Unparseable score: {}", value);
            return null;
        }
    }

    /** CSV line split with quoted commas (same behavior as {@link com.simplify.service.growth.GrowthSheetParser}). */
    private static List<String> parseCsvLine(String line) {
        List<String> out = new ArrayList<>();
        boolean inQuotes = false;
        StringBuilder field = new StringBuilder();
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"') {
                inQuotes = !inQuotes;
            } else if (c == ',' && !inQuotes) {
                out.add(field.toString().trim());
                field.setLength(0);
            } else {
                field.append(c);
            }
        }
        out.add(field.toString().trim());
        return out;
    }
}
