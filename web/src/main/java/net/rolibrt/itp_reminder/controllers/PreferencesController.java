package net.rolibrt.itp_reminder.controllers;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import net.rolibrt.itp_reminder.display.Design;
import net.rolibrt.itp_reminder.display.DisplayCookies;
import net.rolibrt.itp_reminder.display.LocalRedirect;
import net.rolibrt.itp_reminder.display.PreferencesForm;
import net.rolibrt.itp_reminder.display.SupportedLocales;
import net.rolibrt.itp_reminder.display.Theme;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.LocaleResolver;
import org.springframework.web.servlet.view.RedirectView;

/** Saves the theme, the language and the design in this browser. Works with and without login. */
@Controller
public class PreferencesController {

    private final DisplayCookies cookies;
    private final LocaleResolver localeResolver;

    public PreferencesController(DisplayCookies cookies, LocaleResolver localeResolver) {
        this.cookies = cookies;
        this.localeResolver = localeResolver;
    }

    @PostMapping("/preferences")
    public RedirectView update(PreferencesForm form, HttpServletRequest request, HttpServletResponse response) {
        Theme.parse(form.getTheme()).ifPresent(theme -> cookies.write(response, theme));
        SupportedLocales.parse(form.getLang()).ifPresent(locale -> localeResolver.setLocale(request, response, locale));
        if (form.getNewDesign() != null) {
            cookies.write(response, form.getNewDesign() ? Design.CLARITY : Design.CLASSIC);
        }
        RedirectView back = new RedirectView(LocalRedirect.path(form.getReturnTo()), true);
        // The path comes from the browser: "{" and "}" in it are text, not template variables.
        back.setExpandUriTemplateVariables(false);
        return back;
    }
}
