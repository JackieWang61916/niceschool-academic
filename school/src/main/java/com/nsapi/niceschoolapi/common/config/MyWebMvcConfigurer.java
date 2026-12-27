package com.nsapi.niceschoolapi.common.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.PathResourceResolver;

import org.springframework.http.CacheControl;
import java.time.Duration;
import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.regex.Pattern;

@Configuration
public class MyWebMvcConfigurer implements WebMvcConfigurer {
    private static final Pattern AVATAR_FILE = Pattern.compile(
            "[a-f0-9]{64}\\.(?:jpg|png)|(?i:[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}\\.(?:jpg|jpeg|png|gif|bmp|webp))");
    private final Path avatarDirectory;

    public MyWebMvcConfigurer(@Value("${school.upload.avatar-dir:./uploads/avatars}") String directory) {
        avatarDirectory = Paths.get(directory).toAbsolutePath().normalize();
    }

    @Bean
    public Path avatarUploadDirectory() {
        return avatarDirectory;
    }

    public static boolean isAvatarFileName(String name) {
        return name != null && AVATAR_FILE.matcher(name).matches();
    }

    @Override
    public void addViewControllers(ViewControllerRegistry registry) {
        registry.addRedirectViewController("/static/img/login.png", "/static/img/login-background.jpg");
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        String location = avatarDirectory.toUri().toASCIIString();
        registry.addResourceHandler("/static/upload/**")
                .setCacheControl(CacheControl.maxAge(Duration.ofDays(7)).cachePublic())
                .addResourceLocations(location.endsWith("/") ? location : location + "/", "classpath:/static/upload/")
                .resourceChain(false).addResolver(new PathResourceResolver() {
                    @Override
                    protected Resource getResource(String path, Resource base) throws IOException {
                        return isAvatarFileName(path) ? super.getResource(path, base) : null;
                    }
                });
        registry.addResourceHandler("/static/img/**")
                .setCacheControl(CacheControl.maxAge(Duration.ofHours(1)).cachePublic())
                .addResourceLocations("classpath:/static/img/", "classpath:/static/ui/img/");
        registry.addResourceHandler("/static/ui/**")
                .setCacheControl(CacheControl.noCache())
                .addResourceLocations("classpath:/static/ui/");
        registry.addResourceHandler("/static/ui/assets/**")
                .setCacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable())
                .addResourceLocations("classpath:/static/ui/assets/");
        registry.addResourceHandler("/static/**")
                .setCacheControl(CacheControl.maxAge(Duration.ofHours(1)).cachePublic())
                .addResourceLocations("classpath:/static/");
    }

}
