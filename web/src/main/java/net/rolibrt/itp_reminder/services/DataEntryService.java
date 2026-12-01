package net.rolibrt.itp_reminder.services;

import net.rolibrt.itp_reminder.models.DataEntry;
import net.rolibrt.itp_reminder.dtos.DataEntryListDto;
import net.rolibrt.itp_reminder.dtos.DataEntrySearchDto;
import net.rolibrt.itp_reminder.dtos.VehicleCounts;
import net.rolibrt.itp_reminder.models.WebUser;
import net.rolibrt.itp_reminder.repositories.DataEntryRepository;
import net.rolibrt.itp_reminder.utils.ListPages;
import net.rolibrt.itp_reminder.utils.ListSort;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class DataEntryService {

    /** The columns the vehicle list may be sorted by. */
    private static final Set<String> SORTABLE = Set.of("id", "tag", "phone", "date", "expiryDate", "reminded", "duration");

    private final DataEntryRepository dataEntryRepository;
    private final SettingsService settingsService;

    @Autowired
    public DataEntryService(DataEntryRepository dataEntryRepository, SettingsService settingsService) {
        this.dataEntryRepository = dataEntryRepository;
        this.settingsService = settingsService;
    }

    public int getReminderDays() {
        return settingsService.getInt("reminder_days", 10);
    }

    /** The page of the search; a page after the last one gives the last page (see ListPages). */
    public Page<DataEntry> searchDataEntries(DataEntrySearchDto search) {
        Sort sort = ListSort.of(search.getSortBy(), search.getDirection(), SORTABLE);
        Specification<DataEntry> filter = DataEntrySearchDto.filter(search, LocalDate.now(), getReminderWindow());
        Page<DataEntry> page = ListPages.find(search.getPage(), search.getSize(), sort,
                pageable -> dataEntryRepository.findAll(filter, pageable));
        if (page.getNumber() + 1 < search.getPage()) {
            // The forms of the list send the page again: the page that is shown
            search.setPage(page.getNumber() + 1);
        }
        return page;
    }

    public VehicleCounts getVehicleCounts() {
        return getVehicleCounts(LocalDate.now());
    }

    /** The counts as on {@code today}; a page passes one day to all its calls, also across midnight. */
    public VehicleCounts getVehicleCounts(LocalDate today) {
        return dataEntryRepository.countVehicles(today, getReminderWindowEnd(today));
    }

    /**
     * The reminder window in days as Home and the phone API use it: the reminder_days setting plus
     * one. A vehicle is "due" (and its days-left pill is amber) when it expires at most this many days
     * from today. The pages use the same value, so Home and the vehicle list always agree.
     */
    public int getReminderWindow() {
        return getReminderDays() + 1;
    }

    /** The last expiry day inside the reminder window: {@code today} plus {@link #getReminderWindow()} days. */
    public LocalDate getReminderWindowEnd(LocalDate today) {
        return today.plusDays(getReminderWindow());
    }

    public List<DataEntryListDto> getDueEntries() {
        return getDueEntries(LocalDate.now());
    }

    /** The vehicles to remind as on {@code today} (Home and the phone API). */
    public List<DataEntryListDto> getDueEntries(LocalDate today) {
        int reminderWindow = getReminderWindow();
        return dataEntryRepository.findDue(reminderWindow, today).stream()
                .map(entry -> new DataEntryListDto(entry, reminderWindow))
                .collect(Collectors.toList());
    }

    @Transactional
    public int updateSomeFieldForEntries(Set<Long> ids, boolean newValue) {
        return dataEntryRepository.updateRemindedByIds(newValue, newValue ? Instant.now() : null, ids);
    }

    public List<DataEntry> findAll() {
        return dataEntryRepository.findAll();
    }

    public List<DataEntry> findAllById(List<Long> ids) {
        return dataEntryRepository.findAllById(ids);
    }

    public List<DataEntry> getEntriesByUser(WebUser user) {
        return dataEntryRepository.findByCreatedBy(user);
    }

    public List<DataEntry> findByPhone(String phone) {
        return dataEntryRepository.findByPhone(phone);
    }

    public Optional<DataEntry> findByTag(String tag) {
        return dataEntryRepository.findByTag(tag);
    }

    public Optional<DataEntry> getEntryById(Long id) {
        return dataEntryRepository.findById(id);
    }

    public void save(DataEntry entry) {
        dataEntryRepository.save(entry);
    }
    public void saveAll(List<DataEntry> entry) {
        dataEntryRepository.saveAll(entry);
    }

    public void delete(Long id) {
        dataEntryRepository.deleteById(id);
    }
}
