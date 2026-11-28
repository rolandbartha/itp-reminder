package net.rolibrt.itp_reminder.display;

import lombok.Getter;
import lombok.Setter;

/**
 * A change from the header menus (one field) or from the Display section of the profile (all
 * fields). A field that is not in the form stays as it is.
 */
@Getter
@Setter
public class PreferencesForm {

    private String theme;
    private String lang;
    /**
     * The "New design" switch. The profile form also sends the marker field "_newDesign", so an
     * unchecked switch gives false; a form without the switch gives null.
     */
    private Boolean newDesign;
    private String returnTo;
}
