package net.rolibrt.itp_reminder.models;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import net.rolibrt.itp_reminder.utils.RoleSetConverter;
import org.hibernate.annotations.DynamicUpdate;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.time.Instant;
import java.time.LocalDate;
import java.time.Duration;
import java.util.*;
import java.util.stream.Collectors;

@Entity
// An UPDATE writes only the columns that changed since the user was read. A controller (open-in-view keeps the
// user it read) that changes, for example, the email thus does not write an old lock or failed-try count back
// over a newer one. The lock and the counts change only under the row lock (AccountLocks.lockRow), also an
// admin's lock or unlock (AccountLocks.setLockedByAdmin).
@DynamicUpdate
@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
@Table(name = "web_user")
public class WebUser {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(unique = true, nullable = false)
    private String username;
    @Column(unique = true)
    private String email;
    private String password;
    @Convert(converter = RoleSetConverter.class)
    private List<Role> roles = new ArrayList<>();
    private LocalDate createdAt;
    private LocalDate lastLogin;
    private boolean closed, locked;
    private int failedLoginAttempts = 0;
    private Instant lockTime;

    private boolean twoFactorEnabled;
    private String secret;
    private int failed2FAAttempts;

    public String getRoleList() {
        return roles.stream().map(Role::toString).collect(Collectors.joining(","));
    }

    public Collection<? extends GrantedAuthority> getAuthorities() {
        return roles.stream()
                .map(role -> new SimpleGrantedAuthority("ROLE_" + role.toString()))
                .toList();
    }

    // An automatic lock (lockTime set) ends after lockDuration; an admin lock (no lockTime) stays.
    public boolean isAccountLocked(Duration lockDuration) {
        if (locked) {
            if (lockTime != null && lockTime.plus(lockDuration).isBefore(Instant.now())) {
                locked = false;
                failedLoginAttempts = 0;
                failed2FAAttempts = 0;
                lockTime = null;
                return false;
            }
            return true;
        }
        return false;
    }
}