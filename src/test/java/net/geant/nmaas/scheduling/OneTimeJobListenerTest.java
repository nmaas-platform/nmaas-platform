package net.geant.nmaas.scheduling;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.quartz.JobDetail;
import org.quartz.JobExecutionContext;
import org.quartz.JobExecutionException;
import org.quartz.JobKey;
import org.quartz.Scheduler;
import org.quartz.Trigger;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OneTimeJobListenerTest {

    private final Scheduler scheduler = mock(Scheduler.class);
    private final JobExecutionContext context = mock(JobExecutionContext.class);
    private final JobDetail jobDetail = mock(JobDetail.class);

    private final JobKey jobKey = new JobKey("test-job");
    private OneTimeJobListener listener;

    @BeforeEach
    void setup() {
        when(context.getJobDetail()).thenReturn(jobDetail);
        when(jobDetail.getKey()).thenReturn(jobKey);
        listener = new OneTimeJobListener(scheduler, jobKey);
    }

    @Test
    void shouldDeleteJobOnSuccess() throws Exception {
        listener.jobWasExecuted(context, null);

        verify(scheduler, times(1)).deleteJob(jobKey);
        verify(scheduler, never()).scheduleJob(any(Trigger.class));
    }

    @Test
    void shouldRetryOnFailureUntilLimitReached() throws Exception {
        JobExecutionException exception = new JobExecutionException("failure");

        for (int attempt = 1; attempt <= 3; attempt++) {
            listener.jobWasExecuted(context, exception);
            verify(scheduler, times(attempt)).scheduleJob(any(Trigger.class));
        }
        verify(scheduler, never()).deleteJob(jobKey);
    }

    @Test
    void shouldDeleteJobAfterMaxRetries() throws Exception {
        JobExecutionException exception = new JobExecutionException("failure");

        for (int attempt = 1; attempt <= 4; attempt++) {
            listener.jobWasExecuted(context, exception);
        }

        // 3 retries scheduled, 4th failure gives up and deletes the job
        verify(scheduler, times(3)).scheduleJob(any(Trigger.class));
        verify(scheduler, times(1)).deleteJob(jobKey);
    }

    @Test
    void shouldNotThrowWhenRetrySchedulingFails() throws Exception {
        when(scheduler.scheduleJob(any(Trigger.class))).thenThrow(new org.quartz.SchedulerException("boom"));
        JobExecutionException exception = new JobExecutionException("failure");

        listener.jobWasExecuted(context, exception);

        verify(scheduler, never()).deleteJob(jobKey);
    }

}
