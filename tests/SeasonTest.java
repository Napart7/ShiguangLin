package app.shiguanglin.local;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.Instant;
import static app.shiguanglin.local.Season.*;

public final class SeasonTest {
    static void expect(Season actual,Season expected){
        if(actual!=expected)throw new AssertionError(actual+" instead of "+expected);
    }
    public static void main(String[] args){
        Season[] months={WINTER,WINTER,SPRING,SPRING,SPRING,SUMMER,SUMMER,SUMMER,AUTUMN,AUTUMN,AUTUMN,WINTER};
        for(LocalDate d=LocalDate.of(2024,1,1);d.getYear()<=2028;d=d.plusDays(1)){
            Season expected=months[d.getMonthValue()-1];
            expect(resolve(AUTO,d),expected);
            expect(resolve("unexpected",d),expected);
            for(Season choice:Season.values())expect(resolve(choice.name(),d),choice);
        }
        Instant boundary=Instant.parse("2028-02-29T16:00:00Z");
        expect(resolve(AUTO,boundary.atZone(ZoneId.of("Asia/Shanghai")).toLocalDate()),SPRING);
        expect(resolve(AUTO,boundary.atZone(ZoneId.of("UTC")).toLocalDate()),WINTER);
        System.out.println("Season checks passed");
    }
}
