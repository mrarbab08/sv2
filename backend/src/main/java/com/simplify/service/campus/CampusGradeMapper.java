package com.simplify.service.campus;

import com.simplify.dto.campus.CampusGradeItemDto;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;

public final class CampusGradeMapper {

    private CampusGradeMapper() {
    }

    public static CampusGradeItemDto toItemDto(Object[] row) {
        CampusGradeItemDto dto = new CampusGradeItemDto();
        dto.setCampusGradeId(row[0] != null ? ((Number) row[0]).intValue() : null);
        dto.setDistrictId(row[1] != null ? ((Number) row[1]).intValue() : null);
        dto.setCampusId(row[2] != null ? ((Number) row[2]).intValue() : null);
        dto.setGradeId(row[3] != null ? ((Number) row[3]).intValue() : null);
        dto.setIsActive(toBoolean(row[4]));
        dto.setCreatedAt(toInstant(row[5]));
        dto.setUpdatedAt(toInstant(row[6]));
        dto.setCreatedBy(row[7] != null ? row[7].toString() : null);
        dto.setUpdatedBy(row[8] != null ? row[8].toString() : null);
        dto.setCampusCode(row[9] != null ? row[9].toString() : null);
        dto.setCampusName(row[10] != null ? row[10].toString() : null);
        dto.setGradeCode(row[11] != null ? row[11].toString() : null);
        dto.setGradeName(row[12] != null ? row[12].toString() : null);
        return dto;
    }

    public static List<CampusGradeItemDto> toItemDtos(List<Object[]> rows) {
        return rows.stream().map(CampusGradeMapper::toItemDto).toList();
    }

    private static Boolean toBoolean(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Boolean b) {
            return b;
        }
        if (value instanceof Number n) {
            return n.intValue() != 0;
        }
        return null;
    }

    private static Instant toInstant(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Instant instant) {
            return instant;
        }
        if (value instanceof Timestamp timestamp) {
            return timestamp.toInstant();
        }
        if (value instanceof java.util.Date date) {
            return date.toInstant();
        }
        return null;
    }
}
