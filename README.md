# simple-AGI — Emergent Artificial Intelligence for Minecraft

> **Minecraft Forge 1.20.1 · Java 17 · Mod ID: `simple_agi`**

**simple-AGI** замінює стандартний ІІ мобів Minecraft повноцінним когнітивним пайплайном:

```
Тіло → Гормони → Емоції → Пам'ять → MindContext → Рішення → Дія
```

Кожен AGI-кієкт (mob) має власний мозок із емоціями, пам'яттю, гормонами, соціальними зв'язками, просторовою картой переконань, інстинктами та генетично успадкованими рисами виду. Система повністю стохастична — два однакові моби в однакових умовах зроблять різні вибори, створюючи ефект живої екосистеми.

---

## Зміст

- [Функціонал](#функціонал)
- [Механізми роботи](#механізми-роботи)
- [Архітектура](#архітектура)
- [Команди](#команди)
- [Технічні деталі](#технічні-деталі)
- [Вимоги](#вимоги)
- [Встановлення](#встановлення)
- [Швидкий старт](#швидкий-старт)

---

## Функціонал

### 1. Когнітивний стек мобів (7 шарів)

| Шар | Компонент | Опис |
|-----|-----------|------|
| **Шар 1** | Тіло / Сприйняття | Здоров'я, рух, атака, сканування оточення |
| **Шар 2** | Гормони / Емоції | 7 гормонів → 8 емоцій (страх, горе, самотність, впевненість тощо) |
| **Шар 3** | Пам'ять | Епізодична пам'ять із емоційним вагуванням, постійне збереження на диск |
| **Шар 4** | Соціум | Сигнальне поле, обмін емоціями, бонди, міжвидова диспозиція |
| **Шар 5** | Когніція | MindContext (50+ полів), DecisionEngine (16 блоків правил), рольова система |
| **Шар 6** | Рішення | ActionField із softmax + стохастичний sample (NE argmax!) |
| **Шар 7** | Виконання | MobAgentBody — рух, атака, втеча, зупинка |

### 2. Емоції та гормони

**7 гормонів:**
- `adrenaline` — швидкий сплеск при загрозі
- `cortisol` — хронічний стрес
- `dopamine` — винагорода за дослідження
- `serotonin` — стабільність середовища
- `oxytocin` — соціальна близькість
- `hormoneAggression` — бойова готовність
- `melatonin` — нічний цикл

**8 емоцій:**
- `fear` (страх), `confidence` (впевненість), `grief` (горе),
- `loneliness` (самотність), `comfort` (комфорт), `peacefulness` (благість),
- `boredom` (нудьга), `stress` (стрес)

### 3. Пам'ять та просторова карта

- **MemorySystem** — епізодична пам'ять із вагованою важливістю (max 100 подій). Важливість = base × (1 + fear + adrenaline × 0.5). Події затухають із часом.
- **WorldModel** — просторова карта переконань (`8-блоковая сітка`). Кожна зона має: `danger`, `food`, `safety`, `familiarity` — усі з часовим затуханням.
- **PersistentMemoryManager** — збереження на диск у JSON: `cognitive_data/entity/<uuid>.json`, `species/<type>.json`, `world/danger_zone.json`.

### 4. Соціальна система

- **LocalSignalField** — просторове сигнальне поле (`DANGER`, `FOOD`, `ATTACK`, `HELP`, `SAFE`, `RETREAT`). Сигнали затухають (~143 тіків).
- **SocialExchangeSystem** — передача емоцій між мобами (зараження страхом/теплом), посилення бондів.
- **AttachmentSystem** — дім + бонди до союзників. Горе при смерті союзника ураховує силу бонду.
- **ResourceExchangeSystem** — обмін предметами між мобами (`OFFER_ITEM`, `ACCEPT_ITEM`).

### 5. Міжпоколінна пам'ять виду

- **SpeciesKnowledgeStore** — успадковує риси між поколіннями:
  - `caution` (обережність), `aggression` (агресивність), `curiosity` (цікавість)
  - `playerHostility` (ворожість до гравців)
  - `generations` — лічильник поколінь
- При смерті моба риси із 70% вагою передаються наступному поколінню.

### 6. Виникаюча мова (Emergent Language)

- **Phoneme** — 16-символьний алфавіт (4 групи енергії).
- **Utterance** — слово (1–3 фонеми), унікальний int-ключ для O(1) lookup.
- **LexiconEntry** — вектор значень (6 слотів: DANGER, FOOD, SAFE, ATTACK, RETREAT, CONTACT).
- Мова виникає спонтанно: моб бачить загрозу → видає звук → сусід чує в той самий тік під час загрози → асоціація закріплюється → загальний лексикон.
- Слова, набрані впевненість `>= 0.55`, успадковуються між поколіннями.

### 7. Будівельна система (Build System)

- **BuildPlanner** + **BuildExecutor** — планування та виконання будівництва.
- Бот може будувати з шаблонів: `shelter`, `small_house`, `farm`, `wall`, `pillar`.
- З перевірками: перевірка інвентаря, контролі залипання, повторні спроби.

### 8. Оцінка балансу сил (GroupCapabilityModel)

- Сканування `20 блоків` для визначення союзників і загроз.
- Стани: `DOMINANT` (ratio > 1.4), `CONTESTED` (0.5–1.4), `VULNERABLE` (< 0.5), `ALONE`.
- Впливає на FLEE/ATTACK у DecisionEngine.

### 9. Рольова система (RoleSystem)

Автоматично призначається за контекстом:
- `LEADER` — домінантна група → broadcasts ATTACK
- `SCOUT` — високий dopamine → EXPLORE ↑
- `ATTACKER` — агресивний стан → ATTACK ↑
- `DEFENDER` — захист союзників
- `FOLLOWER` — слідування за лідером

### 10. Травматичне поширення (Trauma Propagation)

При смерті моба в радіусі 24 блоків:
- Свідки отримують fear + grief (з послабленням за відстань).
- Союзники отримують allyBonus + bondGrief (залежно від бонду).
- RevengeMotive активується.
- Adrenaline + emotional memory log + WorldModel event `DEATH`.

---

## Механізми роботи

### Повний цикл роботи мозку (за серверний тік)

```
SERVER TICK (кожні N тіків)
│
├─ AttachedMobController → цикл по всіх AGENTS (до 150)
│   │
│   ├─ 1. ТІЛО:     Homeostasis.quickTick(), FeelingsSystem.tick(), RevengeMotive.tick()
│   ├─ 2. СОЦІУМ:   SocialExchange (кожні 40 тіків)
│   ├─ 3. ЗАГРОЗА:   findNearestThreat() → пам'ять → DANGER/HELP сигнал → WorldModel
│   ├─ 3b. WORLDMODEL: markVisited(); tick() (кожні 20 тіків)
│   ├─ 4. ЧАС:       dayTime, isNight, isSunset, isSunrise
│   ├─ 5. ГРУПА:     GroupCapabilityModel (кожні 30 тіків)
│   ├─ 6. ПОМСТА:    RevengeMotive.getKillerEntity()
│   ├─ 7. СИГНАЛИ:   LocalSignalField.senseIntensity ×6 типів
│   ├─ 7a. ПІШУГА:   scanNearestFood (кожні 25 тіків)
│   ├─ 7b. ЗОНИ:     findSafeZone / findFoodZone (кожні 40 тіків)
│   ├─ 8. MindContext:  повний знімок (50+ полів)
│   ├─ 9. DecisionEngine: 16 блоків правил → ActionField
│   ├─ 10. ProfileBias: вид-специфічні інстинкти
│   ├─ 11. RoleSystem: роль → окремий зсув поля
│   ├─ softmaxNormalize() → sample() → ActionIntent
│   ├─ 12. executeForMob(): MobAgentBody виконує дію
│   ├─ 13. MicroBehavior (якщо IDLE/EXPLORE)
│   └─ 14. MemoryDecay: decayEntityRecords() + decayImportance()
```

### DecisionEngine (16 блоків правил)

| Блок | Опис | Ключові фактори |
|------|------|-----------------|
| Блок 1 | **FLEE** | fear × 0.45, cortisol × 0.20, critical health < 25% |
| Блок 2 | **ATTACK** | aggressionTrait × 0.30, hormoneAggression × 0.35, adrenaline × 0.20 |
| Блок 3 | **EXPLORE** | curiosityTrait × 0.30, dopamine × 0.25, boredom × 0.25 |
| Блок 4 | **IDLE** | peacefulness × 0.30, grief × 0.45 (паралізація) |
| Блок 5 | **EAT / MOVE_TO_FOOD** | hungerRatio × 0.60, nearestFood bonus |
| Блок 6 | **Cave penalty** | isInCave + dark → FLEE↑, IDLE↑ у non-aggressor |
| Блок 7 | **Semantic food** | semanticFoodScore > 0.1 → EXPLORE↑ |
| Блок 8-11 | **Сигнальні блоки** | sigDanger, sigFood, sigAttack, sigHelp, sigSafe, sigRetreat |
| Блок 12 | **Home pull** | homesickness > 0.3 → MOVE_TO(home) |
| Блок 13 | **Temporal** | isNight + avoidsSun → IDLE↑, FLEE↑ |
| Блок 14 | **Revenge** | revengeMotive > 0.4 → ATTACK(revengeTarget) |
| Блок 15 | **GroupCapability** | DOMINANT → ATTACK↑; VULNERABLE → FLEE↑ |
| Блок 16 | **WorldModel Phase 9** | zoneDanger > 0.35 → FLEE↑; familiarity < 0.05 → EXPLORE↑ |

### Стохастичність

`ActionField.sample()` використовує softmax + випадковий sample замість argmax. Це означає, що **жоден моб не є передбачуваним** — один і той самий моб у тих самих умовах може обрати різні дії, відповідно до пружної розподілу ймовірностей.

---

## Архітектура

### Структура проєкту

```
src/main/java/com/rayman/
├── action/
│   ├── ActionExecutor.java      — Виконавець дій (рух, атака, втеча, їжа, дослідження)
│   ├── ActionField.java         — Поле ваг імовірностей (softmax + sample)
│   └── ActionIntent.java        — Інтент дії (з ціллю)
├── ai/
│   ├── AttachedMobController.java  ← ЦЕНТРАЛЬНИЙ ОРКЕСТРАТОР
│   ├── AgiGoal.java              — Minecraft Goal API wrapper
│   └── AIController.java         — Контролер BotEntity
├── body/
│   ├── BotEntity.java            — Спеціальна сутність AI-бота
│   ├── MobAgentBody.java         — Рух/атака/стоп для будь-якого Mob
│   ├── AgentBody.java            — Базовий інтерфейс для тіл
│   ├── InventorySystem.java      — Управління інвентарем
│   └── core/
│       ├── Homeostasis.java      — Агрегатор тілесного стану
│       ├── HormoneSystem.java    — 7-гормональна система
│       ├── FeelingsSystem.java   — 8-емоційна система
│       ├── InstinctSystem.java   — Базові інстинкти
│       ├── ReflexSystem.java     — Рефлекси
│       ├── NervousSystem.java    — Нервова система
│       ├── FatigueSystem.java    — Втома
│       ├── PainSystem.java       — Біль
│       └── TemperatureSystem.java — Температура
├── core/
│   ├── MindContext.java          ← ЗНІМОК КОГНІТИВНОГО СТАНУ (50+ полів)
│   ├── DecisionEngine.java       ← 16 БЛОКІВ ПРАВИЛ
│   ├── ActionScheduler.java      — Планувальник дій
│   ├── AttentionSystem.java      — Система уваги
│   ├── GoalSystem.java           — Цілі
│   ├── MotivationSystem.java     — Мотивація
│   ├── PredictionSystem.java     — Прогнозування
│   ├── FailureModel.java         — Модель невдач
│   ├── StabilityGovernor.java    — Стабільність поведінки
│   ├── SkillSystem.java          — Навички
│   ├── GroupCapabilityModel.java — Оцінка балансу сил
│   ├── RevengeMotive.java        — Мотив помсти
│   ├── RoleSystem.java           — Рольова система
│   ├── CognitiveLayer.java       — Інтерфейс когнітивного шару
│   └── MicroBehaviorSystem.java  — Дрібні анімації
├── memory/
│   ├── MemorySystem.java           — Епізодична пам'ять
│   └── PersistentMemoryManager.java — Постійне збереження JSON
├── perception/
│   ├── PerceptionSystem.java       — Система сприйняття
│   ├── AttentionFocus.java         — Фокус уваги (central/peripheral)
│   ├── VisualMemory.java           — Візуальна пам'ять
│   ├── VisibilityResolver.java     — Розв'язання видимості
│   ├── DynamicVisibility.java      — Динамічна видимість
│   └── PerceptionResult.java       — Результат сприйняття
├── personality/
│   ├── Personality.java            — Особистість
│   ├── FeelingsSystem.java         — Емоційна система
│   └── SelfModel.java              — Модель самого себе
├── social/
│   ├── LocalSignalField.java       — Просторове сигнальне поле
│   ├── SocialExchangeSystem.java   — Обмін емоціями
│   ├── AttachmentSystem.java       — Бонди та дім
│   ├── SocialMemory.java           — Диспозиція до істот
│   ├── SpeciesKnowledgeStore.java  — Міжпоколінна пам'ять
│   ├── SpeciesMind.java            — Успадковані риси
│   ├── MobBehaviorProfile.java     — Профіль поведінки виду
│   ├── CognitiveTier.java          — Когнітивний рівень
│   └── ResourceExchangeSystem.java — Обмін предметами
├── language/
│   ├── LanguageSystem.java         — Мовний процесор
│   ├── Phoneme.java                — 16-символьний алфавіт
│   ├── Utterance.java              — Слово (1–3 фонеми)
│   ├── LexiconEntry.java           — Вхід у лексикон (вектор значень)
│   ├── SpeciesLexicon.java         — Лексикон виду
│   ├── Ukrainian*                  — Розширення для української мови
│   └── OntologicalRoot.java        — Онтологічний корінь
├── build/
│   ├── BuildPlanner.java           — Планування будівництва
│   ├── BuildExecutor.java          — Виконання будівництва
│   ├── BuildValidator.java         — Валідація плану
│   └── BuildProgress.java          — Відстеження прогресу
├── structure/
│   ├── StructureTemplate.java      — Шаблон будівлі
│   └── TemplateLibrary.java        — Бібліотека шаблонів
├── world/
│   ├── WorldModel.java             — Просторова карта переконань
│   └── WorldState.java             — Держава світу
├── SimpleAgi.java                ← Головний клас мода
├── Config.java                   Конфігурація
└── ARCHITECTURE.md               Повна архітектурна документація
```

---

## Команди

| Команда | Опис |
|---------|------|
| `/gamerule globalCognition true/false` | Авто-прикріплення AGI до всіх нових мобів |
| `/simpleagi spawn` | Створити BotEntity |
| `/simpleagi kill` | Видалити BotEntity |
| `/simpleagi attach` | Прикріпити AGI до моба в прицілі |
| `/simpleagi attach_type <type> [radius]` | Прикріпити AGI до всіх мобів типу |
| `/simpleagi detach` | Відкріпити AGI від моба в прицілі |
| `/simpleagi detach_all` | Відкріпити всі агенти |
| `/simpleagi agents` | Кількість активних агентів |
| `/simpleagi build <template>` | Розпочати будівництво (shelter, small_house, farm, wall, pillar) |
| `/simpleagi build_stop` | Зупинити будівництво |

### Конфігурація (config/simple_agi-common.toml):
```toml
aiTickInterval = 5   # Інтервал AI-тіків (сервер-тіків)
maxAgents = 150    # Максимум активних AGI-мобів (1–1000)
```

---

## Технічні деталі

### Performance & Optimization

- **LOD (Level of Detail):**
  - `0–32 блоків` → повна AI
  - `32–64 блоків` → половинна частота (skip 1/2)
  - `>64 блоків` → чверть частота (skip 3/4)
- **Staggering:** Кожен моб має унікальний `phase = gameTime + mob.getId()`, тому всі операції з різними інтервалами рознесені по часу.
- **Chunk boundary guard:** Пропуск мобів у进展情况ванних чанках.
- **ConcurrentHashMap:** Усі static мапи використовують `ConcurrentHashMap` для потокобезпечності.

### Когнітивні рівні (CognitiveTier)

| Tier | lvl | maxPhon | lexCap | shareWds | memCap | wmRes | canTrade |
|------|-----|---------|--------|----------|--------|-------|----------|
| PRIMITIVE   | 1 | 0 |  0 |  0 |  20 | 32 блоки | false |
| SIMPLE      | 2 | 1 | 12 |  0 |  40 | 16 блоків| false |
| SOCIAL      | 3 | 2 | 24 |  4 |  60 | 8 блоків | true  |
| INTELLIGENT | 4 | 3 | 48 |  8 |  80 | 6 блоків | true  |
| SAPIENT     | 5 | 3 | 96 | 16 | 200 | 4 блоки  | true  |

---

## Вимоги

- **Minecraft:** 1.20.1
- **Forge:** наприклад, 47.x
- **Java:** 17+
- **Gradle:** 8.8+

## Встановлення

1. Склонуйте репозиторій.
2. Відкрийте у IDE (IntelliJ IDEA / Eclipse / VS Code).
3. Виконайте `./gradlew build` (або `gradlew.bat build` на Windows).
4. Отримайте `.jar` у `build/libs/simple_agi-<версія>.jar`.
5. Покладіть JAR у папку `mods/` вашого профілю Minecraft.
6. Запустіть гру з Forge.

## Швидкий старт

1. Створіть світ.
2. Увімкніть глобальне когнітивне підключення: `/gamerule globalCognition true` (або прикріпіть AGI вручну: дивіться на моба і виконайте `/simpleagi attach`).
3. Всі моби відте мають власний мозок, емоції, пам'ять і навіть мову!
4. Використайте `/simpleagi agents` щоб відстежувати кількість активних агентів.
5. Для будівництва: `/simpleagi build shelter`.

---

## Ліцензія

Всі права захищено, автор: bruhasub

---

> **Примітка:** Для повної архітектурної документації див. [ARCHITECTURE.md](ARCHITECTURE.md) (включає ASCII-схеми, матриці впливів, детальні схеми зв'язків між компонентами та повний опис кожного когнітивного шару).
