package com.example.core.stock;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface StockRepository extends JpaRepository<Stock, Long> {

    @Query("select s from Stock s join fetch s.product where s.quantity < s.safetyStock order by s.warehouseCode, s.product.productCode")
    List<Stock> findStockAlerts();
}
