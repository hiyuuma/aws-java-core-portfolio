package com.example.core.stock;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class StockController {

    private final StockRepository stocks;

    public StockController(StockRepository stocks) {
        this.stocks = stocks;
    }

    @GetMapping("/stocks")
    public String list(Model model) {
        model.addAttribute("stocks", stocks.findAllWithProducts());
        return "stocks/list";
    }
}
