package net.rolibrt.itp_reminder.controllers;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import net.rolibrt.itp_reminder.components.AppVariables;
import net.rolibrt.itp_reminder.models.WebUser;
import net.rolibrt.itp_reminder.repositories.WebUserRepository;
import net.rolibrt.itp_reminder.services.SettingsService;
import net.rolibrt.itp_reminder.services.TrustedDeviceService;
import net.rolibrt.itp_reminder.services.TwoFactorAttempts;
import net.rolibrt.itp_reminder.services.TwoFactorAttempts.Outcome;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.Principal;
import java.time.Duration;
import java.util.Optional;

@Controller
@RequestMapping("/2fa")
public class TOTPController {
    private static final Logger logger = LoggerFactory.getLogger(TOTPController.class);
    @Autowired
    private WebUserRepository userRepository;
    @Autowired
    private TwoFactorAttempts twoFactorAttempts;
    @Autowired
    private TrustedDeviceService trustedDeviceService;
    @Autowired
    private SettingsService settingsService;
    @Autowired
    private AppVariables appVariables;

    @GetMapping("/enter-code")
    public String showVerifyPage(Model model) {
        model.addAttribute("trustedDays", settingsService.getInt("trusted_device_time", 7));
        return "2fa/enter-code";
    }

    @PostMapping("/enter-code")
    public String verify(@RequestParam("code") String code,
                         @RequestParam(required = false) boolean trustDevice,
                         Principal principal,
                         HttpServletRequest request,
                         HttpServletResponse response,
                         RedirectAttributes redirectAttributes) {
        if (principal == null || principal.getName() == null) {
            redirectAttributes.addFlashAttribute("error", "twofa.error.notAuthenticated");
            return "redirect:/login";
        }
        Optional<WebUser> optionalUser = userRepository.findByUsername(principal.getName());
        if (optionalUser.isEmpty()) {
            redirectAttributes.addFlashAttribute("error", "twofa.error.userNotFound");
            return "redirect:/login";
        }
        int verificationCode;
        try {
            verificationCode = Integer.parseInt(code); // Or @RequestParam
        } catch (NumberFormatException e) {
            redirectAttributes.addFlashAttribute("error", "twofa.error.codeFormat");
            return "redirect:/2fa/enter-code";
        }
        WebUser user = optionalUser.get();
        Outcome outcome = twoFactorAttempts.checkLoginCode(user.getId(), verificationCode);
        if (outcome != Outcome.VALID) {
            return refused(outcome, "redirect:/2fa/enter-code", request, redirectAttributes);
        }
        // The valid result is committed: only now the session passes 2FA and the device becomes trusted
        request.getSession().setAttribute("TWO_FACTOR_AUTHENTICATED", true);
        if (trustDevice) {
            Duration duration = Duration.ofDays(settingsService.getInt("trusted_device_time", 7));
            String token = trustedDeviceService.createToken(request, user.getId(), duration);
            ResponseCookie cookie = ResponseCookie.from("trusted_device", token)
                    .httpOnly(true)
                    .secure(appVariables.isProduction())
                    .path("/")
                    .maxAge(duration)
                    .sameSite("Strict")
                    .build();
            response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
        }
        return "redirect:/home";
    }

    /**
     * The answer to a code that was not accepted. A locked or closed account gets no more tries: its session
     * ends and the user sees the locked or closed page, as TrafficFilter does for the other pages.
     * TrafficFilter lets /2fa through, so this controller does it.
     */
    private static String refused(Outcome outcome, String page, HttpServletRequest request,
                                  RedirectAttributes redirectAttributes) {
        return switch (outcome) {
            case LOCKED, NOW_LOCKED -> endSession(request, "redirect:/error/account-locked");
            case CLOSED -> endSession(request, "redirect:/error/account-closed");
            case CODE_USED -> {
                redirectAttributes.addFlashAttribute("error", "twofa.error.codeUsed");
                yield page;
            }
            case INVALID -> {
                redirectAttributes.addFlashAttribute("error", "twofa.error.invalidCode");
                yield page;
            }
            case VALID -> throw new IllegalArgumentException("A valid code is not refused");
        };
    }

    private static String endSession(HttpServletRequest request, String page) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        SecurityContextHolder.clearContext();
        return page;
    }

    @PostMapping("/enable")
    public String enable(@RequestParam("code") String code,
                         Principal principal,
                         HttpServletRequest request,
                         RedirectAttributes redirectAttributes) {
        if (principal == null || principal.getName() == null) {
            redirectAttributes.addFlashAttribute("error", "twofa.error.notAuthenticated");
            return "redirect:/login";
        }
        Optional<WebUser> optionalUser = userRepository.findByUsername(principal.getName());
        if (optionalUser.isEmpty()) {
            redirectAttributes.addFlashAttribute("error", "twofa.error.userNotFound");
            return "redirect:/login";
        }
        int verificationCode;
        try {
            verificationCode = Integer.parseInt(code); // Or @RequestParam
        } catch (NumberFormatException e) {
            redirectAttributes.addFlashAttribute("error", "twofa.error.codeFormat");
            return "redirect:/profile";
        }
        WebUser user = optionalUser.get();
        Outcome outcome = twoFactorAttempts.enable(user.getId(), verificationCode);
        logger.info("Enabling 2FA for user {}: {}", user.getUsername(), outcome);
        if (outcome != Outcome.VALID) {
            return refused(outcome, "redirect:/profile", request, redirectAttributes);
        }
        request.getSession().setAttribute("TWO_FACTOR_AUTHENTICATED", true);
        redirectAttributes.addFlashAttribute("success", "twofa.enabled");
        return "redirect:/profile";
    }

    @PostMapping("/disable")
    public String disable(@RequestParam("code") String code,
                          Principal principal,
                          HttpServletRequest request,
                          RedirectAttributes redirectAttributes) {
        if (principal == null || principal.getName() == null) {
            redirectAttributes.addFlashAttribute("error", "twofa.error.notAuthenticated");
            return "redirect:/login";
        }

        Optional<WebUser> optionalUser = userRepository.findByUsername(principal.getName());

        if (optionalUser.isEmpty()) {
            redirectAttributes.addFlashAttribute("error", "twofa.error.userNotFound");
            return "redirect:/login";
        }
        int verificationCode;
        try {
            verificationCode = Integer.parseInt(code); // Or @RequestParam
        } catch (NumberFormatException e) {
            redirectAttributes.addFlashAttribute("error", "twofa.error.codeFormat");
            return "redirect:/profile";
        }

        WebUser user = optionalUser.get();
        Outcome outcome = twoFactorAttempts.disable(user.getId(), verificationCode);
        logger.info("Disabling 2FA for user {}: {}", user.getUsername(), outcome);
        if (outcome != Outcome.VALID) {
            return refused(outcome, "redirect:/profile", request, redirectAttributes);
        }
        request.getSession().removeAttribute("TWO_FACTOR_AUTHENTICATED");
        redirectAttributes.addFlashAttribute("success", "twofa.disabled");
        return "redirect:/profile";
    }
}
