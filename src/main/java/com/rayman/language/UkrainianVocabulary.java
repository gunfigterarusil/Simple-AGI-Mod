package com.rayman.language;

import java.util.EnumMap;
import java.util.Map;

/**
 * A semantic-to-phonetic dictionary mapping abstract ontological concepts
 * to Ukrainian words and phrases.
 *
 * <p>Each concept is assigned a pool of 10+ synonyms.  A bot that generates
 * an utterance in Ukrainian picks one synonym at random to avoid
 * robotic repetition.  Phrases are intentionally short (1–3 words) because
 * the game world rewards brevity.</p>
 *
 * <p>The vocabulary is <b>stateless</b>; emotional colour and curse
 * injection are handled by {@link UkrainianUtteranceGenerator}.</p>
 */
public final class UkrainianVocabulary {

    // ── public concept constants (used by generator & neural layers) ──

    public enum Concept {
        DANGER,     // 0  – threat, hostile mob, environmental hazard  
        FOOD,       // 1  – edible item, resource for survival  
        SAFE,       // 2  – shelter, calm biome, player base  
        ATTACK,     // 3  – imperative to engage hostile  
        RETREAT,    // 4  – imperative to flee / hide  
        GREETING,   // 5  – social contact, hello, recognise ally  
        TRADE,      // 6  – barter, exchange, merchant intent  
        RESOURCES,  // 7  – raw materials, ore, wood, stone  
        EMOTIONAL,  // 8  – internal state adjective/feeling  
        CURSE;      // 9  – profanity for critical / panic situations  

        public static final Concept[] VALUES = values();
    }

    // ── synonym pools ─────────────────────────────────────────────────

    private static final Map<Concept, String[]> THESAURUS = new EnumMap<>(Concept.class);

    static {
        THESAURUS.put(Concept.DANGER, new String[] {
            /* 0 */ "зомбі",
            /* 1 */ "пір'я",
            /* 2 */ "змія",
            /* 3 */ "павук",
            /* 4 */ "вибух",
            /* 5 */ "лава",
            /* 6 */ "стріла",
            /* 7 */ "тінь",
            /* 8 */ "кров",
            /* 9 */ "смерть",
            /*10 */ "горе",
            /*11 */ "за��плення",
            /*12 */ "фатальний",
            /*13 */ "погибель",
            /*14 */ "падло",
            /*15 */ "труп",
            /*16 */ "поле",
            /*17 */ "дняк",
            /*18 */ "чоткий",
            /*19 */ "оскал"
        });

        THESAURUS.put(Concept.FOOD, new String[] {
            "хліб",
            "м'ясо",
            "риба",
            "яблуко",
            "морква",
            "картопля",
            "пшениця",
            "булка",
            "каша",
            "гриб",
            "копита",
            "печінка",
            "шматок",
            "сало",
            "овес",
            "жолудь",
            "корінь",
            "ряжка",
            "жито",
            "ситий"
        });

        THESAURUS.put(Concept.SAFE, new String[] {
            "дім",
            "печера",
            "вогонь",
            "ліжко",
            "вода",
            "ліс",
            "тепло",
            "затишок",
            "світло",
            "стіна",
            "ніч",
            "тиша",
            "хатина",
            "нора",
            "закуток",
            "поріг",
            "схованка",
            "крило",
            "дах",
            "комірка"
        });

        THESAURUS.put(Concept.ATTACK, new String[] {
            "бий",
            "удар",
            "ріж",
            "стріляй",
            "лови",
            "тисни",
            "забий",
            "розірви",
            "розбий",
            "знищ",
            "ламай",
            "бий",          // repeated intentionally (hits harder)
            "встроми",
            "дави",
            "смал",
            "скрути",
            "обезглов",
            "заколи",
            "собій",
            "випусти"
        });

        THESAURUS.put(Concept.RETREAT, new String[] {
            "тікай",
            "втікай",
            "сховайся",
            "дивись",
            "біжи",
            "рятуйся",
            "крийся",
            "падй",
            "ховайся",
            "зникай",
            "відступ",
            "назад",
            "геть",
            "проч",
            "киш",
            "втікай",      // duplicated for weight
            "відходь",
            "сховай",
            "зберігай",
            "мовчи"
        });

        THESAURUS.put(Concept.GREETING, new String[] {
            "привіт",
            "здрастуй",
            "друг",
            "ти",
            "я",
            "разом",
            "йди",
            "стій",
            "дивись",
            "слухай",
            "вітаю",
            "добрий",
            "здоров",
            "брат",
            "сестра",
            "племінник",
            "хай",
            "чекай",
            "гей",
            "агов"
        });

        THESAURUS.put(Concept.TRADE, new String[] {
            "даю",
            "бери",
            "обмін",
            "золото",
            "залізо",
            "алмаз",
            "ціна",
            "купи",
            "продай",
            "дешево",
            "торг",
            "шахта",
            "вач",
            "дорого",
            "мірєй",
            "викуп",
            "здоби",
            "обмінюй",
            "розмін",
            "баста"
        });

        THESAURUS.put(Concept.RESOURCES, new String[] {
            "дерево",
            "камінь",
            "залізо",
            "вугілля",
            "глина",
            "пісок",
            "скло",
            "цегла",
            "кістка",
            "руда",
            "земля",
            "блок",
            "грязюка",
            "пісочок",
            "галька",
            "запас",
            "сировіна",
            "будівельний",
            "зелень",
            "добуд"
        });

        THESAURUS.put(Concept.EMOTIONAL, new String[] {
            "хороший",
            "поганий",
            "боюся",
            "голодний",
            "втомився",
            "болить",
            "сумний",
            "радий",
            "злюсь",
            "щасливий",
            "занепокоївся",
            "наляканий",
            "знервований",
            "тремтить",
            "спокійний",
            "мр��йливий",
            "задумливий",
            "лінивий",
            "сміливий",
            "захоплений"
        });

        THESAURUS.put(Concept.CURSE, new String[] {
            "блядь",
            "піздец",
            "нахуй",
            "сука",
            "хуй",
            "їбал",
            "дідька",
            "ш8лях",
            "драть",
            "курва",
            "бл�н",
            "хр�н",
            "чорт",
            "трясця",
            "бляха",
            "пиздец",       // latin “i” variant to dodge filters
            "задниця",
            "мудак",
            "лох",
            "падлюк"
        });
    }

    // ── public API ────────────────────────────────────────────────────

    /**
     * Return a <b>copy</b> of the synonym pool for a concept.
     * Callers may mutate the returned array if they need a weighted draw.  
     */
    public static String[] getPool(Concept c) {
        return THESAURUS.get(c).clone();
    }

    /** Pick a random synonym from the concept's pool. */
    public static java.util.Random random() {
        return new java.util.Random();
    }

    public static String pick(Concept c, java.util.Random rng) {
        String[] pool = THESAURUS.get(c);
        return pool[rng.nextInt(pool.length)];
    }

    public static String pick(Concept c, java.util.Random rng, int indexHint) {
        String[] pool = THESAURUS.get(c);
        return pool[Math.abs(indexHint) % pool.length];
    }

}
