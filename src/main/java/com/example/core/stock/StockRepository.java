package com.example.core.stock;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface StockRepository extends JpaRepository<Stock, Long> {

    List<Stock> findByProductId(Long productId);

    Optional<Stock> findFirstByProductIdOrderByWarehouseCodeAsc(Long productId);

    @Query("select s from Stock s join fetch s.product p order by p.productCode, s.warehouseCode")
    List<Stock> findAllWithProducts();

    @Query("select s from Stock s join fetch s.product where s.quantity < s.safetyStock order by s.warehouseCode, s.product.productCode")
    List<Stock> findStockAlerts();
}
