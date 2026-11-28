package net.rolibrt.itp_reminder.services;

import net.rolibrt.itp_reminder.models.Role;
import net.rolibrt.itp_reminder.models.WebUser;
import net.rolibrt.itp_reminder.repositories.WebUserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.userdetails.*;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
public class WebUserDetailsService implements UserDetailsService {

    @Autowired
    private WebUserRepository repository;
    @Autowired
    private SettingsService settingsService;

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        Optional<WebUser> optionalUser = repository.findByUsername(username);

        if (optionalUser.isEmpty()) {
            // DaoAuthenticationProvider turns this into BadCredentialsException, so an
            // unknown username gets the same message as a wrong password
            throw new UsernameNotFoundException("User not found");
        }

        WebUser user = optionalUser.get();
        if (user.isLocked() && !user.isAccountLocked(settingsService.getAccountLockDuration())) {
            // The lock time (setting account_lock_minutes) has run out: isAccountLocked() cleared it, so store that
            repository.save(user);
        }
        return User.builder()
                .username(user.getUsername())
                .password(user.getPassword())
                .roles(user.getRoles().stream().map(Role::toString).toArray(String[]::new))
                .accountLocked(user.isLocked())
                .disabled(user.isClosed())
                .build();
    }
}