package app.ray.player.core;

public final class RadioBandTest {
    public static void main(String[] args) {
        for (int band=0; band<3; band++) {
            int min=RadioBand.min(band), max=RadioBand.max(band);
            assert RadioBand.move(band,max,1)==min;
            assert RadioBand.move(band,min,-1)==max;
            for (int f=min; f<=max; f+=RadioBand.step(band)) {
                assert RadioBand.parse(band,RadioBand.format(band,f))==f;
                assert RadioBand.move(band,RadioBand.move(band,f,1),-1)==f;
            }
        }
        assert RadioBand.parse(0,"101,7")==10170;
        assert RadioBand.parse(1,"108.1")==-1;
        assert RadioBand.parse(1,"87.4")==-1;
        assert RadioBand.parse(0,"101.77")==-1;
        assert RadioBand.parse(2,"1000")==-1;
        assert RadioBand.parse(2,"999")==999;
        assert RadioBand.parse(0,"")==-1;
        System.out.println("Radio band checks passed");
    }
}
