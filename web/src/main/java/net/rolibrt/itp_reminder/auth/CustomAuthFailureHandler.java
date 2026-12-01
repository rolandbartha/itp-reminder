package net.rolibrt.itp_reminder.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import net.rolibrt.itp_reminder.services.AccountLocks;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;

@Component
public class CustomAuthFailureHandler implements AuthenticationFailureHandler {

    @Autowired
    private AccountLocks accountLocks;

    @Override
    public void onAuthenticationFailure(
            HttpServletRequest request,
            HttpServletResponse response,
            AuthenticationException exception)
            throws IOException {
        String username = request.getParameter("username"); // get username from login form
        // Count only wrong passwords. Attempts on a locked or closed account must not
        // add failures or move lockTime forward, or the lock never runs out.
        if (username != null && exception instanceof BadCredentialsException) {
            // Under a row lock, so parallel wrong passwords are all counted
            accountLocks.countFailedLogin(username);
        }

        // Decide redirect URL based on exception type
        String error = "bad_credentials";
        if (exception instanceof LockedException) {
            error = "locked";
        } else if (exception instanceof DisabledException) {
            error = "closed";
        }
        response.sendRedirect("/login?error=" + error);
    }
}

