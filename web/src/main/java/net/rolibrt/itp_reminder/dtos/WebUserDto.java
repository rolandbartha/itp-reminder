package net.rolibrt.itp_reminder.dtos;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import net.rolibrt.itp_reminder.models.Role;

import java.util.List;

@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class WebUserDto {

    @NotBlank
    private String username;

    private String password;

    private String email;

    private boolean closed, locked;

    /**
     * The Locked switch as the edit form showed it. The lock changes only when the admin moved the switch:
     * the account can lock while the form is open, and a save of other fields must not open that lock.
     * Null (not sent, a form from before this field): locked=true locks, locked=false keeps the lock as it is.
     */
    private Boolean wasLocked;

    private List<Role> roles;
}
