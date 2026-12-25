package com.itsupport.commandcenter.analytics.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.itsupport.commandcenter.analytics.application.PerformanceSnapshotJob;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.ScheduledAnnotationBeanPostProcessor;
import org.springframework.scheduling.config.CronTask;
import org.springframework.scheduling.config.OneTimeTask;
import org.springframework.scheduling.config.ScheduledTask;
import org.springframework.scheduling.config.Task;

/** The integration tests run without the scheduler, so its default timetable is checked here. */
class PerformanceSnapshotSchedulerTest {

    @Configuration(proxyBeanMethods = false)
    @EnableScheduling
    static class Scheduling {
    }

    @Test
    void shouldRunEveryNightAndOnceAfterStartUp() {
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            context.registerBean(PerformanceSnapshotJob.class, () -> mock(PerformanceSnapshotJob.class));
            context.register(Scheduling.class, PerformanceSnapshotScheduler.class);
            context.refresh();

            List<Task> tasks = context.getBean(ScheduledAnnotationBeanPostProcessor.class).getScheduledTasks().stream()
                    .map(ScheduledTask::getTask).toList();

            assertThat(tasks).hasSize(2);
            assertThat(tasks).filteredOn(CronTask.class::isInstance).singleElement()
                    .satisfies(task -> assertThat(((CronTask) task).getExpression()).isEqualTo("0 30 2 * * *"));
            assertThat(tasks).filteredOn(OneTimeTask.class::isInstance).singleElement()
                    .satisfies(task -> assertThat(((OneTimeTask) task).getInitialDelayDuration())
                            .isEqualTo(Duration.ofMinutes(2)));
        }
    }
}
