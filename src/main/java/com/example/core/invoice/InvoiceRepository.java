package com.example.core.invoice;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface InvoiceRepository extends JpaRepository<Invoice, Long> {

    @Query("select i.invoice from InvoiceItem i where i.order.id = :orderId")
    Optional<Invoice> findByOrderId(@Param("orderId") Long orderId);

    List<Invoice> findByInvoiceMonth(String invoiceMonth);

    long countByInvoiceMonth(String invoiceMonth);
}
