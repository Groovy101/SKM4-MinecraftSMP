package dev.skm4.menu.stage;

/** Small maths used by the stage. Everything here is a pure function. */
public final class Calc {
    public static final double TAU = Math.PI * 2;

    public interface Fn { double at(double x); }

    private Calc() {}

    public static double clamp(double x) { return x < 0 ? 0 : Math.min(x, 1); }
    public static double clamp(double x, double a, double b) { return x < a ? a : Math.min(x, b); }
    public static double lerp(double a, double b, double k) { return a + (b - a) * k; }
    public static double mod(double a, double n) { return ((a % n) + n) % n; }

    /** Eases from 0 to 1 while x goes from a to b, with no jump in speed or acceleration. */
    public static double ss(double a, double b, double x) { x = clamp((x - a) / (b - a)); return x * x * x * (x * (x * 6 - 15) + 10); }
    /** Eases in from a to b, holds, eases out from c to d. */
    public static double win(double t, double a, double b, double c, double d) { return ss(a, b, t) * (1 - ss(c, d, t)); }
    public static double bump(double t, double c, double w) { double u = (t - c) / w; return Math.abs(u) < 1 ? (1 + Math.cos(Math.PI * u)) / 2 : 0; }
    public static double rnd(double n) { double s = Math.sin(n * 127.1 + 311.7) * 43758.5453; return s - Math.floor(s); }
    /** Moves a value towards a goal at a rate that does not depend on the frame rate. */
    public static double follow(double v, double goal, double rate, double dt) { return goal + (v - goal) * Math.exp(-rate * dt); }

    /** Periodic curve through {time, value} keys that never overshoots a key. */
    public static Fn curve(double period, double... k) {
        int n = k.length / 2;
        double[] m = new double[n];
        for (int i = 0; i < n; i++) {
            double[] a = key(k, n, period, i - 1), b = key(k, n, period, i), c = key(k, n, period, i + 1);
            double s0 = (b[1] - a[1]) / (b[0] - a[0]), s1 = (c[1] - b[1]) / (c[0] - b[0]);
            m[i] = s0 * s1 <= 0 ? 0 : 2 * s0 * s1 / (s0 + s1);
        }
        return x -> {
            double t = mod(x, period);
            int i = -1;
            while (key(k, n, period, i + 1)[0] <= t) i++;
            double[] a = key(k, n, period, i), b = key(k, n, period, i + 1);
            double h = b[0] - a[0];
            return hermite((t - a[0]) / h, a[1], m[Math.floorMod(i, n)] * h, b[1], m[Math.floorMod(i + 1, n)] * h);
        };
    }

    private static double[] key(double[] k, int n, double period, int i) {
        int q = Math.floorDiv(i, n), j = Math.floorMod(i, n);
        return new double[] {k[j * 2] + q * period, k[j * 2 + 1]};
    }

    public static double hermite(double u, double p, double mp, double q, double mq) {
        double u2 = u * u, u3 = u2 * u;
        return (2 * u3 - 3 * u2 + 1) * p + (u3 - 2 * u2 + u) * mp + (3 * u2 - 2 * u3) * q + (u3 - u2) * mq;
    }

    /** Open curve through {x, value} keys with the given slopes at both ends. */
    public static Fn path(double m0, double m1, double... k) {
        int n = k.length / 2;
        double[] m = new double[n];
        for (int i = 0; i < n; i++) m[i] = i == 0 ? m0 : i == n - 1 ? m1 : (k[i * 2 + 3] - k[i * 2 - 1]) / (k[i * 2 + 2] - k[i * 2 - 2]);
        return x -> {
            int i = 0;
            while (i < n - 2 && x > k[i * 2 + 2]) i++;
            double h = k[i * 2 + 2] - k[i * 2];
            return hermite((x - k[i * 2]) / h, k[i * 2 + 1], m[i] * h, k[i * 2 + 3], m[i + 1] * h);
        };
    }
}
