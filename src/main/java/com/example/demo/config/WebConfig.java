package com.example.demo.config;

import com.example.demo.interceptor.JwtInterceptor;
import com.example.demo.utils.ImageStorage;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final JwtInterceptor jwtInterceptor;
    private final ImageStorage imageStorage;

    public WebConfig(JwtInterceptor jwtInterceptor, ImageStorage imageStorage) {
        this.jwtInterceptor = jwtInterceptor;
        this.imageStorage = imageStorage;
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        // 聊天图片走静态资源访问，路径不在 /api/** 下，因此不会被 JWT 拦截
        registry.addResourceHandler(ImageStorage.URL_PREFIX + "**")
                .addResourceLocations(imageStorage.getRootDir().toUri().toString());
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {

        registry.addInterceptor(jwtInterceptor)
                .addPathPatterns("/api/**")
                .excludePathPatterns(
                        "/api/auth/login",
                        "/api/auth/register"
                );
    }
}