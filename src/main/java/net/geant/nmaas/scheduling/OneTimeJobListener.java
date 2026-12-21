package net.geant.nmaas.scheduling;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.quartz.DateBuilder;
import org.quartz.JobExecutionContext;
import org.quartz.JobExecutionException;
import org.quartz.JobKey;
import org.quartz.JobListener;
import org.quartz.Scheduler;
import org.quartz.SchedulerException;
import org.quartz.Trigger;
import org.quartz.TriggerBuilder;

import java.util.concurrent.atomic.AtomicInteger;

@RequiredArgsConstructor
@Slf4j
public class OneTimeJobListener implements JobListener {

    private static final int MAX_RETRY_ATTEMPTS = 3;
    private static final int RETRY_INTERVAL_MINUTES = 15;

    private final Scheduler scheduler;
    private final JobKey jobKey;
    private final AtomicInteger retryAttempts = new AtomicInteger();

    @Override
    public String getName() {
        return "OneTimeJobListener";
    }

    @Override
    public void jobToBeExecuted(JobExecutionContext context) {
    }

    @Override
    public void jobExecutionVetoed(JobExecutionContext context) {
    }

    @Override
    public void jobWasExecuted(JobExecutionContext context, JobExecutionException jobException) {
        if (jobException == null) {
            deleteJob();
            return;
        }
        int attempt = retryAttempts.incrementAndGet();
        if (attempt > MAX_RETRY_ATTEMPTS) {
            log.error("Job {} failed after {} retry attempts. Giving up.", jobKey, MAX_RETRY_ATTEMPTS, jobException);
            deleteJob();
            return;
        }
        log.error("Job {} failed (retry attempt {}/{}). Retrying in {} minutes.",
                jobKey, attempt, MAX_RETRY_ATTEMPTS, RETRY_INTERVAL_MINUTES, jobException);
        reScheduleJob(context);
    }

    private void reScheduleJob(JobExecutionContext context) {
        try {
            Trigger retryTrigger = TriggerBuilder.newTrigger()
                    .forJob(context.getJobDetail())
                    .startAt(DateBuilder.futureDate(RETRY_INTERVAL_MINUTES, DateBuilder.IntervalUnit.MINUTE))
                    .build();

            scheduler.scheduleJob(retryTrigger);
        } catch (SchedulerException e) {
            log.error("Failed to schedule retry for job {}. No further retries will be attempted.", jobKey, e);
        }
    }

    private void deleteJob() {
        try {
            scheduler.deleteJob(jobKey);
        } catch (SchedulerException e) {
            log.trace("Failed to delete job {}", jobKey, e);
        }
    }

}
