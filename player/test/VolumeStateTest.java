package app.ray.player.data;
public class VolumeStateTest {
    public static void main(String[] args) {
        VolumeState state = new VolumeState();
        assert state.observe(12, 0) == 12;
        state.request(13, 1);
        assert state.observe(12, 20) == 13;
        state.request(14, 30);
        assert state.observe(13, 55) == 14;
        assert state.observe(14, 70) == 14;
        assert state.observe(15, 90) == 15;
        state.request(17, 100);
        state.cancel();
        assert state.observe(14, 150) == 14;
        state.request(12, 200);
        assert state.observe(14, 1100) == 14;
        for (int i = 40; i > 0; i--) {
            state.request(i-1, 2000-i*10);
            assert state.observe(i, 2005-i*10) == i-1;
        }
        assert state.observe(0, 2050) == 0;
        System.out.println("Volume state checks passed");
    }
}
