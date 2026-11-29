package net.rolibrt.itp_reminder.imports;

import java.util.Locale;

/**
 * A row of the vehicle sheet as read from the file.
 *
 * @param number the row number as Excel shows it (the header is row 1)
 * @param cells  the cells as text
 */
record SheetRow(int number, SheetCells cells) {

    /** The plate as written in the file, or null when the cell is empty. */
    String plate() {
        String tag = cells.getTag();
        return tag == null || tag.isBlank() ? null : tag.strip();
    }

    /** The plate for comparisons: the database compares plates without case and outer spaces. */
    static String plateKey(String plate) {
        return plate == null ? null : plate.strip().toUpperCase(Locale.ROOT);
    }
}
