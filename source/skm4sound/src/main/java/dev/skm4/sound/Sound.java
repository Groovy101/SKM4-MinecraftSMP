package dev.skm4.sound;

/** Small sums with samples, used on both sides. */
public final class Sound {
    private Sound() {}

    /** Any number of channels and any rate to mono with 48,000 samples a second. */
    public static short[] mono48(short[] in, int length, int channels, float rate) {
        int n = length / channels;
        double step = rate / 48000.0;
        short[] out = new short[(int) (n / step)];
        for (int i = 0; i < out.length; i++) {
            double at = i * step;
            int k = (int) at;
            double t = at - k, a = mix(in, k - 1, n, channels), b = mix(in, k, n, channels), c = mix(in, k + 1, n, channels), d = mix(in, k + 2, n, channels);
            // Four neighbours instead of two: high notes stay clean when 44,100 becomes 48,000.
            double v = b + .5 * t * (c - a + t * (2 * a - 5 * b + 4 * c - d + t * (3 * (b - c) + d - a)));
            out[i] = clip(v);
        }
        return out;
    }
    private static double mix(short[] in, int k, int n, int channels) {
        k = Math.clamp(k, 0, n - 1);
        double s = 0;
        for (int c = 0; c < channels; c++) s += in[k * channels + c];
        return s / channels;
    }
    public static short clip(double v) { return (short) Math.clamp(Math.round(v), -32768, 32767); }

    /** The same sound at another volume, sliding from one to the other, so that nothing clicks. */
    public static short[] louder(short[] in, float from, float to) {
        if (from == 1 && to == 1) return in;
        short[] out = new short[in.length];
        for (int i = 0; i < in.length; i++) out[i] = clip(in[i] * (from + (to - from) * i / in.length));
        return out;
    }
}
