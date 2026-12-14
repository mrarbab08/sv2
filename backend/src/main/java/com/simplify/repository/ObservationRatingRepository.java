package com.simplify.repository;

import com.simplify.entity.ObservationRating;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface ObservationRatingRepository extends JpaRepository<ObservationRating, Integer> {

    List<ObservationRating> findByObservationIdIn(Collection<Integer> observationIds);

    List<ObservationRating> findByObservationId(Integer observationId);

    void deleteByObservationId(Integer observationId);
}
