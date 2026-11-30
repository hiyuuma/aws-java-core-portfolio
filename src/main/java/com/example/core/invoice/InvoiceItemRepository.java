package com.example.core.invoice;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface InvoiceItemRepository extends JpaRepository<InvoiceItem, Long> {

    Optional<InvoiceItem> findByOrderId(Long orderId);

    List<InvoiceItem> findByInvoice_InvoiceMonth(String invoiceMonth);
}
