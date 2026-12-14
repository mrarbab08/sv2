package com.simplify.service.standards;

import com.simplify.dto.standards.StudentStandardsSheetRowDto;
import com.simplify.dto.standards.StudentStandardsSheetRowDto.StandardCell;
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
 * Sheet columns: Local ID (or ID), Grade Code, Subject Code, plus dynamic standard headers (e.g. 5.1.A [P]).
 * Each standard column value is aggregated into StandardsJson on one row per student per grade/subject.
 * For .xlsx workbooks, every visible worksheet is parsed (each sheet has its own header row).
 */
@Component
public class StudentStandardsSheetParser {

    private static final Logger log = LoggerFactory.getLogger(StudentStandardsSheetParser.class);
    private static final int BATCH_SIZE = 2_000;
    private static final int MAX_LEN_LOCAL_ID = 50;
    private static final int MAX_LEN_CODE = 50;
    private static final int MAX_LEN_STANDARD_CODE = 100;
    private static final int MAX_LEN_STANDARD_VALUE = 50;

    private static final String FIELD_LOCAL_ID = "localid";
    private static final String FIELD_GRADE_CODE = "gradecode";
    private static final String FIELD_SUBJECT_CODE = "subjectcode";

    private static final Map<String, String> HEADER_ALIASES = new HashMap<>();

    static {
        putAliases(FIELD_LOCAL_ID, "local id", "localid", "id", "student id", "studentid");
        putAliases(FIELD_GRADE_CODE, "grade code", "gradecode", "grade", "grade level", "gradelevel");
        putAliases(FIELD_SUBJECT_CODE, "subject code", "subjectcode", "subject");
    }

    private static void putAliases(String canonical, String... keys) {
        for (String k : keys) {
            HEADER_ALIASES.put(normalizeHeaderKey(k), canonical);
        }
    }

    public List<StudentStandardsSheetRowDto> parseAll(InputStream inputStream, String fileName) throws IOException {
        List<StudentStandardsSheetRowDto> all = new ArrayList<>();
        parse(inputStream, fileName, all::addAll);
        return all;
    }

    public void parse(InputStream inputStream, String fileName, java.util.function.Consumer<List<StudentStandardsSheetRowDto>> batchConsumer)
            throws IOException {
        if (fileName != null && fileName.toLowerCase().endsWith(".xlsx")) {
            parseExcel(inputStream, batchConsumer);
        } else {
            parseCsv(inputStream, batchConsumer);
        }
    }

    private void parseCsv(InputStream inputStream, java.util.function.Consumer<List<StudentStandardsSheetRowDto>> batchConsumer)
            throws IOException {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(inputStream, StandardCharsets.UTF_8))) {
            String headerLine = reader.readLine();
            if (headerLine == null || headerLine.isBlank()) {
                return;
            }
            List<String> headerNames = parseCsvLine(headerLine);
            HeaderLayout layout = buildHeaderLayout(headerNames);
            if (!layout.isValid()) {
                log.warn("Student standards CSV missing required headers: {}", layout.missingFields());
                return;
            }
            List<StudentStandardsSheetRowDto> batch = new ArrayList<>(BATCH_SIZE);
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank()) {
                    continue;
                }
                List<String> values = parseCsvLine(line);
                StudentStandardsSheetRowDto dto = mapValuesToRow(values, layout);
                if (dto != null) {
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

    private void parseExcel(InputStream inputStream, java.util.function.Consumer<List<StudentStandardsSheetRowDto>> batchConsumer)
            throws IOException {
        try (Workbook workbook = new XSSFWorkbook(inputStream)) {
            DataFormatter dataFormatter = new DataFormatter();
            List<StudentStandardsSheetRowDto> batch = new ArrayList<>(BATCH_SIZE);
            int sheetsParsed = 0;
            int sheetsSkipped = 0;

            for (int sheetIndex = 0; sheetIndex < workbook.getNumberOfSheets(); sheetIndex++) {
                Sheet sheet = workbook.getSheetAt(sheetIndex);
                if (sheet == null || workbook.isSheetHidden(sheetIndex) || workbook.isSheetVeryHidden(sheetIndex)) {
                    sheetsSkipped++;
                    continue;
                }
                String sheetName = sheet.getSheetName() != null ? sheet.getSheetName().trim() : ("Sheet" + (sheetIndex + 1));
                Iterator<Row> rowIterator = sheet.iterator();
                if (!rowIterator.hasNext()) {
                    log.debug("Student standards Excel skipping empty sheet '{}'", sheetName);
                    sheetsSkipped++;
                    continue;
                }
                Row headerRow = rowIterator.next();
                HeaderLayout layout = buildHeaderLayoutFromExcel(headerRow);
                if (!layout.isValid()) {
                    log.warn(
                            "Student standards Excel skipping sheet '{}': missing required headers {}",
                            sheetName,
                            layout.missingFields());
                    sheetsSkipped++;
                    continue;
                }
                log.debug(
                        "Student standards Excel sheet '{}' dynamic columns: {}",
                        sheetName,
                        layout.dynamicColumns().size());
                sheetsParsed++;

                while (rowIterator.hasNext()) {
                    Row row = rowIterator.next();
                    StudentStandardsSheetRowDto dto = mapExcelRowToDto(row, layout, dataFormatter);
                    if (dto != null) {
                        batch.add(dto);
                        if (batch.size() >= BATCH_SIZE) {
                            batchConsumer.accept(batch);
                            batch = new ArrayList<>(BATCH_SIZE);
                        }
                    }
                }
            }

            if (!batch.isEmpty()) {
                batchConsumer.accept(batch);
            }
            log.info(
                    "Student standards Excel parsed {} sheet(s), skipped {} sheet(s)",
                    sheetsParsed,
                    sheetsSkipped);
        }
    }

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

    private HeaderLayout buildHeaderLayout(List<String> headerNames) {
        Integer localIdIndex = null;
        Integer gradeCodeIndex = null;
        Integer subjectCodeIndex = null;
        List<DynamicColumn> dynamicColumns = new ArrayList<>();
        for (int i = 0; i < headerNames.size(); i++) {
            String raw = trimHeader(headerNames.get(i));
            if (raw == null || raw.isEmpty()) {
                continue;
            }
            String canonical = resolveFixedField(raw);
            if (FIELD_LOCAL_ID.equals(canonical)) {
                localIdIndex = i;
            } else if (FIELD_GRADE_CODE.equals(canonical)) {
                gradeCodeIndex = i;
            } else if (FIELD_SUBJECT_CODE.equals(canonical)) {
                subjectCodeIndex = i;
            } else if (canonical == null) {
                dynamicColumns.add(new DynamicColumn(i, trimMax(raw, MAX_LEN_STANDARD_CODE), (short) i));
            }
        }
        return new HeaderLayout(localIdIndex, gradeCodeIndex, subjectCodeIndex, dynamicColumns);
    }

    private HeaderLayout buildHeaderLayoutFromExcel(Row headerRow) {
        DataFormatter df = new DataFormatter();
        List<String> headerNames = new ArrayList<>();
        int lastCol = headerRow.getLastCellNum();
        for (int colIndex = 0; colIndex < lastCol; colIndex++) {
            Cell cell = headerRow.getCell(colIndex, Row.MissingCellPolicy.RETURN_BLANK_AS_NULL);
            headerNames.add(cell == null ? "" : df.formatCellValue(cell));
        }
        return buildHeaderLayout(headerNames);
    }

    private static String resolveFixedField(String rawHeader) {
        String key = normalizeHeaderKey(rawHeader);
        return HEADER_ALIASES.get(key);
    }

    private StudentStandardsSheetRowDto mapValuesToRow(List<String> values, HeaderLayout layout) {
        String localId = readValue(values, layout.localIdIndex());
        String gradeCode = readValue(values, layout.gradeCodeIndex());
        String subjectCode = readValue(values, layout.subjectCodeIndex());
        if (localId == null || gradeCode == null || subjectCode == null) {
            return null;
        }
        StudentStandardsSheetRowDto dto = new StudentStandardsSheetRowDto();
        dto.setLocalId(trimMax(localId, MAX_LEN_LOCAL_ID));
        dto.setGradeCode(trimMax(gradeCode, MAX_LEN_CODE));
        dto.setSubjectCode(trimMax(subjectCode, MAX_LEN_CODE));
        for (DynamicColumn col : layout.dynamicColumns()) {
            String value = readValue(values, col.index());
            dto.getStandards().add(new StandardCell(
                    col.standardCode(),
                    value == null ? null : trimMax(value, MAX_LEN_STANDARD_VALUE),
                    col.sortOrder()));
        }
        return dto;
    }

    private StudentStandardsSheetRowDto mapExcelRowToDto(Row row, HeaderLayout layout, DataFormatter df) {
        String localId = readExcelValue(row, layout.localIdIndex(), df);
        String gradeCode = readExcelValue(row, layout.gradeCodeIndex(), df);
        String subjectCode = readExcelValue(row, layout.subjectCodeIndex(), df);
        if (localId == null || gradeCode == null || subjectCode == null) {
            return null;
        }
        StudentStandardsSheetRowDto dto = new StudentStandardsSheetRowDto();
        dto.setLocalId(trimMax(localId, MAX_LEN_LOCAL_ID));
        dto.setGradeCode(trimMax(gradeCode, MAX_LEN_CODE));
        dto.setSubjectCode(trimMax(subjectCode, MAX_LEN_CODE));
        for (DynamicColumn col : layout.dynamicColumns()) {
            String value = readExcelValue(row, col.index(), df);
            dto.getStandards().add(new StandardCell(
                    col.standardCode(),
                    value == null ? null : trimMax(value, MAX_LEN_STANDARD_VALUE),
                    col.sortOrder()));
        }
        return dto;
    }

    private static String readValue(List<String> values, Integer index) {
        if (index == null || index >= values.size()) {
            return null;
        }
        String value = values.get(index);
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private static String readExcelValue(Row row, Integer index, DataFormatter df) {
        if (index == null) {
            return null;
        }
        Cell cell = row.getCell(index, Row.MissingCellPolicy.RETURN_BLANK_AS_NULL);
        String value = cell == null ? null : df.formatCellValue(cell);
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private static String trimHeader(String s) {
        if (s == null) {
            return null;
        }
        return s.replaceAll("^[\\s\u00A0\u2007\u202F\uFEFF]+", "").replaceAll("[\\s\u00A0\u2007\u202F\uFEFF]+$", "");
    }

    private static String normalizeHeaderKey(String s) {
        if (s == null) {
            return "";
        }
        return trimHeader(s).toLowerCase().replaceAll("[\\s\u00A0\u2007\u202F\uFEFF]+", "");
    }

    private static String trimMax(String s, int max) {
        if (s == null) {
            return null;
        }
        String t = s.trim();
        return t.length() <= max ? t : t.substring(0, max);
    }

    private record DynamicColumn(int index, String standardCode, short sortOrder) {
    }

    private record HeaderLayout(
            Integer localIdIndex,
            Integer gradeCodeIndex,
            Integer subjectCodeIndex,
            List<DynamicColumn> dynamicColumns) {

        boolean isValid() {
            return localIdIndex != null && gradeCodeIndex != null && subjectCodeIndex != null && !dynamicColumns.isEmpty();
        }

        List<String> missingFields() {
            List<String> missing = new ArrayList<>();
            if (localIdIndex == null) {
                missing.add("LocalId");
            }
            if (gradeCodeIndex == null) {
                missing.add("GradeCode");
            }
            if (subjectCodeIndex == null) {
                missing.add("SubjectCode");
            }
            if (dynamicColumns.isEmpty()) {
                missing.add("standard columns");
            }
            return missing;
        }
    }
}
