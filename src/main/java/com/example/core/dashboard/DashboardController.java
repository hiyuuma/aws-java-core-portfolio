package com.example.core.dashboard;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class DashboardController {

    private final DashboardService dashboardService;

    public DashboardController(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @GetMapping("/")
    public String index(Model model) {
        model.addAttribute("todaysOrderCount", dashboardService.countTodaysOrders());
        model.addAttribute("allocatingCount", dashboardService.countAllocatingOrders());
        model.addAttribute("allocatedCount", dashboardService.countAllocatedOrders());
        model.addAttribute("unbilledAmount", dashboardService.sumUnbilledAmount());
        model.addAttribute("stockAlerts", dashboardService.findStockAlerts());
        model.addAttribute("recentOrders", dashboardService.findRecentOrders());
        return "dashboard/index";
    }
}
