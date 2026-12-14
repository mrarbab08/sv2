package com.simplify.repository;

import com.simplify.entity.UserRoleAssignment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface UserRoleAssignmentRepository extends JpaRepository<UserRoleAssignment, Integer> {

    /** True when any active assignment grants the role. Used to make the first-admin bootstrap one-time. */
    @Query("""
            SELECT CASE WHEN COUNT(ura) > 0 THEN true ELSE false END
            FROM UserRoleAssignment ura
            WHERE ura.isActive = true AND ura.role.roleName = :roleName
            """)
    boolean existsActiveByRoleName(@Param("roleName") String roleName);

    @Query("""
            SELECT ura FROM UserRoleAssignment ura JOIN FETCH ura.role
            WHERE ura.user.userId = :userId AND ura.isActive = true
            ORDER BY ura.userRoleAssignmentId ASC
            """)
    List<UserRoleAssignment> findActiveByUserId(Integer userId);

    @Query("""
            SELECT ura FROM UserRoleAssignment ura JOIN FETCH ura.role
            WHERE ura.userRoleAssignmentId = :assignmentId
              AND ura.user.userId = :userId
              AND ura.isActive = true
            """)
    Optional<UserRoleAssignment> findActiveByIdAndUserId(Integer assignmentId, Integer userId);

    List<UserRoleAssignment> findByUser_UserIdOrderByUserRoleAssignmentIdAsc(Integer userId);
}
