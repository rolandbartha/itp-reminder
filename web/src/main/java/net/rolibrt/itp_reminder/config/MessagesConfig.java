package net.rolibrt.itp_reminder.config;

import net.rolibrt.itp_reminder.display.PluralMessageSource;
import org.springframework.boot.autoconfigure.context.MessageSourceProperties;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.support.ResourceBundleMessageSource;

/**
 * The message source of the pages. Spring Boot makes a plain ResourceBundleMessageSource; this one
 * adds the Romanian plural rule (PluralMessageSource). With this bean Spring Boot's own message source
 * configuration steps back, so this class reads the spring.messages.* settings in its place.
 */
@Configuration
public class MessagesConfig {

    @Bean
    @ConfigurationProperties(prefix = "spring.messages")
    public MessageSourceProperties messageSourceProperties() {
        return new MessageSourceProperties();
    }

    /** As Spring Boot's MessageSourceAutoConfiguration, without spring.messages.common-messages. */
    @Bean
    public MessageSource messageSource(MessageSourceProperties properties) {
        ResourceBundleMessageSource messageSource = new PluralMessageSource();
        if (!properties.getBasename().isEmpty()) {
            messageSource.setBasenames(properties.getBasename().stream().map(String::trim).toArray(String[]::new));
        }
        if (properties.getEncoding() != null) {
            messageSource.setDefaultEncoding(properties.getEncoding().name());
        }
        messageSource.setFallbackToSystemLocale(properties.isFallbackToSystemLocale());
        if (properties.getCacheDuration() != null) {
            messageSource.setCacheMillis(properties.getCacheDuration().toMillis());
        }
        messageSource.setAlwaysUseMessageFormat(properties.isAlwaysUseMessageFormat());
        messageSource.setUseCodeAsDefaultMessage(properties.isUseCodeAsDefaultMessage());
        return messageSource;
    }
}
