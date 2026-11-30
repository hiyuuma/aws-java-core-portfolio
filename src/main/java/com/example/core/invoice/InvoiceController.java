package com.example.core.invoice;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class InvoiceController {

    private final InvoiceRepository invoices;

    public InvoiceController(InvoiceRepository invoices) {
        this.invoices = invoices;
    }

    @GetMapping("/invoices")
    public String list(Model model) {
        model.addAttribute("invoices", invoices.findAll(Sort.by(Sort.Direction.DESC, "invoiceMonth", "id")));
        return "invoices/list";
    }
}
