package net.rolibrt.itp_reminder.imports;

import net.rolibrt.itp_reminder.dtos.DataEntryCSV;

import java.util.Locale;

/**
 * A row of the vehicle sheet that could be read.
 *
 * @param number  the row number as Excel shows it (the header is row 1)
 * @param vehicle the values of the row
 */
record SheetRow(int number, DataEntryCSV vehicle) {

    /** The plate as written in the file, or null when the cell is empty. */
    String plate() {
        String tag = vehicle.getTag();
        return tag == null || tag.isBlank() ? null : tag.strip();
    }

    /** The plate for comparisons: the database compares plates without case and outer spaces. */
    static String plateKey(String plate) {
        return plate == null ? null : plate.strip().toUpperCase(Locale.ROOT);
    }
}
