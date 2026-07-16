package com.example.air.task;

import com.example.air.service.CacheWarmService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 内存缓存自动预热任务：
 *   1. 启动后延迟 15s 预热一次最新缓存（首次启动即热，不等首个用户）；
 *   2. 此后每 5 分钟探测最新小时时间，数据更新（新一小时入库）才重建缓存。
 *
 * 这样最新/最近/站点缓存始终是热的，用户请求全程命中。
 * byDate（历史日期）缓存不在此自动维持（避免"今天"被部分数据锁定致陈旧），
 * 由手动接口 /api/cache/warm?days=N 按需预热。
 *
 * @EnableScheduling 已由 WindFieldPrecomputeTask 所在配置启用，无需重复。
 */
@Component
public class CacheWarmTask {

    private static final Logger log = LoggerFactory.getLogger(CacheWarmTask.class);

    private final CacheWarmService cacheWarmService;

    public CacheWarmTask(CacheWarmService cacheWarmService) {
        this.cacheWarmService = cacheWarmService;
    }

    /**
     * 启动完成后延迟 15s 预热最新缓存（异步线程，不阻塞启动）。
     * 与 WindFieldPrecomputeTask 的启动延迟（20s）错开，避免抢连接池。
     */
    @EventListener(ApplicationReadyEvent.class)
    public void onStartup() {
        Thread th = new Thread(() -> {
            try {
                Thread.sleep(15000);
            } catch (InterruptedException ignored) {
                return;
            }
            try {
                log.info("[CacheWarm] 启动预热最新缓存...");
                cacheWarmService.warmLatestSync();
                log.info("[CacheWarm] 启动预热完成");
            } catch (Exception e) {
                log.warn("[CacheWarm] 启动预热失败: {}", e.getMessage());
            }
        }, "cache-warm-startup");
        th.setDaemon(true);
        th.start();
    }

    /**
     * 每 5 分钟（可配 cache.warm.interval-ms）探测数据是否更新，更新才重建缓存。
     * 无更新时仅一次 getLatestHourTime（走 5min TTL 缓存），cheap。
     */
    @Scheduled(fixedDelayString = "${cache.warm.interval-ms:300000}")
    public void pollAndWarm() {
        try {
            cacheWarmService.checkAndWarmIfChanged();
        } catch (Exception e) {
            log.debug("[CacheWarm] 轮询异常: {}", e.getMessage());
        }
    }
}
