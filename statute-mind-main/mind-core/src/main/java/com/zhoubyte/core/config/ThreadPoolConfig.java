package com.zhoubyte.core.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.atomic.AtomicInteger;

@Configuration
public class ThreadPoolConfig {

    @Bean("fileImportExecutor")
    public Executor fileImportExecutor() {
        ThreadPoolTaskExecutor threadPoolTaskExecutor = new ThreadPoolTaskExecutor();
        threadPoolTaskExecutor.setCorePoolSize(16);
        threadPoolTaskExecutor.setMaxPoolSize(128);
        threadPoolTaskExecutor.setQueueCapacity(128);
        threadPoolTaskExecutor.setKeepAliveSeconds(60);
        threadPoolTaskExecutor.setThreadNamePrefix("fileImportExecutor-");
        // CallerRunsPolicy：交给调用线程执行；AbortPolicy抛异常；DiscardPolicy丢弃；DiscardOldestPolicy丢队首任务
        threadPoolTaskExecutor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        // 等待所有任务结束后再关闭线程池
        threadPoolTaskExecutor.setWaitForTasksToCompleteOnShutdown(true);
        // 等待终止的超时时间
        threadPoolTaskExecutor.setAwaitTerminationSeconds(60);
        threadPoolTaskExecutor.initialize();
        return threadPoolTaskExecutor;
    }

    /**
     * 导入日志 SSE 推送的轮询调度线程池，每个连接占用一个调度任务
     */
    @Bean(name = "importLogSseScheduler", destroyMethod = "shutdownNow")
    public ScheduledExecutorService importLogSseScheduler() {
        AtomicInteger index = new AtomicInteger(1);
        return Executors.newScheduledThreadPool(16, runnable -> {
            Thread thread = new Thread(runnable, "importLogSse-" + index.getAndIncrement());
            thread.setDaemon(true);
            return thread;
        });
    }

}
