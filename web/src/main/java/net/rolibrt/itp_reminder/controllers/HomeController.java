package net.rolibrt.itp_reminder.controllers;

import net.rolibrt.itp_reminder.display.DisplayPreferences;
import net.rolibrt.itp_reminder.dtos.DataEntryListDto;
import net.rolibrt.itp_reminder.services.DataEntryService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestMapping;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;

@Controller
@RequestMapping("/home")
public class HomeController {

    private final DataEntryService dataEntryService;

    public HomeController(DataEntryService dataEntryService) {
        this.dataEntryService = dataEntryService;
    }

    @GetMapping
    public String listEntries(@ModelAttribute("display") DisplayPreferences display, Model model) {
        // One day for the whole page: a request across midnight must not mix two days
        LocalDate today = LocalDate.now();
        List<DataEntryListDto> entries = dataEntryService.getDueEntries(today);
        if (display.clarity()) {
            // The new design shows the most urgent vehicle first, with the counts on top.
            entries = entries.stream().sorted(Comparator.comparing(DataEntryListDto::getExpiry)).toList();
            model.addAttribute("counts", dataEntryService.getVehicleCounts(today));
            model.addAttribute("today", today);
            // The last expiry day that the list and the "expiring" counts include (reminder_days + 1
            // days from today), so the subtitle tells the real range.
            model.addAttribute("reminderEnd", dataEntryService.getReminderWindowEnd(today));
        }
        model.addAttribute("entries", entries);
        return "home";
    }
}
