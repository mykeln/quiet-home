package org.myke.tv;

import java.time.*;

/** Offline NOAA fractional-year solar equations; UTC calculation avoids DST ambiguity.
 * https://gml.noaa.gov/grad/solcalc/solareqns.PDF */
final class SolarSchedule {
    final ZoneId zone;
    final double latitude, longitude;
    final float day, night;
    final long halfFadeMillis;
    SolarSchedule(double latitude,double longitude,String timezone,float day,float night,int fadeMinutes){
        this.latitude=latitude;this.longitude=longitude;zone=ZoneId.of(timezone);
        this.day=day;this.night=night;halfFadeMillis=fadeMinutes*30_000L;
    }
    long[] sunTimes(LocalDate date){
        double g=2*Math.PI/date.lengthOfYear()*(date.getDayOfYear()-1);
        double eq=229.18*(.000075+.001868*Math.cos(g)-.032077*Math.sin(g)-.014615*Math.cos(2*g)-.040849*Math.sin(2*g));
        double dec=.006918-.399912*Math.cos(g)+.070257*Math.sin(g)-.006758*Math.cos(2*g)+.000907*Math.sin(2*g)-.002697*Math.cos(3*g)+.00148*Math.sin(3*g);
        double lat=Math.toRadians(latitude);
        double cosHour=Math.cos(Math.toRadians(90.833))/(Math.cos(lat)*Math.cos(dec))-Math.tan(lat)*Math.tan(dec);
        if(cosHour>1)return new long[]{Long.MAX_VALUE,Long.MAX_VALUE};
        if(cosHour< -1)return new long[]{Long.MIN_VALUE,Long.MAX_VALUE};
        double hour=Math.toDegrees(Math.acos(cosHour));
        long midnight=date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli();
        return new long[]{midnight+Math.round((720-4*(longitude+hour)-eq)*60_000),
            midnight+Math.round((720-4*(longitude-hour)-eq)*60_000)};
    }
    float brightness(long now){
        long[] times=sunTimes(Instant.ofEpochMilli(now).atZone(zone).toLocalDate());
        if(times[0]==Long.MAX_VALUE)return night;
        if(times[0]==Long.MIN_VALUE)return day;
        double rise=smooth((now-(times[0]-halfFadeMillis))/(double)(2*halfFadeMillis));
        double set=smooth((now-(times[1]-halfFadeMillis))/(double)(2*halfFadeMillis));
        return night+(day-night)*(float)(rise*(1-set));
    }
    private static double smooth(double t){t=Math.max(0,Math.min(1,t));return t*t*(3-2*t);}
}
