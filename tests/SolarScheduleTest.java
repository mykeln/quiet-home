package org.myke.tv;
import java.time.*;
public class SolarScheduleTest {
    static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
    public static void main(String[] args){
        SolarSchedule s=new SolarSchedule(37.95,-122.55,"America/Los_Angeles",.12f,.04f,30);
        LocalDate date=LocalDate.of(2026,10,17);
        long[] times=s.sunTimes(date);
        for(long t:times)System.out.println(Instant.ofEpochMilli(t).atZone(s.zone));
        // Independent rough solar reference for Marin: October sunrise ~07:20, sunset ~18:30 PDT.
        ZonedDateTime rise=Instant.ofEpochMilli(times[0]).atZone(s.zone),set=Instant.ofEpochMilli(times[1]).atZone(s.zone);
        check(rise.getHour()==7&&rise.getMinute()>=10&&rise.getMinute()<=30,"October sunrise");
        check(set.getHour()==18&&set.getMinute()>=20&&set.getMinute()<=40,"October sunset");
        check(s.brightness(date.atTime(0,0).atZone(s.zone).toInstant().toEpochMilli())==.04f,"midnight floor");
        check(s.brightness(date.atTime(12,0).atZone(s.zone).toInstant().toEpochMilli())==.12f,"noon level");
        check(Math.abs(s.brightness(times[0])-.08f)<.0001,"sunrise midpoint");
        check(Math.abs(s.brightness(times[1])-.08f)<.0001,"sunset midpoint");
        float previous=.04f;
        for(long t=times[0]-900000;t<=times[0]+900000;t+=60000){float b=s.brightness(t);check(b>=previous,"rising fade");previous=b;}
        previous=.12f;
        for(long t=times[1]-900000;t<=times[1]+900000;t+=60000){float b=s.brightness(t);check(b<=previous,"falling fade");previous=b;}
        for(LocalDate d=LocalDate.of(2026,1,1);d.getYear()==2026;d=d.plusDays(1)){
            long[] sun=s.sunTimes(d);
            check(sun[0]<sun[1],"ordered events "+d);
            check(Instant.ofEpochMilli(sun[0]).atZone(s.zone).toLocalDate().equals(d),"sunrise date "+d);
            check(Instant.ofEpochMilli(sun[1]).atZone(s.zone).toLocalDate().equals(d),"sunset date "+d);
            check(s.brightness(d.atTime(12,0).atZone(s.zone).toInstant().toEpochMilli())==.12f,"day across seasons/DST "+d);
        }
        check(Instant.ofEpochMilli(s.sunTimes(LocalDate.of(2026,3,8))[0]).atZone(s.zone).getOffset().getTotalSeconds()==-7*3600,"spring DST");
        check(Instant.ofEpochMilli(s.sunTimes(LocalDate.of(2026,11,1))[0]).atZone(s.zone).getOffset().getTotalSeconds()==-8*3600,"fall DST");
        System.out.println("PASS: seasonal dates, DST, bounds and sunrise/sunset transitions");
    }
}
