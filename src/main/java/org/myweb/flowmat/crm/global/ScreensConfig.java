package org.myweb.flowmat.crm.global;

import java.io.IOException;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.PathResourceResolver;

/**
 * Serves the built screens under /crm/ from the folder {@code crm.screens} names, as the image does (Dockerfile). Without one this
 * service answers its API only, and something else serves the screens.
 */
@Configuration
@ConditionalOnExpression("!'${crm.screens:}'.isBlank()")
public class ScreensConfig implements WebMvcConfigurer {
    private final String folder;

    public ScreensConfig(@Value("${crm.screens}") String folder) {
        this.folder = "file:" + (folder.endsWith("/") ? folder : folder + "/");
    }

    @Override
    public void addViewControllers(ViewControllerRegistry registry) {
        registry.addRedirectViewController("/crm", "/crm/");
        registry.addViewController("/crm/").setViewName("forward:/crm/index.html");
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        // Built files have their content in their names and never change; everything else is asked for again after an upgrade.
        registry.addResourceHandler("/crm/assets/**").addResourceLocations(folder + "assets/")
            .setCacheControl(CacheControl.maxAge(Duration.ofDays(365)).immutable());
        registry.addResourceHandler("/crm/**").addResourceLocations(folder).setCacheControl(CacheControl.noCache())
            .resourceChain(false).addResolver(new PathResourceResolver() {
                /** An address of a screen, such as /crm/p/…/board, is not a file: the screens read it themselves. */
                @Override
                protected Resource getResource(String path, Resource location) throws IOException {
                    Resource file = super.getResource(path, location);
                    return file != null ? file : super.getResource("index.html", location);
                }
            });
    }
}
