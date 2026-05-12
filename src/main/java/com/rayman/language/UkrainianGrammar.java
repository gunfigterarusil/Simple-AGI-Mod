package com.rayman.language;

/**
 * Ukrainian grammar: noun declension, verb conjugation, adjective agreement.
 */
public final class UkrainianGrammar {

    // --- Cases (7) ---
    public enum GrammaticalCase {
        NOMINATIVE,    // хто/що?
        GENITIVE,      // кого/чого?
        DATIVE,        // кому/чому?
        ACCUSATIVE,    // кого/що?
        INSTRUMENTAL,  // ким/чим?
        LOCATIVE,      // на кому/на чім?
        VOCATIVE       // о!
    }

    // --- Gender ---
    public enum Gender { MASCULINE, FEMININE, NEUTER }

    // --- Number ---
    public enum GrammaticalNumber { SINGULAR, PLURAL }

    /**
     * Decline a noun stem. Simplified for bot use.
     * Example: declineNoun("зомб", Gender.MASCULINE, GrammaticalNumber.SINGULAR, GrammaticalCase.GENITIVE) → "зомбі"
     */
    public static String declineNoun(String stem, Gender gender, GrammaticalNumber number, GrammaticalCase c) {
        boolean plural = number == GrammaticalNumber.PLURAL;
        if (!plural && gender == Gender.MASCULINE) {
            switch (c) {
                case NOMINATIVE: return stem;
                case GENITIVE: return stem + "а";
                case DATIVE: return stem + "у";
                case ACCUSATIVE: return stem + "а";
                case INSTRUMENTAL: return stem + "ом";
                case LOCATIVE: return stem + "і";
                case VOCATIVE: return stem + "у";
            }
        } else if (!plural && gender == Gender.FEMININE) {
            switch (c) {
                case NOMINATIVE: return stem + "а";
                case GENITIVE: return stem + "и";
                case DATIVE: return stem + "і";
                case ACCUSATIVE: return stem + "у";
                case INSTRUMENTAL: return stem + "ою";
                case LOCATIVE: return stem + "і";
                case VOCATIVE: return stem + "о";
            }
        } else if (!plural && gender == Gender.NEUTER) {
            switch (c) {
                case NOMINATIVE: return stem + "о";
                case GENITIVE: return stem + "а";
                case DATIVE: return stem + "у";
                case ACCUSATIVE: return stem + "о";
                case INSTRUMENTAL: return stem + "ом";
                case LOCATIVE: return stem + "і";
                case VOCATIVE: return stem + "о";
            }
        }
        return stem;
    }

    /**
     * Conjugate verb. Simplified for 1st person singular/plural.
     * Example: conjugateVerb("йти", 1, false) → "йду"
     */
    public static String conjugateVerb(String infinitive, int person, boolean plural) {
        if (infinitive.endsWith("ти")) {
            String stem = infinitive.substring(0, infinitive.length() - 2);
            if (person == 1 && !plural) return stem + "у";
            if (person == 2 && !plural) return stem + "иш";
            if (person == 3 && !plural) return stem + "е";
            if (person == 1 && plural) return stem + "емо";
            if (person == 2 && plural) return stem + "ете";
            if (person == 3 && plural) return stem + "уть";
        }
        return infinitive;
    }

    /**
     * Agree adjective with noun gender/number.
     * Example: agreeAdjective("велик", Gender.FEMININE, GrammaticalNumber.SINGULAR) → "велика"
     */
    public static String agreeAdjective(String stem, Gender gender, GrammaticalNumber number) {
        if (number == GrammaticalNumber.PLURAL) return stem + "і";
        return switch (gender) {
            case MASCULINE -> stem + "ий";
            case FEMININE -> stem + "а";
            case NEUTER -> stem + "е";
        };
    }
}
