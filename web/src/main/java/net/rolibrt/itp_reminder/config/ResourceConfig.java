package net.rolibrt.itp_reminder.config;

import jakarta.servlet.DispatcherType;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.ResourceUrlEncodingFilter;
import org.springframework.web.servlet.resource.VersionResourceResolver;

import java.time.Duration;

/**
 * Static files. CSS, JavaScript, images and WebJars get a hash of their content in the URL
 * ({@code /css/style-<md5>.css}), so browsers can keep them for a year and still load a changed
 * file at once. Pages ask for the plain URL ({@code th:href="@{/css/style.css}"}) and
 * {@link ResourceUrlEncodingFilter} writes the hashed one into the HTML.
 */
@Configuration
public class ResourceConfig implements WebMvcConfigurer {

    private static final CacheControl ONE_YEAR = CacheControl.maxAge(Duration.ofDays(365)).cachePublic();

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        withContentHash(registry.addResourceHandler("/css/**").addResourceLocations("classpath:/static/css/"));
        withContentHash(registry.addResourceHandler("/js/**").addResourceLocations("classpath:/static/js/"));
        withContentHash(registry.addResourceHandler("/images/**").addResourceLocations("classpath:/static/images/"));
        // Bootstrap and Bootstrap Icons. With webjars-locator-lite, pages leave out the version:
        // /webjars/bootstrap/css/bootstrap.min.css
        withContentHash(registry.addResourceHandler("/webjars/**")
                .addResourceLocations("classpath:/META-INF/resources/webjars/"));
        // Other files in static/, such as a site verification page. Their URLs have no hash, so no long cache.
        registry.addResourceHandler("/**").addResourceLocations("classpath:/static/");
    }

    /**
     * Adds the content hash and the one-year cache. The resource chain also rewrites the links
     * inside CSS files (for example the icon fonts), and keeps resolved files in memory.
     */
    private static void withContentHash(ResourceHandlerRegistration registration) {
        registration.setCacheControl(ONE_YEAR)
                .resourceChain(true)
                .addResolver(new VersionResourceResolver().addContentVersionStrategy("/**"));
    }

    /** Writes the hashed URLs into pages, error pages included. */
    @Bean
    public FilterRegistrationBean<ResourceUrlEncodingFilter> resourceUrlEncodingFilter() {
        FilterRegistrationBean<ResourceUrlEncodingFilter> registration =
                new FilterRegistrationBean<>(new ResourceUrlEncodingFilter());
        registration.setDispatcherTypes(DispatcherType.REQUEST, DispatcherType.ERROR);
        return registration;
    }
}
