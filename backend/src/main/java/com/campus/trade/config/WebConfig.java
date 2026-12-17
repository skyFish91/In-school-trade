package com.campus.trade.config;

import com.campus.trade.security.AuthInterceptor;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.io.File;

@Configuration
@RequiredArgsConstructor
public class WebConfig implements WebMvcConfigurer {

    private final AuthInterceptor authInterceptor;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(authInterceptor)
                .addPathPatterns("/api/**");
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        // 只允许本机开发/答辩常用来源，避免 "* + credentials" 的越权风险；
        // 需要额外域名时用环境变量 CORS_ORIGINS（逗号分隔）追加。
        String[] origins = {"http://localhost:5173", "http://127.0.0.1:5173",
                "http://localhost:8080", "http://127.0.0.1:8080"};
        String extra = System.getenv("CORS_ORIGINS");
        if (extra != null && !extra.isBlank()) {
            String[] parts = extra.split(",");
            String[] merged = java.util.Arrays.copyOf(origins, origins.length + parts.length);
            for (int i = 0; i < parts.length; i++) {
                merged[origins.length + i] = parts[i].trim();
            }
            origins = merged;
        }
        registry.addMapping("/**")
                .allowedOriginPatterns(origins)
                .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
                .allowedHeaders("*")
                .allowCredentials(true)
                .maxAge(3600);
    }

    /** 上传的图片走本地目录，前端直接用 /uploads/xxx 访问 */
    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        String dir = System.getProperty("user.dir") + File.separator + "uploads";
        new File(dir).mkdirs();
        registry.addResourceHandler("/uploads/**")
                .addResourceLocations("file:" + dir.replace("\\", "/") + "/");
    }
}
