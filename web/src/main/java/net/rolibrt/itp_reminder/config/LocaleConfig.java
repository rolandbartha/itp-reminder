package net.rolibrt.itp_reminder.config;

import net.rolibrt.itp_reminder.components.AppVariables;
import net.rolibrt.itp_reminder.display.SupportedLocales;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.LocaleResolver;
import org.springframework.web.servlet.i18n.CookieLocaleResolver;

import java.time.Duration;

@Configuration
public class LocaleConfig {

    /**
     * The page language: the "lang" cookie that the language menu sets, else the best supported
     * language of the browser (the device language), else English.
     */
    @Bean
    public LocaleResolver localeResolver(AppVariables appVariables) {
        CookieLocaleResolver resolver = new CookieLocaleResolver("lang");
        resolver.setCookieMaxAge(Duration.ofDays(365));
        resolver.setCookieHttpOnly(true);
        resolver.setCookieSecure(appVariables.isProduction());
        resolver.setDefaultLocaleFunction(SupportedLocales::fromBrowser);
        // "lang" is a common cookie name: a value that does not parse (for example from another app
        // on the same host) must fall back to the browser language, not break every page.
        resolver.setRejectInvalidCookies(false);
        return resolver;
    }
}
