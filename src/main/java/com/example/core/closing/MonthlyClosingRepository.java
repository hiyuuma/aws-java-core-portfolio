package com.example.core.closing;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface MonthlyClosingRepository extends JpaRepository<MonthlyClosing, Long> {

    Optional<MonthlyClosing> findByTargetMonth(String targetMonth);

    boolean existsByTargetMonth(String targetMonth);

    List<MonthlyClosing> findAllByOrderByTargetMonthDesc();
}
