package net.rolibrt.itp_reminder.controllers;

import net.rolibrt.itp_reminder.display.Design;
import net.rolibrt.itp_reminder.display.DisplayPreferences;
import net.rolibrt.itp_reminder.display.Theme;
import net.rolibrt.itp_reminder.services.DataEntryService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.ui.ExtendedModelMap;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class HomeControllerTest {

    @Test
    void theListTheCountsAndTheSubtitleUseOneDay() {
        DataEntryService service = Mockito.mock(DataEntryService.class);
        when(service.getDueEntries(Mockito.any())).thenReturn(List.of());
        when(service.getReminderWindowEnd(Mockito.any())).thenAnswer(call -> call.<LocalDate>getArgument(0).plusDays(11));
        ExtendedModelMap model = new ExtendedModelMap();

        new HomeController(service).listEntries(new DisplayPreferences(Theme.LIGHT, Design.CLARITY), model);

        ArgumentCaptor<LocalDate> due = ArgumentCaptor.forClass(LocalDate.class);
        ArgumentCaptor<LocalDate> counts = ArgumentCaptor.forClass(LocalDate.class);
        ArgumentCaptor<LocalDate> windowEnd = ArgumentCaptor.forClass(LocalDate.class);
        verify(service).getDueEntries(due.capture());
        verify(service).getVehicleCounts(counts.capture());
        verify(service).getReminderWindowEnd(windowEnd.capture());
        // A request across midnight must not mix two days
        assertThat(counts.getValue()).isEqualTo(due.getValue());
        assertThat(windowEnd.getValue()).isEqualTo(due.getValue());
        assertThat(model.get("today")).isEqualTo(due.getValue());
        assertThat(model.get("reminderEnd")).isEqualTo(due.getValue().plusDays(11));
    }
}
