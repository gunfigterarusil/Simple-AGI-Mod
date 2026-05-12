package com.rayman.language;

import net.minecraft.core.BlockPos;
import java.util.Random;

/**
 * Ukrainian spatial/situational communication for bot coordination.
 * Bots report positions, directions, and observations using Ukrainian phrases.
 * Integrates with UkrainianNumerals for coordinates and UkrainianVocabulary for words.
 */
public final class UkrainianCoordinateLanguage {

    private static final Random RNG = new Random();

    // --- Position reporting ---

    public static String reportPosition(BlockPos pos) {
        return String.format("на позиції x: %s, y: %s, z: %s",
            UkrainianNumerals.cardinal(Math.abs(pos.getX())),
            UkrainianNumerals.cardinal(Math.abs(pos.getY())),
            UkrainianNumerals.cardinal(Math.abs(pos.getZ())));
    }

    public static String reportPosition(int x, int y, int z) {
        return String.format("на позиції x: %s, y: %s, z: %s",
            UkrainianNumerals.cardinal(Math.abs(x)),
            UkrainianNumerals.cardinal(Math.abs(y)),
            UkrainianNumerals.cardinal(Math.abs(z)));
    }

    // --- Sighting / observation ---

    public static String sighting(String target, int distance, int dx, int dz) {
        return "бачу " + target + " " + UkrainianNumerals.distance(distance) + " " + UkrainianNumerals.direction(dx, dz);
    }

    // --- Danger (with curse if critical) ---

    public static String danger(String threat, int distance, int dx, int dz, float healthRatio, boolean panicking) {
        boolean critical = healthRatio < 0.25f || panicking;
        if (critical) {
            String curse = UkrainianVocabulary.pick(UkrainianVocabulary.Concept.CURSE, RNG);
            return curse + "! " + threat + "! тікай!";
        }
        return "небезпека! " + threat + " " + UkrainianNumerals.distance(distance);
    }

    // --- Help / resources ---

    public static String help(BlockPos pos) {
        return "допомога! " + reportPosition(pos);
    }

    public static String resourceFound(String item, BlockPos pos) {
        return "знайшов " + item + " " + reportPosition(pos);
    }

    // --- Trade ---

    public static String tradeOffer(String give, String receive) {
        return "даю " + give + " за " + receive;
    }

    public static String tradeAccept() {
        return "добре, беру";
    }

    public static String tradeRefuse() {
        return "ні, дякую";
    }

    // --- Movement ---

    public static String movingTo(String target) {
        return "йду до " + target;
    }

    public static String arrivedAt(String target) {
        return "прийшов до " + target;
    }

    // --- Combat ---

    public static String attack(String target) {
        return "атакую " + target;
    }

    public static String retreat(String from) {
        return "тікую від " + from;
    }

    // --- Status ---

    public static String lowHealth() {
        return "погано... здоров'я...";
    }

    public static String hungry() {
        return "голодний... їжа...";
    }

    public static String tired() {
        return "втомився... відпочити...";
    }

    // --- Cursing (only when situation is critical) ---

    public static String curseWhenCritical(float pain, float healthRatio, boolean panicking) {
        if (healthRatio < 0.25f || pain > 0.6f || panicking) {
            return UkrainianVocabulary.pick(UkrainianVocabulary.Concept.CURSE, RNG);
        }
        return null;
    }
}
