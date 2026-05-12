package com.rayman.language;

import net.minecraft.util.RandomSource;

import java.util.Arrays;

/**
 * An immutable sequence of 1–3 phonemes representing one "word".
 *
 * Two Utterances are equal iff their phoneme sequences are identical.
 * The compact key (p0 | p1<<4 | p2<<8) is collision-free for all
 * valid combinations within the 16-phoneme alphabet and 3-phoneme max length.
 */
public final class Utterance {

    /** Raw phoneme indices, length 1–3. Each value is in [0, 15]. */
    public final int[] phonemes;

    private Utterance(int[] phonemes) {
        this.phonemes = phonemes;
    }

    // ── Factories ──────────────────────────────────────────────────────────

    public static Utterance of(int p0) {
        return new Utterance(new int[]{ p0 & 0xF });
    }

    public static Utterance of(int p0, int p1) {
        return new Utterance(new int[]{ p0 & 0xF, p1 & 0xF });
    }

    public static Utterance of(int p0, int p1, int p2) {
        return new Utterance(new int[]{ p0 & 0xF, p1 & 0xF, p2 & 0xF });
    }

    /**
     * Generate a random utterance of the requested length (clamped 1–3)
     * using a mob's own RandomSource for reproducibility within a session.
     */
    public static Utterance random(RandomSource rng, int length) {
        length = Math.max(1, Math.min(3, length));
        int[] ph = new int[length];
        for (int i = 0; i < length; i++) ph[i] = rng.nextInt(Phoneme.COUNT);
        return new Utterance(ph);
    }

    public int length() { return phonemes.length; }

    /**
     * Reconstruct an Utterance from a raw phoneme int array (used during deserialization).
     * Returns null if the array is null, empty, or longer than 3.
     */
    public static Utterance fromPhonemes(int[] ph) {
        if (ph == null || ph.length == 0 || ph.length > 3) return null;
        if (ph.length == 1) return of(ph[0]);
        if (ph.length == 2) return of(ph[0], ph[1]);
        return of(ph[0], ph[1], ph[2]);
    }

    /**
     * Compact integer key for use as a HashMap key.
     * Encodes up to 3 nibbles: p0 | p1<<4 | p2<<8.
     * Unique for all valid (length, phoneme[]) combinations.
     */
    public int compactKey() {
        int k = phonemes[0];
        if (phonemes.length > 1) k |= phonemes[1] << 4;
        if (phonemes.length > 2) k |= phonemes[2] << 8;
        return k;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Utterance u)) return false;
        return Arrays.equals(phonemes, u.phonemes);
    }

    @Override
    public int hashCode() { return compactKey(); }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < phonemes.length; i++) {
            if (i > 0) sb.append('-');
            sb.append(Phoneme.of(phonemes[i]).name());
        }
        return sb.append(']').toString();
    }
}
