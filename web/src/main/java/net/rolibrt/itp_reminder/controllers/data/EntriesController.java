package net.rolibrt.itp_reminder.controllers.data;

import com.alibaba.excel.EasyExcel;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import net.rolibrt.itp_reminder.dtos.DataEntryCSV;
import net.rolibrt.itp_reminder.dtos.DataEntryDto;
import net.rolibrt.itp_reminder.display.DisplayPreferences;
import net.rolibrt.itp_reminder.dtos.DataEntryListDto;
import net.rolibrt.itp_reminder.dtos.DataEntrySearchDto;
import net.rolibrt.itp_reminder.imports.ImportProblem;
import net.rolibrt.itp_reminder.imports.ImportResult;
import net.rolibrt.itp_reminder.imports.VehicleImportService;
import net.rolibrt.itp_reminder.models.*;
import net.rolibrt.itp_reminder.services.DataEntryService;
import net.rolibrt.itp_reminder.services.WebUserService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.security.Principal;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

@Controller
@RequestMapping("/entries")
public class EntriesController {
    private static final Logger logger = LoggerFactory.getLogger(EntriesController.class);

    /** The import page lists this many problems; a longer list only gives the number of the others. */
    static final int SHOWN_IMPORT_PROBLEMS = 100;

    private final DataEntryService dataEntryService;
    private final WebUserService webUserService;
    private final VehicleImportService vehicleImportService;

    @Autowired
    public EntriesController(DataEntryService dataEntryService, WebUserService webUserService,
                             VehicleImportService vehicleImportService) {
        this.dataEntryService = dataEntryService;
        this.webUserService = webUserService;
        this.vehicleImportService = vehicleImportService;
    }

    @GetMapping("/search")
    public String listSearchEntries(@ModelAttribute("search") DataEntrySearchDto search,
                                    @ModelAttribute("display") DisplayPreferences display, Model model) {
        return showList(search, display, model);
    }

    @GetMapping
    public String listEntries(@ModelAttribute("display") DisplayPreferences display, Model model) {
        return showList(new DataEntrySearchDto(), display, model);
    }

    private String showList(DataEntrySearchDto search, DisplayPreferences display, Model model) {
        int reminderDays = dataEntryService.getReminderWindow();
        Page<DataEntryListDto> page = dataEntryService.searchDataEntries(search)
                .map(entry -> new DataEntryListDto(entry, reminderDays));
        model.addAttribute("page", page);
        model.addAttribute("search", search);
        if (display.clarity()) {
            // The numbers on the status chips (All, Expiring, Expired, Valid)
            model.addAttribute("counts", dataEntryService.getVehicleCounts());
        }
        return "entries/list";
    }

    @GetMapping("/add")
    public String showAddForm(Model model) {
        // Most vehicles are added on the day of their inspection
        DataEntryDto entry = new DataEntryDto();
        entry.setDate(LocalDate.now());
        model.addAttribute("entry", entry);
        return "entries/add"; // templates/entries/add.html
    }

    @PostMapping("/add")
    public String addEntry(@ModelAttribute("entry") @Valid DataEntryDto entry,
                           BindingResult result, Model model, Principal principal) {
        if (entry.getPhone() == null || entry.getPhone().isBlank()) {
            result.rejectValue("phone", "entry.phone.required", "A phone number is required!");
        }
        if (entry.getTag() == null || entry.getTag().isBlank()) {
            result.rejectValue("tag", "entry.tag.required", "A tag is required!");
        }
        // A date that Spring cannot read (2026-02-30) is null too, but has its own message: typeMismatch.entry.date
        if (entry.getDate() == null && !result.hasFieldErrors("date")) {
            result.rejectValue("date", "entry.date.required", "A date is required!");
        }
        if (result.hasErrors()) {
            result.getAllErrors().forEach(error ->
                    logger.warn("Add Validation error: {}", error.getDefaultMessage()));
            model.addAttribute("entry", entry);
            return "entries/add";
        }
        WebUser user = webUserService.findByUsername(principal.getName()).orElseThrow();
        DataEntry dataEntry = dataEntryService.findByTag(entry.getTag()).orElse(null);
        if (dataEntry == null) {
            dataEntry = new DataEntry();
            dataEntry.setTag(entry.getTag());
        } else if (!entry.getDate().equals(dataEntry.getDate())) {
            // A new inspection date starts a new reminder cycle
            dataEntry.setReminded(false);
        }
        dataEntry.setPhone(entry.getPhone());
        dataEntry.setDate(entry.getDate());
        dataEntry.setDuration(Math.min(DataEntry.MAX_DURATION, Math.max(entry.getDuration(), DataEntry.MIN_DURATION)));
        dataEntry.setCreatedBy(user);
        dataEntry.setDetails(entry.getDetails());
        dataEntryService.save(dataEntry);
        return "redirect:/entries";
    }

    @GetMapping("/edit/{id}")
    public String showEditForm(@PathVariable Long id, Model model) {
        Optional<DataEntry> optionalEntry = dataEntryService.getEntryById(id);
        if (optionalEntry.isEmpty()) {
            return "redirect:/entries?error=notfound";
        }
        DataEntry entry = optionalEntry.get();
        DataEntryDto dataEntryDto = new DataEntryDto(entry);
        model.addAttribute("entry", dataEntryDto);
        model.addAttribute("entryId", id);
        return "entries/edit"; // templates/entries/edit.html
    }

    @PostMapping("/edit/{id}")
    public String updateEntry(@PathVariable Long id, @ModelAttribute("entry") @Valid DataEntryDto entry,
                              BindingResult result, Model model) {
        if (entry.getPhone() == null || entry.getPhone().isBlank()) {
            result.rejectValue("phone", "entry.phone.required", "A phone number is required!");
        }
        if (entry.getTag() == null || entry.getTag().isBlank()) {
            result.rejectValue("tag", "entry.tag.required", "A tag is required!");
        }
        if (result.hasErrors()) {
            result.getAllErrors().forEach(error ->
                    logger.warn("Edit Validation error: {}", error.getDefaultMessage()));
            model.addAttribute("entry", entry);
            model.addAttribute("entryId", id);
            return "entries/edit";
        }
        Optional<DataEntry> optionalEntry = dataEntryService.getEntryById(id);
        if (optionalEntry.isEmpty()) {
            return "redirect:/entries?error=notfound";
        }
        DataEntry dataEntry = optionalEntry.get();
        dataEntry.setPhone(entry.getPhone());
        if (!dataEntry.getTag().equals(entry.getTag())) {
            if (dataEntryService.findByTag(entry.getTag()).isPresent()) {
                result.rejectValue("tag", "entry.tag.taken", "Tag already registered!");
                model.addAttribute("entryId", id);
                return "entries/edit";
            }
            dataEntry.setTag(entry.getTag());
        }
        if (entry.getDate() != null) {
            dataEntry.setDate(entry.getDate());
        }
        dataEntry.setDuration(Math.min(DataEntry.MAX_DURATION, Math.max(entry.getDuration(), DataEntry.MIN_DURATION)));
        dataEntry.setReminded(entry.isReminded());
        dataEntry.setDetails(entry.getDetails());
        dataEntryService.save(dataEntry);
        return "redirect:/entries";
    }

    @PostMapping("/delete/{id}")
    public String deleteEntry(@PathVariable Long id) {
        dataEntryService.delete(id);
        return "redirect:/entries";
    }

    @PostMapping("/export")
    public void exportEntries(@RequestParam(required = false) List<Long> ids, HttpServletResponse response) throws Exception {
        List<DataEntryCSV> dataEntries = ids == null ? List.of()
                : dataEntryService.findAllById(ids).stream().map(DataEntryCSV::new).toList();
        if (dataEntries.isEmpty()) {
            // Nothing selected, or the vehicles are gone: back to the list, not an error page
            response.sendRedirect("/entries");
            return;
        }
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setCharacterEncoding("UTF-8");
        response.setHeader("Content-Disposition", "attachment; filename=\"exported-selected-entries.xlsx\"");
        EasyExcel.write(response.getOutputStream(), DataEntryCSV.class)
                .sheet("Entries")
                .doWrite(dataEntries);
    }

    @PostMapping("/export-all")
    public void exportAllEntries(HttpServletResponse response) throws Exception {
        List<DataEntryCSV> dataEntries = dataEntryService.findAll().stream().map(DataEntryCSV::new).toList();
        if (dataEntries.isEmpty()) return;
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setCharacterEncoding("UTF-8");
        response.setHeader("Content-Disposition", "attachment; filename=\"exported-all-entries.xlsx\"");
        EasyExcel.write(response.getOutputStream(), DataEntryCSV.class)
                .sheet("Entries")
                .doWrite(dataEntries);
    }

    @PostMapping("/import")
    public String importEntries(@RequestParam("file") MultipartFile file, Model model) throws IOException {
        ImportResult result = file.isEmpty() ? ImportResult.emptyFile() : vehicleImportService.importFile(file.getInputStream());
        if (result.wasApplied()) {
            return "redirect:/entries";
        }
        List<ImportProblem> problems = result.problems();
        model.addAttribute("problems", problems.subList(0, Math.min(problems.size(), SHOWN_IMPORT_PROBLEMS)));
        model.addAttribute("moreProblems", Math.max(0, problems.size() - SHOWN_IMPORT_PROBLEMS));
        // The display menus return to this address after a change; there is no GET /entries/import
        model.addAttribute("returnTo", "/entries");
        // Status 200, as the vehicle form with validation errors: the page is the normal answer
        return "entries/import-problems";
    }
}