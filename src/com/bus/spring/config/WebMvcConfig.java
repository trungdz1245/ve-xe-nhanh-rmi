package com.bus.spring.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.io.File;

@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        File webDir = resolveWebDir();
        String webPath = webDir.getAbsoluteFile().toURI().toString();
        if (!webPath.endsWith("/")) {
            webPath += "/";
        }
        System.out.println("[WebMvcConfig] Thư mục giao diện Web: " + webDir.getAbsolutePath());

        registry.addResourceHandler("/**")
                .addResourceLocations(webPath, "file:web/", "file:DA/web/", "classpath:/static/", "classpath:/public/")
                .setCachePeriod(0);
    }

    private File resolveWebDir() {
        File[] candidates = new File[]{
                new File("web"),
                new File("DA", "web")
        };
        for (File f : candidates) {
            if (f.isDirectory() && new File(f, "index.html").isFile()) {
                return f;
            }
        }
        try {
            // Nếu chạy từ IntelliJ ở thư mục cha: suy ra từ target/classes -> ../../web
            File codeSource = new File(WebMvcConfig.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            File dir = codeSource.isDirectory() ? codeSource : codeSource.getParentFile();
            for (int i = 0; i < 4 && dir != null; i++) {
                File web = new File(dir, "web");
                if (web.isDirectory() && new File(web, "index.html").isFile()) {
                    return web;
                }
                dir = dir.getParentFile();
            }
        } catch (Exception ignored) {}
        return new File("web");
    }

    @Override
    public void addViewControllers(ViewControllerRegistry registry) {
        registry.addViewController("/").setViewName("forward:/index.html");
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/**")
                .allowedOrigins("*")
                .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
                .allowedHeaders("*");
    }
}
