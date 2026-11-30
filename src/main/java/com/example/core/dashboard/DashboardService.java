package com.example.core.dashboard;

import com.example.core.order.Order;
import com.example.core.order.OrderRepository;
import com.example.core.order.OrderStatus;
import com.example.core.stock.Stock;
import com.example.core.stock.StockRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Service
@Transactional(readOnly = true)
public class DashboardService {

    private final OrderRepository orderRepository;
    private final StockRepository stockRepository;

    public DashboardService(OrderRepository orderRepository, StockRepository stockRepository) {
        this.orderRepository = orderRepository;
        this.stockRepository = stockRepository;
    }

    public long countTodaysOrders() {
        return orderRepository.countByOrderDate(LocalDate.now());
    }

    public long countAllocatingOrders() {
        return orderRepository.countByStatus(OrderStatus.ALLOCATING);
    }

    public long countAllocatedOrders() {
        return orderRepository.countByStatus(OrderStatus.ALLOCATED);
    }

    public BigDecimal sumUnbilledAmount() {
        return orderRepository.sumTotalAmountByStatus(OrderStatus.SHIPPED);
    }

    public List<Stock> findStockAlerts() {
        return stockRepository.findStockAlerts();
    }

    public List<Order> findRecentOrders() {
        return orderRepository.findTop5ByOrderByOrderDateDescIdDesc();
    }
}
