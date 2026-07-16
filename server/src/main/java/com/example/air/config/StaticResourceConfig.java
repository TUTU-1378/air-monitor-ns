package com.example.air.config;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.io.File;

/**
 * 把 /vendor/data/** 映射到 [预计算输出目录(可写,新鲜), classpath:/static/vendor/data/(内嵌种子)]。
 *
 * - 预计算运行时写入的文件（wind-field*.json / air-hour*.json）由输出目录优先服务（新鲜）。
 * - 输出目录没有的只读种子（zhenjie.geojson）回退到 war/jar 内嵌的 classpath 副本。
 *
 * 这样无论 dev（输出目录=src 资源目录）还是 war/外部 Tomcat（输出目录=外部可写目录），
 * 前端 fetch('vendor/data/...') 都能取到最新预计算文件，且不依赖工作目录。
 *
 * /vendor/data/** 比 Spring Boot 默认的 /** 静态处理器更具体，URL 模式按特异性匹配时优先命中本处理器。
 */
@Configuration
public class StaticResourceConfig implements WebMvcConfigurer {

    @Autowired
    private WindFieldOutputDir outputDirBean;

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        File dir = outputDirBean.getDir();
        // toURI() 产出规范的 file:/... URL，跨平台正斜杠；目录 location 需以 / 结尾。
        String fileLoc = dir.toURI().toString();
        if (!fileLoc.endsWith("/")) {
            fileLoc += "/";
        }
        registry.addResourceHandler("/vendor/data/**")
                .addResourceLocations(fileLoc, "classpath:/static/vendor/data/")
                .setCachePeriod(60); // 60s：生成的文件每小时刷新，短缓存兼顾新鲜度与重复拉取
    }
}
