package com.simplify.repository;

import com.simplify.entity.Teacher;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface TeacherRepository extends JpaRepository<Teacher, Integer> {

    /** Clears upload-origin tracking only; does not delete Teacher rows. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE Teacher t SET t.growthSheetUploadId = NULL WHERE t.growthSheetUploadId = :uploadId")
    int clearGrowthSheetUploadId(@Param("uploadId") Integer uploadId);

    Optional<Teacher> findByTeacherIdExternal(String teacherIdExternal);

    Optional<Teacher> findByTeacherIdExternalIgnoreCase(String teacherIdExternal);

    List<Teacher> findByTeacherIdExternalIn(List<String> teacherIdExternals);

}
