package com.example.core.closing;

import com.example.core.common.BusinessException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.YearMonth;
import java.time.format.DateTimeParseException;

@Controller
public class ClosingController {

    private final MonthlyClosingRepository closings;
    private final ClosingService closingService;

    public ClosingController(MonthlyClosingRepository closings, ClosingService closingService) {
        this.closings = closings;
        this.closingService = closingService;
    }

    @GetMapping("/closing")
    public String index(Authentication authentication, Model model) {
        model.addAttribute("canClose", authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_ADMIN")));
        model.addAttribute("closings", closings.findAllByOrderByTargetMonthDesc());
        model.addAttribute("currentMonth", YearMonth.now().toString());
        return "closing/index";
    }

    @PostMapping("/closing/run")
    @PreAuthorize("hasRole('ADMIN')")
    public String run(@RequestParam String month, Authentication authentication, RedirectAttributes flash) {
        try {
            if (!month.matches("[0-9]{4}-[0-9]{2}")) {
                throw new BusinessException("対象月を yyyy-MM 形式で入力してください");
            }
            MonthlyClosing closing = closingService.close(YearMonth.parse(month), authentication.getName());
            flash.addFlashAttribute("message", "%s は締め済みです（対象 %d 件）"
                    .formatted(closing.getTargetMonth(), closing.getTargetCount()));
        } catch (DateTimeParseException ex) {
            flash.addFlashAttribute("error", "対象月を yyyy-MM 形式で入力してください");
        } catch (BusinessException ex) {
            flash.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/closing";
    }
}
