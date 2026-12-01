package net.rolibrt.itp_reminder.models;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class WebUserTest {

    @Test
    void rolesBecomeSpringSecurityAuthorities() {
        WebUser user = new WebUser();
        user.setRoles(List.of(Role.ADMIN, Role.MODERATOR));

        assertThat(user.getAuthorities()).extracting("authority").containsExactly("ROLE_ADMIN", "ROLE_MODERATOR");
        assertThat(user.getRoleList()).isEqualTo("ADMIN,MODERATOR");
    }

    @Test
    void aNewUserIsNotLocked() {
        assertThat(new WebUser().isAccountLocked(Duration.ofMinutes(15))).isFalse();
    }
}
