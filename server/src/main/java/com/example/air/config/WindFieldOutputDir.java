package com.example.air.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import java.io.File;

/**
 * 风场预计算输出目录解析（部署无关）。
 *
 * - dev（mvn spring-boot:run，cwd=server/）：output-dir=src/main/resources/static/vendor/data
 *   存在且可写 → 直接用（资源处理器即从该目录服务，运行时覆盖立即生效）。
 * - war / 外部 Tomcat / java -jar（cwd≠server/）：output-dir 相对路径读不到也写不进
 *   → 回退到 fallback-dir（默认 ${user.home}/.air-monitor/vendor-data，绝对可写），
 *   由 StaticResourceConfig 把 /vendor/data/** 暴露给前端。
 *
 * 单一真相源：WindFieldPrecomputeTask（写）与 StaticResourceConfig（读/服务）共用本 Bean 的目录，
 * 两者始终指向同一位置，避免写入与服务不一致。
 */
@Component
public class WindFieldOutputDir {
    private static final Logger log = LoggerFactory.getLogger(WindFieldOutputDir.class);

    @Value("${windfield.output-dir:src/main/resources/static/vendor/data}")
    private String outputDir;

    @Value("${windfield.fallback-dir:${user.home}/.air-monitor/vendor-data}")
    private String fallbackDir;

    private volatile File resolved;

    @PostConstruct
    public void init() {
        File configured = new File(outputDir);
        if (configured.isAbsolute()) {
            // 绝对路径：直接用，确保存在
            if (!configured.exists() && !configured.mkdirs()) {
                log.warn("[WindField] 无法创建输出目录 {}", configured.getAbsolutePath());
            }
            resolved = configured;
        } else if (configured.exists() && configured.isDirectory() && configured.canWrite()) {
            resolved = configured; // dev：cwd 下的 src 资源目录
        } else {
            File fb = new File(fallbackDir);
            if (!fb.exists() && !fb.mkdirs()) {
                log.warn("[WindField] 无法创建回退目录 {}，将尝试继续", fb.getAbsolutePath());
            }
            resolved = fb;
            log.info("[WindField] output-dir {} 不可写/不存在，回退到 {}",
                    configured.getAbsolutePath(), fb.getAbsolutePath());
        }
        log.info("[WindField] 预计算输出目录: {}", resolved.getAbsolutePath());
    }

    public File getDir() {
        return resolved;
    }
}
