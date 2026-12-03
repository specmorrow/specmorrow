package com.specmorrow.infra.configuration.web;

import java.io.IOException;

import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.PathResourceResolver;

/** Serves the Angular app built into {@code classpath:/static} (ADR sp-036). */
@Configuration
public class WebAppConfiguration implements WebMvcConfigurer {

    @Override
    public void addResourceHandlers(final ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/**")
                .addResourceLocations("classpath:/static/")
                // Browsers revalidate every file, so an upgrade shows at once; ETag and
                // Last-Modified keep repeat loads cheap.
                .setCacheControl(CacheControl.noCache())
                .resourceChain(true)
                .addResolver(new AppShellResourceResolver());
    }

    /** Answers an app route such as {@code /projects/x} with {@code index.html}. */
    static class AppShellResourceResolver extends PathResourceResolver {

        @Override
        protected Resource getResource(final String resourcePath, final Resource location)
                throws IOException {
            final Resource resource = super.getResource(resourcePath, location);
            if (resource != null || !isAppRoute(resourcePath)) {
                return resource;
            }
            return super.getResource("index.html", location);
        }

        /** A missing file (its last segment has a dot) or an API path stays a 404. */
        static boolean isAppRoute(final String resourcePath) {
            final String lastSegment = resourcePath.substring(resourcePath.lastIndexOf('/') + 1);
            return !resourcePath.equals("api")
                    && !resourcePath.startsWith("api/")
                    && !lastSegment.contains(".");
        }
    }
}
