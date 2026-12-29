package app.shiguanglin.local;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Objects;

public final class ForestScoreTest {
    private static Entry tree(String start,int seconds,int kind){
        return new Entry(Instant.parse(start+"+08:00").toEpochMilli(),seconds,kind,true,"tag","note");
    }
    private static ForestScore score(String now,Entry... entries){
        return ForestScore.from(Arrays.asList(entries),Instant.parse(now+"+08:00"));
    }
    private static void eq(Object actual,Object expected){
        if(!Objects.equals(actual,expected))throw new AssertionError(actual+" != "+expected);
    }
    private static void emptyAndInvalid(){
        String now="2026-01-01T12:00:00";
        ForestScore empty=score(now);
        eq(empty.trees,0);eq(empty.seconds,0L);eq(empty.streak,0);eq(empty.lastDay,null);
        eq(empty.todaySeconds,0);eq(empty.species.length,20);
        Entry failed=tree("2026-01-01T01:00:00",3600,2);failed.ok=false;
        ForestScore bad=score(now,null,failed,tree("2026-01-01T13:00:00",60,0),
            tree("2026-01-01T11:59:59",60,1),tree("2026-01-01T02:00:00",0,1),
            tree("2026-01-01T03:00:00",-1,1),tree("2026-01-01T04:00:00",59,2),tree("2025-12-30T04:00:00",86401,1),
            tree("2026-01-01T05:00:00",3600,-1),tree("2026-01-01T06:00:00",3600,20),
            new Entry(0L,60,3,true,"",""));
        eq(bad.trees,0);eq(bad.seconds,0L);eq(bad.streak,0);eq(bad.lastDay,null);
        eq(Arrays.stream(bad.species).sum(),0);
    }
    private static void distinctStarts(){
        Entry a=tree("2026-12-28T10:00:00",2700,19);
        Entry copy=tree("2026-12-28T10:00:00",2700,19);copy.note="edited";
        Entry b=tree("2026-12-28T11:00:00",900,0);
        ForestScore s=score("2026-12-28T11:15:00",b,a,copy,b);
        eq(s.trees,2);eq(s.seconds,3600L);eq(s.todaySeconds,3600);
        eq(s.species[19],1);eq(s.species[0],1);eq(Arrays.stream(s.species).sum(),2);
        eq(s.streak,1);eq(s.lastDay,LocalDate.parse("2026-12-28"));
    }
    private static void midnight(){
        Entry evening=tree("2024-02-28T21:00:00",1800,4);
        Entry crossing=tree("2024-02-28T23:30:00",3600,4);
        Entry morning=tree("2024-02-29T06:00:00",1800,7);
        ForestScore early=score("2024-02-29T05:00:00",crossing,evening);
        eq(early.trees,2);eq(early.seconds,5400L);eq(early.todaySeconds,1800);
        eq(early.streak,1);eq(early.lastDay,LocalDate.parse("2024-02-28"));
        ForestScore late=score("2024-02-29T06:30:00",morning,evening,crossing);
        eq(late.trees,3);eq(late.species[4],2);eq(late.seconds,7200L);eq(late.todaySeconds,3600);
        eq(late.streak,2);eq(late.lastDay,LocalDate.parse("2024-02-29"));
        ForestScore exact=score("2025-01-01T00:00:00",tree("2024-12-31T00:00:00",86400,8));
        eq(exact.todaySeconds,0);eq(exact.streak,1);eq(exact.seconds,86400L);
        ForestScore fraction=score("2026-01-02T02:00:00",tree("2026-01-01T23:30:00.500",3600,18));
        eq(fraction.todaySeconds,1800);eq(fraction.seconds,3600L);eq(fraction.streak,0);
    }
    private static void streaks(){
        Entry first=tree("2026-12-27T07:00:00",3600,0);
        Entry second=tree("2026-12-28T10:00:00",7200,1);
        Entry shortDay=tree("2026-12-29T02:00:00",3599,2);
        Entry restart=tree("2026-12-30T04:00:00",3600,3);
        ForestScore morning=score("2026-12-29T05:00:00",second,first,shortDay);
        eq(morning.streak,2);eq(morning.lastDay,LocalDate.parse("2026-12-28"));
        ForestScore expired=score("2026-12-30T00:00:00",first,second,shortDay);
        eq(expired.streak,0);eq(expired.lastDay,null);eq(expired.trees,3);
        ForestScore fresh=score("2026-12-30T06:00:00",first,second,shortDay,restart);
        eq(fresh.streak,1);eq(fresh.lastDay,LocalDate.parse("2026-12-30"));
        LocalDate d=LocalDate.parse("2026-12-28");
        eq(ForestScore.currentStreak(2,d,d),2);
        eq(ForestScore.currentStreak(2,d,d.plusDays(1)),2);
        eq(ForestScore.currentStreak(2,d,d.plusDays(2)),0);
        eq(ForestScore.currentStreak(2,d,d.minusDays(1)),0);
        eq(ForestScore.currentStreak(2,null,d),0);
        eq(ForestScore.currentStreak(-5,d,d),0);
    }
    public static void main(String[] args){
        emptyAndInvalid();distinctStarts();midnight();streaks();
        System.out.println("Forest score tests passed");
    }
}
