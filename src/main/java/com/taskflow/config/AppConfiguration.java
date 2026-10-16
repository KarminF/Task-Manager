package com.taskflow.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import java.time.Clock;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

@Configuration
public class AppConfiguration {
    @Bean public Clock clock() { return Clock.systemUTC(); }
    @Bean(destroyMethod = "shutdown")
    public ThreadPoolExecutor jobThreadPool(@Value("${taskflow.executor.core-size:4}") int coreSize,
                                            @Value("${taskflow.executor.max-size:8}") int maxSize,
                                            @Value("${taskflow.executor.queue-capacity:100}") int queueCapacity) {
        AtomicInteger sequence = new AtomicInteger();
        return new ThreadPoolExecutor(coreSize, maxSize, 60, TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(queueCapacity), runnable ->
                    new Thread(runnable, "taskflow-worker-" + sequence.incrementAndGet()),
                new ThreadPoolExecutor.AbortPolicy());
    }
}
