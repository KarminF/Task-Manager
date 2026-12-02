package com.taskflow.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.*;
import java.time.Clock;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

@Configuration
@EnableConfigurationProperties({ExecutorProperties.class, HealthProperties.class, RetentionProperties.class})
public class AppConfiguration {
    @Bean public Clock clock() { return Clock.systemUTC(); }
    @Bean(destroyMethod = "shutdown")
    public ThreadPoolExecutor jobThreadPool(ExecutorProperties config) {
        AtomicInteger sequence = new AtomicInteger();
        return new ThreadPoolExecutor(config.coreSize(), config.maxSize(), 60, TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(config.queueCapacity()), runnable ->
                    new Thread(runnable, "taskflow-worker-" + sequence.incrementAndGet()),
                new ThreadPoolExecutor.AbortPolicy());
    }
}
