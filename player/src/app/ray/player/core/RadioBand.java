package app.ray.player.core;

/** FM values use 10 kHz units. AM uses kHz. */
public final class RadioBand {
    private RadioBand() {}
    public static int min(int band) { return band == 2 ? 531 : 8750; }
    public static int max(int band) { return band == 2 ? 1620 : 10800; }
    public static int step(int band) { return band == 2 ? 9 : 10; }

    public static int snap(int band, int value) {
        int bounded = Math.max(min(band), Math.min(max(band), value));
        return Math.round(bounded / (float)step(band)) * step(band);
    }

    public static int move(int band, int value, int direction) {
        int next = value + step(band) * direction;
        return next < min(band) ? max(band) : next > max(band) ? min(band) : next;
    }

    public static String format(int band, int value) {
        return band == 2 ? String.valueOf(value) : value/100 + "." + value%100/10;
    }

    public static int parse(int band, String text) {
        String input = text.trim().replace(',', '.');
        if (!input.matches(band == 2 ? "[0-9]{3,4}" : "[0-9]{2,3}([.][0-9])?")) return -1;
        int value = Math.round(Float.parseFloat(input) * (band == 2 ? 1 : 100));
        return snap(band, value) == value ? value : -1;
    }
}
