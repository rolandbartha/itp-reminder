package net.rolibrt.itp_reminder.controllers;

import net.rolibrt.itp_reminder.display.DisplayPreferences;
import net.rolibrt.itp_reminder.dtos.DataEntryListDto;
import net.rolibrt.itp_reminder.services.DataEntryService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestMapping;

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
        List<DataEntryListDto> entries = dataEntryService.getDueEntries();
        if (display.clarity()) {
            // The new design shows the most urgent vehicle first, with the counts on top.
            entries = entries.stream().sorted(Comparator.comparing(DataEntryListDto::getExpiry)).toList();
            model.addAttribute("counts", dataEntryService.getVehicleCounts());
            model.addAttribute("reminderDays", dataEntryService.getReminderDays());
        }
        model.addAttribute("entries", entries);
        return "home";
    }
}
