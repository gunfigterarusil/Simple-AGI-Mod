package com.rayman.language;

/**
 * Ukrainian numerals 0-999 for coordinate reporting and counting.
 */
public final class UkrainianNumerals {

    // Cardinal numbers 0-9
    public static final String[] UNITS = {
        "нуль", "один", "два", "три", "чотири",
        "п'ять", "шість", "сім", "вісім", "дев'ять"
    };

    // Teens 10-19
    public static final String[] TEENS = {
        "десять", "одинадцять", "дванадцять", "тринадцять", "чотирнадцять",
        "п'ятнадцять", "шістнадцять", "сімнадцять", "вісімнадцять", "дев'ятнадцять"
    };

    // Tens 20-90
    public static final String[] TENS = {
        "", "", "двадцять", "тридцять", "сорок",
        "п'ятдесят", "шістдесят", "сімдесят", "вісімдесят", "дев'яносто"
    };

    // Hundreds 100-900
    public static final String[] HUNDREDS = {
        "", "сто", "двісті", "триста", "чотириста",
        "п'ятсот", "шістсот", "сімсот", "вісімсот", "дев'ятсот"
    };

    /**
     * Convert integer 0-999 to Ukrainian cardinal words.
     */
    public static String cardinal(int n) {
        if (n < 0 || n > 999) throw new IllegalArgumentException("Only 0-999 supported");
        if (n == 0) return UNITS[0];

        StringBuilder sb = new StringBuilder();
        int h = n / 100;
        int t = (n % 100) / 10;
        int u = n % 10;

        if (h > 0) sb.append(HUNDREDS[h]).append(" ");
        if (t == 1) {
            sb.append(TEENS[u]).append(" ");
        } else {
            if (t > 1) sb.append(TENS[t]).append(" ");
            if (u > 0) sb.append(UNITS[u]).append(" ");
        }
        return sb.toString().trim();
    }

    /**
     * Report coordinates: "x: п'ятдесят, y: шістдесят чотири, z: сто двадцять вісім"
     */
    public static String coordinate(int x, int y, int z) {
        return String.format("x: %s, y: %s, z: %s",
                cardinal(Math.abs(x)), cardinal(Math.abs(y)), cardinal(Math.abs(z)));
    }

    /**
     * Direction report: "на п'ятдесят північ-схід"
     */
    public static String direction(int dx, int dz) {
        String dirX = dx > 0 ? "схід" : (dx < 0 ? "захід" : "");
        String dirZ = dz > 0 ? "північ" : (dz < 0 ? "південь" : "");
        int dist = (int) Math.sqrt(dx * dx + dz * dz);
        if (dist == 0) return "тут";
        return "на " + cardinal(dist) + " " + dirX + "-" + dirZ;
    }

    /**
     * Distance in blocks: "відстань п'ятдесят блоків"
     */
    public static String distance(int blocks) {
        return "відстань " + cardinal(blocks) + " блоків";
    }
}
