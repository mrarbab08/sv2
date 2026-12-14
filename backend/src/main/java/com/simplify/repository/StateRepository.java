package com.simplify.repository;

import com.simplify.entity.State;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface StateRepository extends JpaRepository<State, Integer> {

    List<State> findAllByOrderByStateCodeAsc();

    List<State> findByIsActiveTrueOrderByStateCodeAsc();

    boolean existsByStateCode(String stateCode);
}
