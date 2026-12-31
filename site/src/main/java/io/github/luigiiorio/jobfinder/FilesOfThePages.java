package io.github.luigiiorio.jobfinder;

import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.regex.Pattern;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.thymeleaf.context.IExpressionContext;
import org.thymeleaf.linkbuilder.StandardLinkBuilder;
import org.thymeleaf.spring6.SpringTemplateEngine;

/**
 * The browser keeps the scripts and the styles, and does not ask for them again on every page: they were 8 of the 9 requests of a page.
 * Their address has a number made from what is in them, like /jobs.js?v=1a2b3c4d. When one of them changes the number changes, so a
 * page never runs with the scripts of the version before.
 */
@Configuration(proxyBeanMethods = false)
class FilesOfThePages implements WebMvcConfigurer {

    private static final Pattern FILE = Pattern.compile("/[^/?]+\\.(js|css|svg)");
    private static final String KEEP = CacheControl.maxAge(Duration.ofDays(365)).cachePrivate().immutable().getHeaderValue();

    private final String version;

    FilesOfThePages(SpringTemplateEngine templates) throws IOException {
        version = version();
        templates.setLinkBuilder(new StandardLinkBuilder() {
            @Override
            protected String processLink(IExpressionContext context, String link) {
                return super.processLink(context, FILE.matcher(link).matches() ? link + "?v=" + version : link);
            }
        });
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new HandlerInterceptor() {
            @Override
            public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
                // During an update a page of the new copy can ask the old copy: that answer must not be kept
                if (version.equals(request.getParameter("v"))) {
                    response.setHeader(HttpHeaders.CACHE_CONTROL, KEEP);
                }
                return true;
            }
        }).addPathPatterns("/*.js", "/*.css", "/*.svg");
    }

    private static String version() throws IOException {
        try {
            MessageDigest all = MessageDigest.getInstance("SHA-256");
            for (Resource file : new PathMatchingResourcePatternResolver().getResources("classpath:/static/*")) {
                all.update(file.getContentAsByteArray());
            }
            return HexFormat.of().formatHex(all.digest(), 0, 4);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
