package tn.esprit.tsh.colocation.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/** Exécution asynchrone des événements métier. */
@Configuration
@EnableAsync
public class AsyncConfig {

    /** Un seul thread : les événements sont traités dans l'ordre, sans recalculs concurrents. */
    @Bean
    ThreadPoolTaskExecutor evenementsExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(1);
        executor.setThreadNamePrefix("evenements-");
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(30);
        return executor;
    }
}
