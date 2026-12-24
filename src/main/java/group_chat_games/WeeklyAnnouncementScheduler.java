package group_chat_games;

import java.time.Duration;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/** Schedules the weekly announcement after the weekly scoring window closes. */
public final class WeeklyAnnouncementScheduler implements AutoCloseable {
    private final Runnable announcementJob;
    private final ScheduledExecutorService executor = Executors.newSingleThreadScheduledExecutor();

    public WeeklyAnnouncementScheduler(Runnable announcementJob) {
        this.announcementJob = announcementJob;
    }

    public void start() { scheduleNext(); }

    public void scheduleNext() {
        ZonedDateTime now = ZonedDateTime.now(BusinessTime.ZONE);
        ZonedDateTime target = now.with(DayOfWeek.MONDAY).with(LocalTime.of(13, 0));
        if (!target.isAfter(now)) target = target.plusWeeks(1);
        long delayMillis = Math.max(1000, Duration.between(now, target).toMillis());
        System.out.println("Next weekly announcement scheduled for " + target);
        executor.schedule(announcementJob, delayMillis, TimeUnit.MILLISECONDS);
    }

    @Override
    public void close() { executor.shutdownNow(); }
}
