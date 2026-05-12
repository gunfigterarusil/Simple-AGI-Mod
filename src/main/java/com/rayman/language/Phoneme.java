package com.rayman.language;

/**
 * The finite alphabet of vocalisation symbols — 16 values.
 *
 * Names are mnemonic mnemonics only. No code assigns semantic meaning to any
 * specific phoneme; all meaning emerges from association with experienced situations.
 *
 * The 16-value size maps cleanly to a nibble (4 bits), making compact encoding
 * of utterances trivial (see Utterance.compactKey()).
 *
 * Groupings are comments for human readability:
 *   0–3  high-energy / alarm family
 *   4–7  low-energy / calm family
 *   8–11 mid-energy / attention family
 *   12–15 contact / social family
 */
public enum Phoneme {
    KA, RA, SHA, HA,
    MA, NA, WU, HU,
    TA, SA, VA, LA,
    OO, EE, AY, OH;

    public static final int COUNT = 16;

    /** Cached values array — avoids repeated allocation on hot paths. */
    public static final Phoneme[] VALUES = values();

    /** Return the phoneme for the given ordinal, masked to 0–15. */
    public static Phoneme of(int index) {
        return VALUES[index & 0xF];
    }
}
