package com.rayman.language;

import java.util.Random;

/**
 * Ukrainian phonology for emergent bot language generation.
 * Provides consonants, vowels, and syllable structure.
 */
public final class UkrainianPhonology {

    // --- Hard consonants ---
    public static final String[] HARD_CONSONANTS = {
        "б", "в", "г", "ґ", "д", "ж", "з", "к", "м", "н", "п", "р", "с", "т", "х", "ц", "ч", "ш", "щ"
    };
    
    // --- Soft consonants ---
    public static final String[] SOFT_CONSONANTS = {
        "бь", "вь", "дь", "зь", "ль", "мь", "нь", "рь", "сь", "ть"
    };
    
    // --- Vowels ---
    public static final String[] VOWELS = { "а", "о", "у", "и", "е", "і" };
    public static final String[] HARD_VOWELS = { "а", "о", "у", "и" };
    public static final String[] SOFT_VOWELS = { "е", "і", "я", "є", "ї", "ю" };
    
    private static final Random RNG = new Random();

    /**
     * Generate a random Ukrainian syllable (C)(C)V(C)
     */
    public static String generateSyllable(Random rng) {
        boolean hardStart = rng.nextBoolean();
        String consonant = hardStart 
            ? HARD_CONSONANTS[rng.nextInt(HARD_CONSONANTS.length)]
            : SOFT_CONSONANTS[rng.nextInt(SOFT_CONSONANTS.length)];
        String vowel = hardStart 
            ? HARD_VOWELS[rng.nextInt(HARD_VOWELS.length)]
            : SOFT_VOWELS[rng.nextInt(SOFT_VOWELS.length)];
        return consonant + vowel;
    }

    /**
     * Generate a phonetically pleasant word (2-4 syllables)
     */
    public static String generateWord(Random rng, int syllableCount) {
        StringBuilder word = new StringBuilder();
        for (int i = 0; i < syllableCount; i++) {
            word.append(generateSyllable(rng));
        }
        return word.toString();
    }

    /**
     * Map abstract Phoneme to Ukrainian letter group
     */
    public static String phonemeToUkrainian(Phoneme phoneme) {
        return switch (phoneme) {
            case KA -> "ка";
            case RA -> "ра";
            case SHA -> "ша";
            case HA -> "ха";
            case MA -> "ма";
            case NA -> "на";
            case WU -> "у";
            case HU -> "ху";
            case TA -> "та";
            case SA -> "са";
            case VA -> "ва";
            case LA -> "ла";
            case OO -> "о";
            case EE -> "е";
            case AY -> "ай";
            case OH -> "о";
        };
    }
}
