package app.ray.player.core;

/** Local hours, inclusive night start and exclusive day start. */
public final class NightSchedule {
    private NightSchedule(){}
    public static boolean contains(int hour,int start,int end){
        return start>end ? hour>=start || hour<end : hour>=start && hour<end;
    }
    public static boolean resolve(int mode,boolean manual,boolean scheduled,int light){
        if(mode==0)return manual;
        if(mode==2 && (light==0 || light==1))return light==1;
        return scheduled;
    }
}
