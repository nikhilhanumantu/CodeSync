package com.codesync.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        // Serve frontend files whether run from project root or backend directory
        registry.addResourceHandler("/**")
                .addResourceLocations(
                        "file:./frontend/",
                        "file:../frontend/",
                        "classpath:/static/",
                        "classpath:/public/"
                )
                .setCachePeriod(0);
    }

    @Override
    public void addViewControllers(ViewControllerRegistry registry) {
        // Forward root to landing.html and redirect retired Java Lab route to Direct Chat
        registry.addViewController("/").setViewName("forward:/landing.html");
        registry.addRedirectViewController("/java-lab.html", "/chat.html");
    }
}
