package com.example.air;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.servlet.support.SpringBootServletInitializer;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class AirApplication extends SpringBootServletInitializer {

    // 外部 Servlet 容器（Tomcat 9）部署入口：war 启动时由容器调用，
    // 指向本应用作为 Spring Boot 应用的配置源。
    @Override
    protected SpringApplicationBuilder configure(SpringApplicationBuilder builder) {
        return builder.sources(AirApplication.class);
    }

    public static void main(String[] args) {
        SpringApplication.run(AirApplication.class, args);
    }
}
