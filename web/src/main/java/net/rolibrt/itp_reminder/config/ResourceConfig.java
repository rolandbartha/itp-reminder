package net.rolibrt.itp_reminder.config;

import jakarta.servlet.DispatcherType;
import org.springframework.boot.autoconfigure.web.WebProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.ResourceUrlEncodingFilter;
import org.springframework.web.servlet.resource.VersionResourceResolver;

/**
 * Static files. CSS, JavaScript, images and WebJars get a hash of their content in the URL
 * ({@code /css/style-<md5>.css}), so browsers can keep them for a year and still load a changed
 * file at once. Pages ask for the plain URL ({@code th:href="@{/css/style.css}"}) and
 * {@link ResourceUrlEncodingFilter} writes the hashed one into the HTML.
 * {@link AssetCacheInterceptor} sets the cache headers.
 */
@Configuration
public class ResourceConfig implements WebMvcConfigurer {

    private static final String[] HASHED_FILES = {"/css/**", "/js/**", "/images/**", "/webjars/**"};

    private final boolean cacheResolvedFiles;

    public ResourceConfig(WebProperties webProperties) {
        // Spring Boot devtools sets spring.web.resources.chain.cache=false during development. Then
        // the hash is computed again on each request, so an edited CSS or JS file gets a new URL at once.
        this.cacheResolvedFiles = webProperties.getResources().getChain().isCache();
    }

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

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new AssetCacheInterceptor()).addPathPatterns(HASHED_FILES);
    }

    /**
     * Adds the content hash. The resource chain also rewrites the links inside CSS files (for
     * example the icon fonts), and keeps resolved files in memory.
     */
    private void withContentHash(ResourceHandlerRegistration registration) {
        registration.resourceChain(cacheResolvedFiles)
                .addResolver(new VersionResourceResolver().addContentVersionStrategy("/**"));
    }

    /**
     * Writes the hashed URLs into pages. It must run after Spring Security: Security's
     * DisableEncodeUrlFilter returns URLs unchanged, so this wrapper must be the outer one.
     * FORWARD covers the access-denied page (Security forwards to /error/403 before the request
     * reaches this filter); ERROR covers the other error pages.
     */
    @Bean
    public FilterRegistrationBean<ResourceUrlEncodingFilter> resourceUrlEncodingFilter() {
        FilterRegistrationBean<ResourceUrlEncodingFilter> registration =
                new FilterRegistrationBean<>(new ResourceUrlEncodingFilter());
        registration.setDispatcherTypes(DispatcherType.REQUEST, DispatcherType.FORWARD, DispatcherType.ERROR);
        return registration;
    }
}
