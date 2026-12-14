package com.simplify.repository;

import com.simplify.entity.ObservationSetting;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ObservationSettingRepository extends JpaRepository<ObservationSetting, Integer> {
}
