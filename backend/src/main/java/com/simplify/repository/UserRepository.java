package com.simplify.repository;

import com.simplify.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Integer> {

    Optional<User> findByEmail(String email);

    @Query("SELECT u FROM User u WHERE LOWER(u.email) = LOWER(:email)")
    Optional<User> findByEmailIgnoreCase(@Param("email") String email);

    boolean existsByEmail(String email);

    @Query("SELECT CASE WHEN COUNT(u) > 0 THEN true ELSE false END FROM User u "
            + "WHERE LOWER(u.email) = LOWER(:email) AND (:excludeUserId IS NULL OR u.userId <> :excludeUserId)")
    boolean existsByEmailIgnoreCaseExcludingUserId(@Param("email") String email, @Param("excludeUserId") Integer excludeUserId);

    @Query("SELECT DISTINCT u FROM User u "
            + "LEFT JOIN FETCH u.roleAssignments ra "
            + "LEFT JOIN FETCH ra.role "
            + "ORDER BY u.email")
    List<User> findAllWithRoleAssignments();

    @Query("SELECT u FROM User u "
            + "LEFT JOIN FETCH u.roleAssignments ra "
            + "LEFT JOIN FETCH ra.role "
            + "WHERE u.userId = :userId")
    Optional<User> findByIdWithRoleAssignments(@Param("userId") Integer userId);
}
