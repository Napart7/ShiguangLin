package app.shiguanglin.local;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Aggregate for the public boards. Personal goals and device time zones do not affect it. */
final class ForestScore {
    static final int GOAL_MINUTES=60;
    static final ZoneId ZONE=ZoneId.of("Asia/Shanghai");
    private static final long GOAL_MS=GOAL_MINUTES*60_000L;

    final int trees,streak,todaySeconds;
    final long seconds;
    final LocalDate lastDay;
    final int[] species;

    private ForestScore(int trees,long seconds,int[] species,int todaySeconds,int streak,LocalDate lastDay){
        this.trees=trees;
        this.seconds=seconds;
        this.species=species;
        this.todaySeconds=todaySeconds;
        this.streak=streak;
        this.lastDay=lastDay;
    }

    static ForestScore from(List<Entry> entries,Instant now){
        LocalDate today=now.atZone(ZONE).toLocalDate();
        Set<Long> starts=new HashSet<>();
        Map<LocalDate,Long> daily=new HashMap<>();
        int[] species=new int[20];
        long seconds=0;
        for(Entry e:entries){
            if(e==null || !e.ok || e.start<1 || e.seconds<60 || e.seconds>86_400 ||
                    e.species<0 || e.species>=species.length)continue;
            Instant start=Instant.ofEpochMilli(e.start);
            Instant end=start.plusSeconds(e.seconds);
            if(end.isAfter(now) || !starts.add(e.start))continue;

            // Count every completed tree once. Split elapsed time at Shanghai
            // midnight, preserving partial seconds until all sessions are summed.
            LocalDate day=start.atZone(ZONE).toLocalDate();
            species[e.species]++;
            seconds+=e.seconds;
            long cursor=e.start,finish=end.toEpochMilli();
            while(cursor<finish){
                LocalDate next=day.plusDays(1);
                long boundary=Math.min(finish,next.atStartOfDay(ZONE).toInstant().toEpochMilli());
                daily.merge(day,boundary-cursor,Long::sum);
                cursor=boundary;
                day=next;
            }
        }

        long current=daily.getOrDefault(today,0L);
        LocalDate last=current>=GOAL_MS?today:today.minusDays(1);
        int streak=0;
        for(LocalDate day=last;daily.getOrDefault(day,0L)>=GOAL_MS;day=day.minusDays(1))streak++;
        return new ForestScore(starts.size(),seconds,species,(int)(current/1000),streak,streak==0?null:last);
    }

    /** A published streak expires after the next complete day without a qualifying update. */
    static int currentStreak(int days,LocalDate lastDay,LocalDate today){
        if(days<=0 || lastDay==null || today==null)return 0;
        return lastDay.equals(today) || lastDay.equals(today.minusDays(1)) ? days : 0;
    }
}
