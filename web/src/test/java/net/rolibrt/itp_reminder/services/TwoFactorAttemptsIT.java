package net.rolibrt.itp_reminder.services;

import com.warrenstrange.googleauth.GoogleAuthenticator;
import net.rolibrt.itp_reminder.models.Role;
import net.rolibrt.itp_reminder.models.WebUser;
import net.rolibrt.itp_reminder.repositories.WebUserRepository;
import net.rolibrt.itp_reminder.services.TwoFactorAttempts.Outcome;
import net.rolibrt.itp_reminder.support.IntegrationTest;
import net.rolibrt.itp_reminder.support.Parallel;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import static net.rolibrt.itp_reminder.services.AccountLocks.MAX_FAILED_TRIES;
import static org.assertj.core.api.Assertions.assertThat;

/** 2FA codes for one account that arrive at the same time: the row lock lets them in one by one. */
class TwoFactorAttemptsIT extends IntegrationTest {

    private static final GoogleAuthenticator AUTHENTICATOR_APP = new GoogleAuthenticator();
    private static final int REQUESTS = 2 * MAX_FAILED_TRIES;

    @Autowired
    private TwoFactorAttempts attempts;

    @Autowired
    private WebUserRepository users;

    private WebUser userWithTwoFactor() {
        WebUser user = data.user("maria", Role.MODERATOR);
        user.setSecret(AUTHENTICATOR_APP.createCredentials().getKey());
        user.setTwoFactorEnabled(true);
        return users.save(user);
    }

    private static Map<Outcome, Long> count(List<Outcome> outcomes) {
        return outcomes.stream().collect(Collectors.groupingBy(Function.identity(), Collectors.counting()));
    }

    @Test
    void parallelWrongCodesGetNoMoreTriesThanTheLimit() throws Exception {
        WebUser maria = userWithTwoFactor();
        // A code that is valid in no 30-second step the server accepts
        int wrongCode = (AUTHENTICATOR_APP.getTotpPassword(maria.getSecret()) + 500_000) % 1_000_000;

        List<Outcome> outcomes = Parallel.run(REQUESTS, () -> attempts.checkLoginCode(maria.getId(), wrongCode));

        assertThat(count(outcomes)).as("checked up to the limit, then no code checked").isEqualTo(Map.of(
                Outcome.INVALID, (long) MAX_FAILED_TRIES - 1,
                Outcome.NOW_LOCKED, 1L,
                Outcome.LOCKED, (long) REQUESTS - MAX_FAILED_TRIES));
        WebUser after = users.findById(maria.getId()).orElseThrow();
        assertThat(after.isLocked()).isTrue();
        assertThat(after.getFailed2FAAttempts()).isEqualTo(MAX_FAILED_TRIES);
    }

    @Test
    void parallelRequestsWithOneValidCodeLetOnlyOneIn() throws Exception {
        WebUser maria = userWithTwoFactor();
        int code = AUTHENTICATOR_APP.getTotpPassword(maria.getSecret());

        List<Outcome> outcomes = Parallel.run(REQUESTS, () -> attempts.checkLoginCode(maria.getId(), code));

        assertThat(count(outcomes)).isEqualTo(Map.of(Outcome.VALID, 1L, Outcome.CODE_USED, (long) REQUESTS - 1));
    }
}
