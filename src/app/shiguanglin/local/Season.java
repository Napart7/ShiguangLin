package app.shiguanglin.local;

import java.time.LocalDate;

/** Local civil months. A manual selection stays in force until Auto is selected. */
enum Season {
    SPRING("春"), SUMMER("夏"), AUTUMN("秋"), WINTER("冬");

    static final String KEY="fieldSeason", AUTO="auto";
    final String label;
    Season(String label){this.label=label;}

    static Season fixed(String mode){
        for(Season s:values())if(s.name().equals(mode))return s;
        return null;
    }
    static Season resolve(String mode,LocalDate today){
        Season fixed=fixed(mode);
        if(fixed!=null)return fixed;
        int month=today.getMonthValue();
        if(month>=3 && month<=5)return SPRING;
        if(month>=6 && month<=8)return SUMMER;
        if(month>=9 && month<=11)return AUTUMN;
        return WINTER;
    }
}
