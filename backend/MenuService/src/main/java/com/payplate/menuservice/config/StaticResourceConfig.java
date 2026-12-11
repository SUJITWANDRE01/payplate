package com.payplate.menuservice.config;

import java.nio.file.Path;
import java.nio.file.Paths;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class StaticResourceConfig implements WebMvcConfigurer {

    @Value("${app.upload.dir:uploads/menu}")
    private String uploadDir;

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        Path uploadPath = Paths.get(uploadDir).toAbsolutePath().normalize();
        String fileLocation = uploadPath.toUri().toString();
        if (!fileLocation.endsWith("/")) {
            fileLocation += "/";
        }

        registry.addResourceHandler("/images/menu/**")
                .addResourceLocations(fileLocation, "classpath:/static/images/menu/");
    }
}
