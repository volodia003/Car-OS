package app.ray.player.core;

public final class NightScheduleTest {
    public static void main(String[] args) {
        for(int h=0;h<24;h++){
            assert NightSchedule.contains(h,20,7)==(h>=20 || h<7);
            assert NightSchedule.contains(h,7,20)==(h>=7 && h<20);
        }
        assert NightSchedule.resolve(0,true,false,0);
        assert !NightSchedule.resolve(1,true,false,1);
        assert NightSchedule.resolve(2,false,false,1);
        assert !NightSchedule.resolve(2,true,true,0);
        assert NightSchedule.resolve(2,false,true,-1);
        assert !NightSchedule.resolve(2,true,false,3);
        System.out.println("Night schedule checks passed");
    }
}
