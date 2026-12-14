package com.simplify.service.attendance;

import com.simplify.dto.attendance.IndividualAttendanceSheetRowDto;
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
 * Sheet columns: Local ID, First Name, Last Name, Middle Name, Total Days Absent, Total Days Membership.
 * "Total PIA" on the file is ignored; it is computed when saving.
 */
@Component
public class IndividualAttendanceSheetParser {

    private static final Logger log = LoggerFactory.getLogger(IndividualAttendanceSheetParser.class);
    private static final int BATCH_SIZE = 2_000;

    private static final Map<String, String> HEADER_ALIASES = new HashMap<>();

    static {
        putAliases("local id", "Local ID");
        putAliases("first name", "First Name");
        putAliases("last name", "Last Name");
        putAliases("middle name", "Middle Name");
        putAliases("total days absent", "Total Days Absent");
        putAliases("total days membership", "Total Days Membership");
    }

    private static void putAliases(String... keys) {
        String canonical = keys[0].trim().toLowerCase().replace(" ", "");
        for (String k : keys) {
            HEADER_ALIASES.put(k.trim().toLowerCase(), canonical);
        }
    }

    public List<IndividualAttendanceSheetRowDto> parseAll(InputStream inputStream, String fileName) throws IOException {
        List<IndividualAttendanceSheetRowDto> all = new ArrayList<>();
        parse(inputStream, fileName, all::addAll);
        return all;
    }

    public void parse(InputStream inputStream, String fileName, java.util.function.Consumer<List<IndividualAttendanceSheetRowDto>> batchConsumer) throws IOException {
        if (fileName != null && fileName.toLowerCase().endsWith(".xlsx")) {
            parseExcel(inputStream, batchConsumer);
        } else {
            parseCsv(inputStream, batchConsumer);
        }
    }

    private void parseCsv(InputStream inputStream, java.util.function.Consumer<List<IndividualAttendanceSheetRowDto>> batchConsumer) throws IOException {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(inputStream, StandardCharsets.UTF_8))) {
            String headerLine = reader.readLine();
            if (headerLine == null || headerLine.isBlank()) {
                return;
            }
            List<String> headerNames = parseCsvLine(headerLine);
            if (headerNames.isEmpty()) {
                return;
            }
            Map<Integer, String> indexToField = buildIndexToFieldFromNames(headerNames);
            if (indexToField.isEmpty()) {
                return;
            }
            List<IndividualAttendanceSheetRowDto> batch = new ArrayList<>(BATCH_SIZE);
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank()) {
                    continue;
                }
                List<String> values = parseCsvLine(line);
                IndividualAttendanceSheetRowDto dto = mapCsvValuesToRow(values, indexToField);
                if (dto != null && isRowValid(dto)) {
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

    private Map<Integer, String> buildIndexToFieldFromNames(List<String> headerNames) {
        Map<Integer, String> indexToField = new HashMap<>();
        for (int i = 0; i < headerNames.size(); i++) {
            String normalized = trimHeader(headerNames.get(i));
            if (normalized != null) {
                normalized = normalized.toLowerCase();
            }
            String field = normalized == null ? null : HEADER_ALIASES.get(normalized);
            if (field == null && normalized != null) {
                field = normalized.replaceAll("\\s+", "");
            }
            if (field != null) {
                indexToField.put(i, canonicalFieldKey(field));
            }
        }
        return indexToField;
    }

    private IndividualAttendanceSheetRowDto mapCsvValuesToRow(List<String> values, Map<Integer, String> indexToField) {
        IndividualAttendanceSheetRowDto dto = new IndividualAttendanceSheetRowDto();
        for (Map.Entry<Integer, String> e : indexToField.entrySet()) {
            int i = e.getKey();
            if (i >= values.size()) {
                continue;
            }
            String value = values.get(i);
            if (value == null || value.isBlank()) {
                continue;
            }
            setValue(dto, e.getValue(), value.trim());
        }
        return dto;
    }

    private void parseExcel(InputStream inputStream, java.util.function.Consumer<List<IndividualAttendanceSheetRowDto>> batchConsumer) throws IOException {
        try (Workbook workbook = new XSSFWorkbook(inputStream)) {
            Sheet sheet = workbook.getSheetAt(0);
            Iterator<Row> rowIterator = sheet.iterator();
            if (!rowIterator.hasNext()) {
                return;
            }
            Row headerRow = rowIterator.next();
            Map<Integer, String> indexToField = buildExcelHeaderMap(headerRow);
            log.debug("Individual attendance Excel headers: {}", indexToField);
            List<IndividualAttendanceSheetRowDto> batch = new ArrayList<>(BATCH_SIZE);
            DataFormatter dataFormatter = new DataFormatter();
            while (rowIterator.hasNext()) {
                Row row = rowIterator.next();
                IndividualAttendanceSheetRowDto dto = mapExcelRowToDto(row, indexToField, dataFormatter);
                if (dto != null && isRowValid(dto)) {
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

    private static String trimHeader(String s) {
        if (s == null) {
            return null;
        }
        return s.replaceAll("^[\\s\u00A0\u2007\u202F\uFEFF]+", "").replaceAll("[\\s\u00A0\u2007\u202F\uFEFF]+$", "");
    }

    private static String canonicalFieldKey(String field) {
        if (field == null) {
            return null;
        }
        return field.replaceAll("[\\s\u00A0\u2007\u202F\uFEFF]+", "");
    }

    private Map<Integer, String> buildExcelHeaderMap(Row headerRow) {
        DataFormatter df = new DataFormatter();
        Map<Integer, String> indexToField = new HashMap<>();
        int lastCol = headerRow.getLastCellNum();
        for (int colIndex = 0; colIndex < lastCol; colIndex++) {
            Cell cell = headerRow.getCell(colIndex, Row.MissingCellPolicy.RETURN_BLANK_AS_NULL);
            String rawHeader = cell == null ? "" : df.formatCellValue(cell);
            String header = trimHeader(rawHeader);
            if (header == null || header.isEmpty()) {
                continue;
            }
            String normalized = header.toLowerCase().replaceAll("[\\s\u00A0\u2007\u202F\uFEFF]+", " ").trim();
            String lookupKey = normalized.replaceAll("[\\s\u00A0\u2007\u202F\uFEFF]+", "");
            String field = HEADER_ALIASES.get(normalized);
            if (field == null) {
                field = HEADER_ALIASES.get(lookupKey);
            }
            if (field == null) {
                field = lookupKey;
            }
            indexToField.put(colIndex, canonicalFieldKey(field));
        }
        return indexToField;
    }

    private IndividualAttendanceSheetRowDto mapExcelRowToDto(Row row, Map<Integer, String> indexToField, DataFormatter df) {
        IndividualAttendanceSheetRowDto dto = new IndividualAttendanceSheetRowDto();
        for (Map.Entry<Integer, String> e : indexToField.entrySet()) {
            Cell cell = row.getCell(e.getKey(), Row.MissingCellPolicy.RETURN_BLANK_AS_NULL);
            String value = cell == null ? null : df.formatCellValue(cell);
            if (value == null || value.isBlank()) {
                continue;
            }
            setValue(dto, canonicalFieldKey(e.getValue()), value.trim());
        }
        return dto;
    }

    private static void setValue(IndividualAttendanceSheetRowDto dto, String field, String value) {
        String key = canonicalFieldKey(field);
        if (key == null || key.isEmpty()) {
            return;
        }
        switch (key.toLowerCase()) {
            case "localid" -> dto.setLocalId(trimMax(value, 50));
            case "firstname" -> dto.setFirstName(trimMax(value, 100));
            case "lastname" -> dto.setLastName(trimMax(value, 100));
            case "middlename" -> dto.setMiddleName(trimMax(value, 100));
            case "totaldaysmembership" -> dto.setTotalDaysMembership(parseInt(value));
            case "totaldaysabsent" -> dto.setTotalDaysAbsent(parseInt(value));
            default -> {
            }
        }
    }

    private static String trimMax(String s, int max) {
        if (s == null) {
            return null;
        }
        String t = s.trim();
        return t.length() <= max ? t : t.substring(0, max);
    }

    private static Integer parseInt(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String t = value.trim();
        try {
            if (t.contains(".")) {
                return (int) Math.round(Double.parseDouble(t));
            }
            return Integer.parseInt(t);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static boolean isRowValid(IndividualAttendanceSheetRowDto row) {
        return row.getLocalId() != null && !row.getLocalId().isBlank();
    }
}
