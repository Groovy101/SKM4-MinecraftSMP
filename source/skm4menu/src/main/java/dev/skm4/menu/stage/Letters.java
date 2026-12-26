package dev.skm4.menu.stage;

/** The pixel letters of the menu: capitals of 5 x 7 pixels, 6 pixels apart. */
public final class Letters {
    /** One sign, then its seven rows as letters: A = 0, B = 1 and so on, five bits each. */
    private static final String FONT = "0ORTVZRO1EMEEEEO2ORBGIQ`3ORBGBRO4CGKS`CC5`Q_BBRO6GIQ_RRO7`BCEEEE8ORRORRO9ORRPBCMLQQQQQQ`OORRRRROAORR`RRRD_RRRRR_IOEEEEEONRZZVTTRGORQXRROMR\\VVRRRSPQQOBB_B_RR_RR_CORQQQROE`QQ_QQ`F`QQ_QQQHRRR`RRRJHCCCCSMKRSUYUSRP_RR_QQQQORRRVSNR_RR_USRT`EEEEEEURRRRRROVRRRRRKEWRRRVV\\RXRRKEKRRYRRKEEEEZ`BCEIQ` AAAAAAA.AAAAAMM'EEIAAAA!EEEEEAE,AAAAEEI?ORBGEAE:AEEAEEA+AEE`EEA-AAA`AAA%ZZCEITT\"KKKAAAA/BBCEIQQ(CEIIIEC)IECCCEI&MSUIVSN_AAAAAA`<CEIQIEC>IECBCEI=AA`A`AA#KK`K`KK*AEVOVEA[OIIIIIO]OCCCCCO;AEEAEEI@ORXVXQO";
    private static final int[][] ROWS = new int[128][];

    static {
        for (int i = 0; i < FONT.length(); i += 8) {
            int[] r = new int[7];
            for (int k = 0; k < 7; k++) r[k] = FONT.charAt(i + 1 + k) - 'A';
            ROWS[FONT.charAt(i)] = r;
        }
    }

    private Letters() {}

    public static int width(String s) { return Math.max(0, s.length() * 6 - 1); }
    public static int[] rows(char c) { c = Character.toUpperCase(c); return c < 128 && ROWS[c] != null ? ROWS[c] : ROWS['?']; }
    public static boolean knows(String s) { return s.chars().allMatch(c -> Character.toUpperCase(c) < 128 && ROWS[Character.toUpperCase(c)] != null); }

    /** Boxes for Baker.Decal: runs of pixels, so that a letter has few faces. */
    static float[] boxes(String s, int x, int y, float depth, int colour, int edge) {
        java.util.List<float[]> l = new java.util.ArrayList<>();
        for (int i = 0; i < s.length(); i++) {
            int[] r = rows(s.charAt(i));
            for (int j = 0; j < 7; j++) for (int b = 0; b < 5; b++) {
                if ((r[j] >> 4 - b & 1) == 0) continue;
                int n = 1;
                while (b + n < 5 && (r[j] >> 4 - b - n & 1) == 1) n++;
                l.add(new float[] {x + i * 6 + b, y + j, n, 1, depth, colour, edge});
                b += n;
            }
        }
        float[] o = new float[l.size() * 7];
        for (int i = 0; i < l.size(); i++) System.arraycopy(l.get(i), 0, o, i * 7, 7);
        return o;
    }
}
