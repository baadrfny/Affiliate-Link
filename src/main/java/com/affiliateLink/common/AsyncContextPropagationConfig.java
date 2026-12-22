package com.affiliateLink.common;

import io.micrometer.context.ContextRegistry;
import io.micrometer.context.ContextSnapshotFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.TaskDecorator;

@Configuration
public class AsyncContextPropagationConfig {

    @Bean
    TaskDecorator contextPropagatingTaskDecorator() {
        ContextSnapshotFactory factory = ContextSnapshotFactory.builder()
                .contextRegistry(ContextRegistry.getInstance())
                .build();
        return task -> factory.captureAll().wrap(task);
    }
}
