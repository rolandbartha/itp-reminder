package net.rolibrt.itp_reminder.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;

@Component
public class CustomAuthFailureHandler implements AuthenticationFailureHandler {

    @Override
    public void onAuthenticationFailure(
            HttpServletRequest request,
            HttpServletResponse response,
            AuthenticationException exception)
            throws IOException {
        // A wrong password is counted already: LimitedTriesAuthenticationProvider takes the try before the check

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

