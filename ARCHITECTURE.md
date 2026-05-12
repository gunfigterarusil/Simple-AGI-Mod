# simple-AGI — Архітектура мозку мобів
## Повна схема компонентів, зв'язків та потоків впливу

> Minecraft Forge 1.20.1 · Java 17 · mod ID `simple_agi`
>
> Мод замінює стандартний ІІ мобів повноцінним когнітивним пайплайном:
> тіло → гормони → емоції → пам'ять → MindContext → рішення → дія.

---

## 1. МЕГАСХЕМА: ПОВНИЙ ЦИКЛ РОБОТИ МОЗКУ

```
╔══════════════════════════════════════════════════════════════════════════════════╗
║                           SERVER TICK  (кожні N тіків)                         ║
╠══════════════════════════════════════════════════════════════════════════════════╣
║                                                                                  ║
║  ┌─────────────────────────────────────────────────────────────────────────┐    ║
║  │                    AttachedMobController                                │    ║
║  │   (центральний оркестратор; один на весь сервер)                        │    ║
║  │                                                                         │    ║
║  │  AGENTS: Map<UUID, ControlledMob>   ─── до 150 агентів (config)         │    ║
║  └──────────────────────────────┬──────────────────────────────────────────┘    ║
║                                 │  for each ControlledMob:                      ║
║                                 ▼                                               ║
║  ┌──────────────────────────────────────────────────────────────────────────┐   ║
║  │                        tickAgent(controlled, gameTime)                   │   ║
║  │                                                                          │   ║
║  │  Крок 1  ──► ТІЛО           Homeostasis.quickTick()                     │   ║
║  │                              FeelingsSystem.tick()                       │   ║
║  │                              RevengeMotive.tick()                        │   ║
║  │                                                                          │   ║
║  │  Крок 2  ──► СОЦІУМ          doSocialExchange() [кожні 40 тіків]        │   ║
║  │                                                                          │   ║
║  │  Крок 3  ──► ЗАГРОЗА         findNearestThreat()                        │   ║
║  │                              → логування пам'яті [кожні 20 тіків]       │   ║
║  │                              → broadcast DANGER/HELP сигнал              │   ║
║  │                              → WorldModel.observe("DANGER")              │   ║
║  │                              або WorldModel.observe("SAFE")              │   ║
║  │                                                                          │   ║
║  │  Крок 3b ──► WORLDMODEL      markVisited(); tick() [кожні 20 тіків]     │   ║
║  │                                                                          │   ║
║  │  Крок 4  ──► ЧАС             dayTime, isNight, isSunset, isSunrise      │   ║
║  │                                                                          │   ║
║  │  Крок 5  ──► ГРУПА           GroupCapabilityModel [кожні 30 тіків]      │   ║
║  │                                                                          │   ║
║  │  Крок 6  ──► ПОМСТА          RevengeMotive.getKillerEntity()            │   ║
║  │                                                                          │   ║
║  │  Крок 7  ──► СИГНАЛИ         LocalSignalField.senseIntensity(×4)        │   ║
║  │             СЕРЕДОВИЩЕ       cave / light / sky                          │   ║
║  │             ЇЖА              scanNearestFood() [кожні 25 тіків]         │   ║
║  │             ЗОНИ             findSafeZone / findFoodZone [кожні 40 т.] │   ║
║  │                                                                          │   ║
║  │  Крок 8  ──► MindContext     побудова знімку (50+ полів)                │   ║
║  │                                                                          │   ║
║  │  Крок 9  ──► DecisionEngine  16 блоків правил → ActionField             │   ║
║  │                                                                          │   ║
║  │  Крок 10 ──► ProfileBias     вид-специфічні інстинкти                   │   ║
║  │                                                                          │   ║
║  │  Крок 11 ──► RoleSystem      роль → ще один зміщення поля               │   ║
║  │                                                                          │   ║
║  │           softmaxNormalize() → sample() → ActionIntent                  │   ║
║  │                                                                          │   ║
║  │  Крок 12 ──► executeForMob() MobAgentBody виконує дію                   │   ║
║  │                                                                          │   ║
║  │  Крок 13 ──► MicroBehavior   (якщо IDLE/EXPLORE)                        │   ║
║  │                                                                          │   ║
║  │  Крок 14 ──► MemoryDecay     decayEntityRecords()                       │   ║
║  └──────────────────────────────────────────────────────────────────────────┘   ║
╚══════════════════════════════════════════════════════════════════════════════════╝
```

---

## 2. КОГНІТИВНИЙ СТЕК (шари мозку)

```
╔══════════════════════════════════════════════════════╗
║           ШАРИ КОГНІТИВНОГО СТЕКУ                    ║
╠══════════════════════════════════════════════════════╣
║                                                      ║
║  ▓▓▓▓▓▓▓▓▓▓▓▓▓▓  ШААР 7: ВИКОНАННЯ  ▓▓▓▓▓▓▓▓▓▓▓▓▓▓║
║  │  MobAgentBody → moveTo / attack / flee / stop    │║
║  │  AgiGoal (Minecraft Goal wrapper)                │║
║  └──────────────────────────────────────────────────┘║
║             ▲ виконує ActionIntent                    ║
║                                                      ║
║  ▓▓▓▓▓▓▓▓▓▓▓▓  ШААР 6: РІШЕННЯ  ▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓║
║  │  ActionField  (ваги дій)                         │║
║  │  softmaxNormalize()                              │║
║  │  sample()  →  ActionIntent (НЕ argmax!)          │║
║  └──────────────────────────────────────────────────┘║
║             ▲ заповнює DecisionEngine                 ║
║                                                      ║
║  ▓▓▓▓▓▓▓▓▓  ШААР 5: КОГНІЦІЯ  ▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓║
║  │  MindContext  (immutable знімок 50+ полів)        │║
║  │  DecisionEngine (16 блоків правил)               │║
║  │  RoleSystem  (роль із знімку)                    │║
║  │  GroupCapabilityModel  (баланс сил)              │║
║  └──────────────────────────────────────────────────┘║
║             ▲ споживає дані знизу                     ║
║                                                      ║
║  ▓▓▓▓▓▓▓▓▓  ШААР 4: СОЦІУМ  ▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓║
║  │  LocalSignalField  (DANGER/FOOD/ATTACK/HELP)     │║
║  │  SocialExchangeSystem  (передача страху/тепла)   │║
║  │  AttachmentSystem  (дім + бонди)                 │║
║  │  SocialMemory  (диспозиція до кожної істоти)     │║
║  └──────────────────────────────────────────────────┘║
║             ▲ споживає з пам'яті й тіла              ║
║                                                      ║
║  ▓▓▓▓▓▓▓▓▓  ШААР 3: ПАМ'ЯТЬ  ▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓║
║  │  MemorySystem  (епізодичні події, вагована)      │║
║  │  WorldModel  (просторова карта переконань)       │║
║  │  PersistentMemoryManager  (диск → JSON)          │║
║  └──────────────────────────────────────────────────┘║
║             ▲ записується від сприйняття              ║
║                                                      ║
║  ▓▓▓▓▓▓▓▓  ШААР 2: ГОРМОНИ / ЕМОЦІЇ  ▓▓▓▓▓▓▓▓▓▓▓▓▓║
║  │  HormoneSystem  (7 гормонів)                     │║
║  │  FeelingsSystem  (8 емоцій)                      │║
║  │  Homeostasis  (агрегує тіло)                     │║
║  └──────────────────────────────────────────────────┘║
║             ▲ отримує від тіла                        ║
║                                                      ║
║  ▓▓▓▓▓▓▓▓  ШААР 1: ТІЛО / СПРИЙНЯТТЯ  ▓▓▓▓▓▓▓▓▓▓▓▓║
║  │  MobAgentBody  (здоров'я, рух, атака)            │║
║  │  findNearestThreat / scanNearestFood             │║
║  │  sky/block light, cave detection                 │║
║  └──────────────────────────────────────────────────┘║
║             ▲ Minecraft World                         ║
╚══════════════════════════════════════════════════════╝
```

---

## 3. КОМПОНЕНТИ: ДЕТАЛЬНА СХЕМА ЗВ'ЯЗКІВ

### 3.1 ControlledMob — 11-польовий запис

```
┌──────────────────────────────────────────────────────────┐
│                    ControlledMob (record)                 │
├──────────────────┬───────────────────────────────────────┤
│ body             │ MobAgentBody    — рух, атака, здоров'я │
│ profile          │ MobBehaviorProfile — вид-константи     │
│ social           │ SocialMemory    — диспозиція до істот  │
│ mind             │ SpeciesMind     — успадковані риси     │
│ agiGoal          │ AgiGoal         — Goal API Minecraft   │
│ memory           │ MemorySystem    — епізодична пам'ять   │
│ feelings         │ FeelingsSystem  — 8 емоцій             │
│ revenge          │ RevengeMotive   — помста               │
│ attachment       │ AttachmentSystem — дім + бонди         │
│ microBehavior    │ MicroBehaviorSystem — дрібні анімації  │
│ worldModel       │ WorldModel      — просторові переконання│
└──────────────────┴───────────────────────────────────────┘

+ кеш (зовнішні статичні мапи в AttachedMobController):
  CACHED_FOOD_POS, CACHED_SAFE_ZONE, CACHED_FOOD_ZONE, CACHED_GROUP
```

### 3.2 MindContext — знімок усіх когнітивних станів

```
┌─────────────────────────────────────────────────────────────────────────┐
│                     MindContext  (immutable, Builder)                    │
├────────────────────────┬────────────────────────────────────────────────┤
│  ЗАГРОЗА               │ nearestThreat, threatDistanceSq                 │
│  ЇЖА                   │ nearestFood (Vec3), semanticFoodScore           │
│  ЗДОРОВ'Я              │ healthRatio, hungerRatio                        │
│                        │                                                 │
│  ЕМОЦІЇ (8)            │ fear, confidence, grief, loneliness,            │
│                        │ comfort, peacefulness, boredom, stress          │
│                        │                                                 │
│  ГОРМОНИ (7)           │ adrenaline, cortisol, dopamine, serotonin,     │
│                        │ oxytocin, hormoneAggression, (melatonin)        │
│                        │                                                 │
│  РИСИ ВИДУ             │ aggressionTrait, curiosityTrait,               │
│                        │ riskTolerance, sociability                      │
│                        │                                                 │
│  ГРУПА                 │ GroupCapabilityModel (allyCount, ratio, state)  │
│                        │                                                 │
│  ПОМСТА                │ revengeMotive (0–1), revengeTargetEntity        │
│                        │                                                 │
│  ЧАС                   │ isNight, isSunset, isSunrise, dayTime,         │
│                        │ ticksToNight, ticksToDay                        │
│                        │                                                 │
│  СЕРЕДОВИЩЕ            │ isInCave, lightLevel, locationDangerScore,     │
│                        │ knownThreatNearby                               │
│                        │                                                 │
│  СИГНАЛИ               │ signalDanger, signalFood, signalAttack,        │
│                        │ signalHelp, homesickness, homePosition          │
│                        │                                                 │
│  WORLDMODEL            │ zoneDanger, zoneFood, zoneFamiliarity,         │
│                        │ memorySafeZone, memoryFoodZone                  │
└────────────────────────┴────────────────────────────────────────────────┘
```

### 3.3 HormoneSystem ↔ FeelingsSystem — двонапрямний зв'язок

```
     ПОДІЇ СВІТУ
         │
         ▼
  ┌──────────────────┐      trigger(name, val)      ┌───────────────────┐
  │  HormoneSystem   │ ◄──────────────────────────── │  AttachedMob      │
  │                  │                               │  Controller       │
  │  adrenaline  ──► │ ──── fast spike, decay 0.03 ──►│                   │
  │  cortisol    ──► │ ──── slow build, decay 0.005 ──►│ (via Homeostasis) │
  │  dopamine    ──► │ ──── exploration reward       ──►│                   │
  │  serotonin   ──► │ ──── stable environment       ──►│                   │
  │  oxytocin    ──► │ ──── social proximity         ──►│                   │
  │  aggression  ──► │ ──── pack dynamics            ──►│                   │
  │  melatonin   ──► │ ──── night cycle              ──►│                   │
  └──────┬───────────┘                               └───────────────────┘
         │ getHormones()
         ▼
  ┌──────────────────┐
  │  FeelingsSystem  │  feel(name, delta)  ←── SocialExchange
  │                  │                     ←── Trauma propagation
  │  fear        ──► │ ──── зростає від загрози/адреналіну
  │  confidence  ──► │ ──── зростає від сильної групи
  │  grief       ──► │ ──── зростає від смерті союзника
  │  loneliness  ──► │ ──── зростає без сусідів
  │  comfort     ──► │ ──── зростає в безпечній зоні
  │  peacefulness──► │ ──── зростає від кортизолу < 0.2
  │  boredom     ──► │ ──── зростає без активності
  │  stress      ──► │ ──── кортизол × 0.6
  └──────────────────┘
         │
         ▼
    MindContext (snapshot)
         │
         ▼
    DecisionEngine
```

### 3.4 MemorySystem — потоки запису й читання

```
  ЗАПИСУЮТЬ:                        ЧИТАЮТЬ:
  ────────────────────────────────  ──────────────────────────────────
  loadEvent(DANGER)   ◄── threat    computeDangerScore(pos) ──► MindContext
  logEvent(FOOD_FOUND)◄── item      computeFoodScore(pos)   ──► MindContext
  logEvent(DEATH)     ◄── death     isKnownThreat(uuid)     ──► ctx.knownThreatNearby
  logEvent(DECISION)  ◄── engine    getRecentEvents(n)      ──► PersistentMem
  rememberEntity()    ◄── threat    EntityRecord tracking
                                    wasDangerHere(pos, r)   ──► potential

  ┌─────────────────────────────────────────────────────────┐
  │  MemorySystem (per-mob)                                  │
  │                                                          │
  │  events: List<MemoryEvent>  (max 100)                   │
  │  MemoryEvent: type, position, importance, timestamp,    │
  │              description, involvedEntityId              │
  │                                                          │
  │  importance = base × (1 + fear + adrenaline × 0.5)     │  ← emotion-weighted
  │  decay: importance -= 0.0001/tick; remove after 24000t  │
  │                                                          │
  │  Auto-flush DANGER → disk (rate-limited: 200 тіків)     │
  │  Auto-flush DEATH  → disk (завжди негайно)              │
  └──────────────────────────┬──────────────────────────────┘
                             │  saveEntityMemory / loadEntityMemory
                             ▼
  ┌─────────────────────────────────────────────────────────┐
  │  PersistentMemoryManager  (singleton на сервер)         │
  │                                                          │
  │  cognitive_data/entities/<uuid>.json                    │
  │  cognitive_data/species/<type>.json                     │
  │  cognitive_data/zones/<name>.json                       │
  │                                                          │
  │  SpeciesKnowledge: успадковані caution/aggression/      │
  │  curiosity + playerHostility + generationCount          │
  └─────────────────────────────────────────────────────────┘
```

### 3.5 WorldModel — просторова карта переконань

```
  INPUTS (observe):               OUTPUTS (query):
  ──────────────────────────────  ────────────────────────────────────
  "DANGER"    ← threat seen       query(pos)      → ZoneBelief snapshot
  "DEATH"     ← witness death     findSafeZone()  → Vec3 (куди бігти)
  "FOOD_FOUND"← item detected     findFoodZone()  → Vec3 (де шукати їжу)
  "SAFE"      ← calm tick         findUnexploredZone() → Vec3 (куди дослідж.)
  "VISITED"   ← position tick

  ┌──────────────────────────────────────────────────────────────────┐
  │  WorldModel (per-mob)                                             │
  │                                                                   │
  │  grid: Map<Long, ZoneBelief>   8-block resolution                │
  │  key = (gx << 20) | gz    (collision-free for ±32768 chunks)    │
  │                                                                   │
  │  ZoneBelief:                                                     │
  │    danger      [0–1]  × 0.9997/tick decay                       │
  │    food        [0–1]  × 0.9995/tick decay                       │
  │    safety      [0–1]  × 0.9999/tick decay                       │
  │    familiarity [0–1]  × 0.99998/tick decay  (дуже повільно)     │
  │                                                                   │
  │  isSafe()   = familiarity > 0.25 && danger < 0.25               │
  │  hasFood()  = food > 0.15                                        │
  │  isUnknown()= familiarity < 0.05                                 │
  └──────────────────────────────────────────────────────────────────┘
         │
         ▼
    MindContext: zoneDanger, zoneFood, zoneFamiliarity,
                 memorySafeZone, memoryFoodZone
         │
         ▼
    DecisionEngine Phase 9:
      zoneDanger > 0.35 → FLEE weight up
      zoneFamiliarity < 0.05 → EXPLORE weight up
      memorySafeZone != null + wantsRefuge → MOVE_TO(safeZone) × 1.3
      memoryFoodZone + hungry → MOVE_TO(foodZone)
```

### 3.6 LocalSignalField — просторова колективна комунікація

```
  BROADCAST (відправляють):              SENSE (отримують):
  ──────────────────────────────────     ──────────────────────────────────
  DANGER (pos, 0.70) ← threat            sigDanger ─► MindContext.signalDanger
  HELP   (pos, 0.80) ← health < 40%      sigFood   ─► MindContext.signalFood
  FOOD   (pos, 0.50) ← item found        sigAttack ─► MindContext.signalAttack
  ATTACK (pos, 0.90) ← LEADER role       sigHelp   ─► MindContext.signalHelp

  ┌──────────────────────────────────────────────────────────────┐
  │  LocalSignalField  (per Level/dimension, singleton)          │
  │                                                              │
  │  signals: List<Signal>  (max 256)                           │
  │                                                              │
  │  Signal: type, position, intensity, sourceId, targetId       │
  │  decay: intensity -= 0.007/tick  (~143 тіки повне затухання) │
  │  merge: якщо той самий source+type + pos < 2 блоки           │
  │                                                              │
  │  senseIntensity(type, pos, radius):                         │
  │    Σ signal.intensity × (1 - dist/radius)                   │
  └──────────────────────────────────────────────────────────────┘

  Ефект у DecisionEngine (сигнальні блоки):
    sigDanger > 0.3 + hasThreat → FLEE ↑0.40, ATTACK ↑0.20
    sigFood   > 0.2 + hungry    → EXPLORE ↑0.30
    sigAttack > 0.3 + hasThreat → ATTACK ↑0.70
    sigHelp   > 0.3             → MOVE_TO(ally) ↑0.50
```

### 3.7 SocialExchangeSystem + AttachmentSystem

```
  Відбувається кожні 40 game-тіків, в радіусі 12 блоків (O(local)):

  Mob A ─────── близькість ──────► Mob B
    │  FeelingsSystem               │  FeelingsSystem
    │  fear > 0.5 ──► B.feel(fear × trust × 0.5)
    │  comfort ──► B.feel(comfort × trust × 0.3)
    │                               │
    │  oxytocin += 0.01             │  oxytocin += 0.01
    │                               │
    └── AttachmentSystem ─── reinforceBond(B.uuid, closeness) ──►
        allyBonds[uuid] += 0.0004 × closeness  (макс 1.0)
        allyBonds[uuid] -= 0.00015/tick при відсутності

  При смерті союзника:
    grief_for_dead = allyBonds[dead_uuid] × 1.5
    griefIntensity = (0.30 + allyBonus + grief_for_dead × 0.5) × attenuation
    feelings.feel("grief", griefIntensity)

  AttachmentSystem також дає:
    homePull(pos, isNight, hasThreat):
      dist = distance_from_home
      pull = (dist - comfort_radius) / HOME_PULL_DISTANCE (40 блоків)
      → MindContext.homesickness → DecisionEngine home-pull блок
```

### 3.8 SpeciesKnowledgeStore — міжпоколінна пам'ять

```
  Lineage (per entity type):
  ┌──────────────────────────────────────────────────────────┐
  │  caution     [0–1]   — накопичена обережність виду       │
  │  aggression  [0–1]   — накопичена агресивність          │
  │  curiosity   [0–1]   — накопична цікавість              │
  │  playerHostility [0–1] — ворожість до гравців           │
  │  generations  int    — скільки поколінь жило            │
  └──────────────────────────────────────────────────────────┘

  При смерті (inheritFromDeath):
    якщо вбив Player → playerHostility += 0.35 × lifeWeight  (cap 0.85)
    виживання → aggression ↑ трохи, caution ↑ трохи
    передається 70% ваги (lifeWeight = min(1, livedTicks/2400))

  SpeciesMind (per-mob instance):
    успадковує від Lineage при народженні
    + базові риси з MobBehaviorProfile
    → mind.aggression(), mind.curiosity(), mind.caution()
    → впливає на MindContext.aggressionTrait etc.
```

### 3.9 DecisionEngine — 16 блоків правил

```
  MindContext → [DecisionEngine] → ActionField

  Блок 1:  FLEE
    weight = 0.10 + fear×0.45 + adrenaline×0.20 - confidence×0.15
           - hormoneAggression×0.10 + cortisol×0.10
    group.VULNERABLE → ×1.30;  DOMINANT → ×0.50
    knownThreat → ×1.20

  Блок 2:  ATTACK
    weight = (hasThreat ? 0.25 : 0.0) + hormoneAggression×0.40
           + aggressionTrait×0.30 - fear×0.35
    group.DOMINANT → +0.40;  revenge > 0.5 → ×1.20

  Блок 3:  EXPLORE
    weight = 0.05 + curiosityTrait×0.30 + boredom×0.25
           - fear×0.20 - cortisol×0.10

  Блок 4:  IDLE
    weight = peacefulness×0.30 + (1 - adrenaline)×0.10

  Блок 5:  EAT
    weight = hungerRatio×0.60 + nearestFood_bonus×0.20

  Блок 6:  cave penalty
    isInCave + isDark → IDLE↑, FLEE↑ (якщо non-aggressor)

  Блок 7:  semantic food (MemorySystem score)
    semanticFoodScore > 0.1 → EXPLORE ↑

  Блок 8-11: сигнальні блоки (DANGER/FOOD/ATTACK/HELP)

  Блок 12: home pull
    homesickness > 0.3 → MOVE_TO(homePosition) ↑

  Блок 13: Temporal (isNight + avoidsSun)
    isNight + avoidsSun → IDLE↑, FLEE↑ від сонця

  Блок 14: Revenge
    revengeMotive > 0.4 → ATTACK(revengeTarget) ↑

  Блок 15: GroupCapabilityModel
    DOMINANT → ATTACK ↑;  VULNERABLE → FLEE ↑

  Блок 16: WorldModel Phase 9
    zoneDanger > 0.35 → FLEE ↑, EXPLORE ↓
    familiar < 0.05  → EXPLORE ↑ (curiosityTrait × 0.30)
    memorySafeZone + wantsRefuge → MOVE_TO(safe) × 1.30
    memoryFoodZone + hungry  → MOVE_TO(food) ×1.10

  ───── RoleSystem (після DecisionEngine) ─────
  LEADER:   ATTACK ↑0.30, IDLE ↓0.20
  SCOUT:    EXPLORE ↑0.40
  ATTACKER: ATTACK ↑0.50
  DEFENDER: FLEE ↓0.20, ATTACK↑0.20 (+ broadcast ATTACK signal)
  FOLLOWER: MOVE_TO(leader) ↑0.30

  ───── ProfileBias (вид-специфічно) ─────
  prefersWater: MOVE_TO(water) ↑0.80
  packSocial:   ATTACK(allyTarget) ↑1.20
  harassPlayers: MOVE_TO(player) ↑1.0, ATTACK(player) ↑1.20

  ActionField.softmaxNormalize() → стохастичний sample()
```

### 3.10 GroupCapabilityModel

```
  Scan radius 30 тіків, кешується:

  for entity in level.getEntitiesOfClass(LivingEntity, radius=20):
    isAlly(e, self):
      same EntityType → true
      обидва AGI-attached → true
    isThreat(e, self):
      instanceof Enemy → true
      Player non-creative → true
      mob.getTarget() == self → true

  alliedStrength = Σ (healthRatio × (1 + aggressionBonus))
  threatStrength = Σ healthRatio of threats
  strengthRatio  = alliedStrength / (threatStrength + 0.1)

  state:
    DOMINANT   (ratio > 1.4) → fear→aggression conversion
    CONTESTED  (0.5–1.4)     → standard logic
    VULNERABLE (< 0.5)       → flee pressure
    ALONE      (allyCount==0)

  → MindContext.group → впливає на FLEE та ATTACK blocks
```

### 3.11 RevengeMotive

```
  trigger(killer, intensity):
    killerUUID = killer.getUUID()
    this.intensity = min(1.0, intensity)

  tick():
    intensity *= 0.998  (дуже повільне затухання — ~500 тіків до 0)

  При загрозі:
    revenge.getKillerEntity() → revengeEntity
    або findEntityByUUID(killerUUID, radius=48)

  → MindContext.revengeMotive → DecisionEngine Блок 14
  → MindContext.revengeTargetEntity → ATTACK target
```

---

## 4. ПОТІК ДАНИХ: СМЕРТЬ СОЮЗНИКА (trauma propagation)

```
  Mob X гине
       │
       ├──► SpeciesKnowledgeStore.inheritFromDeath()
       │      → playerHostility += 0.35 (якщо вбив гравець)
       │      → lineage.generations++
       │
       ├──► PersistentMemoryManager.saveSpeciesMemory()
       │
       └──► for each witness in AGENTS (radius 24):
              attenuation = 1 - dist/24  (мін 0.1)
              allyBonus = (same type) ? 0.25 : 0
              bondGrief = attachment.griefFor(X.uuid)  [0–1]

              feelings.feel("fear",  (0.40 + allyBonus) × att)
              feelings.feel("grief", (0.30 + allyBonus + bondGrief×0.5) × att)
              revenge.trigger(killer, (0.60 + allyBonus) × att)
              hormones.trigger("adrenaline", 0.35 × att)
              memory.logEventEmotional("DANGER", pos, 0.75×att, ...)
              worldModel.observe("DEATH", pos, att)
```

---

## 5. МОВА ТА КОГНІТИВНІ РІВНІ (частково реалізовано)

### 5.1 CognitiveTier — gate система

```
  ┌──────────────┬─────┬─────────┬───────┬─────────┬───────┬──────────┬──────────┐
  │ Tier         │ lvl │ maxPhon │lexCap │shareWds │memCap │ wmRes    │canTrade  │
  ├──────────────┼─────┼─────────┼───────┼─────────┼───────┼──────────┼──────────┤
  │ PRIMITIVE    │  1  │    0    │   0   │    0    │  20   │ 32 блоки │  false   │
  │ SIMPLE       │  2  │    1    │  12   │    0    │  40   │ 16 блоки │  false   │
  │ SOCIAL       │  3  │    2    │  24   │    4    │  60   │  8 блоків│  true    │
  │ INTELLIGENT  │  4  │    3    │  48   │    8    │  80   │  6 блоків│  true    │
  │ SAPIENT      │  5  │    3    │  96   │   16    │ 200   │  4 блоки │  true    │
  └──────────────┴─────┴─────────┴───────┴─────────┴───────┴──────────┴──────────┘

  Призначення по видах:
  PRIMITIVE   → риба, кальмар (рефлекси, без мови)
  SIMPLE      → зомбі, скелет, павук (базовий страх)
  SOCIAL      → вовк, дельфін, бджола, свиня, вівця, корова
  INTELLIGENT → лисиця, ендерман, вілладжер, розбійник
  SAPIENT     → BotEntity (повна мова + навчання)
```

### 5.2 Emergent Language (алфавіт → слова → значення)

```
  ┌──────────────────────────────────────────────────────────────────────┐
  │  Phoneme (16 символів, 4 групи)                                       │
  │  0–3: KA, RA, SHA, HA   (висока енергія / тривога)                  │
  │  4–7: MA, NA, WU, HU    (низька енергія / спокій)                   │
  │  8–11:TA, SA, VA, LA   (середня / увага)                            │
  │  12–15:OO, EE, AY, OH  (контакт / соціальне)                       │
  └──────────────────────────────────────────────────────────────────────┘
         │ комбінуються
         ▼
  ┌──────────────────────────────────────────────────────────────────────┐
  │  Utterance  (1–3 фонеми, immutable)                                  │
  │  compactKey = p0 | p1<<4 | p2<<8  (унікальний int, O(1) hashmap)   │
  │  Приклади: [RA], [KA-MA], [OO-EE-AY]                               │
  └──────────────────────────────────────────────────────────────────────┘
         │ вивчаються
         ▼
  ┌──────────────────────────────────────────────────────────────────────┐
  │  LexiconEntry                                                         │
  │  meaning[6]:  DANGER, FOOD, SAFE, ATTACK, RETREAT, CONTACT          │
  │  confidence   [0–1]  (зростає повільніше за meaning × 0.4)         │
  │  usageCount, lastReinforcedTick                                      │
  │                                                                      │
  │  reinforce(slot, delta):  meaning[slot] += delta                    │
  │  decay(): після 200 тіків grace → meaning -= 0.0003 × (age/200)   │
  │  isInheritable(): confidence >= 0.55                                │
  └──────────────────────────────────────────────────────────────────────┘
         │ зберігаються в
         ▼
  ┌──────────────────────────────────────────────────────────────────────┐
  │  SpeciesLexicon (shared per species lineage, max 32 слів)            │
  │  → виживає між поколіннями через absorb() при смерті                │
  └──────────────────────────────────────────────────────────────────────┘

  Механізм виникнення мови:
  1. Моб бачить загрозу → vocalize(SLOT_DANGER) → нема слова → [RA] (random)
  2. Broadcast [RA] до сусідів → hear([RA], hint=DANGER, conf=0.1)
  3. Сусід ТАКОЖ бачить загрозу в той же тік → reinforce(DANGER, 0.15)
  4. Повторення протягом багатьох зустрічей → confidence → 0.55
  5. Смерть моба → [RA]→DANGER (confidence≥0.55) в SpeciesLexicon
  6. Наступне покоління народжується зі словом [RA] = небезпека
  7. Ізольовані групи → різні слова для однакових ситуацій (лінгвістична видова дивергенція)
```

### 5.3 ResourceExchangeSystem

```
  OfferRecord:
    offererId, itemEntityId, position, itemSnapshot
    ticksRemaining = 200 (~10 с)
    targetId  (null = відкрита пропозиція)

  offer(offerer, stack, targetId):
    drop = stack.copyWithCount(1); stack.shrink(1)
    ItemEntity → spawn з pickup delay 40 тіків
    activeOffers[itemEntity.uuid] = record

  findAcceptableOffer(receiver, radius):
    targetId == null OR targetId == receiver.uuid
    position.distanceSqr(pos) ≤ radius²

  isActiveOffer(uuid):
    пригнічує стандартний item-vacuum у AttachedMobController
    (моб не підбирає свій власний подарунок)

  tick(): ticksRemaining--; remove expired
```

---

## 6. МАТРИЦЯ ВПЛИВІВ

```
  КОМПОНЕНТ             → ВПЛИВАЄ НА
  ─────────────────────   ────────────────────────────────────────────────
  HormoneSystem         → FeelingsSystem (через Homeostasis.getCurrentState)
                          MindContext (adrenaline, cortisol, dopamine ...)
                          onNighttime() → melatonin

  FeelingsSystem        → MindContext (fear, confidence, grief ...)
                          SocialExchangeSystem (fear/comfort contagion)
                          MemorySystem (emotionalWeight в logEventEmotional)

  MemorySystem          → MindContext (locationDangerScore, semanticFoodScore,
                                       knownThreatNearby)
                          PersistentMemoryManager (disk flush)

  WorldModel            → MindContext (zoneDanger, zoneFood, memorySafeZone ...)
                          DecisionEngine Phase 9

  LocalSignalField      → MindContext (signalDanger, signalFood, signalAttack,
                                       signalHelp)
                          DecisionEngine blocks 8–11

  AttachmentSystem      → MindContext (homesickness, homePosition)
                          DecisionEngine home-pull block

  SocialExchangeSystem  → FeelingsSystem обох мобів (mutual)
                          AttachmentSystem (reinforceBond)
                          MemorySystem (ally fear events)

  SpeciesKnowledgeStore → SpeciesMind (риси успадковуються при народженні)
                          SpeciesMind → MindContext (aggressionTrait, ...)

  GroupCapabilityModel  → MindContext.group
                          DecisionEngine (FLEE/ATTACK multipliers)
                          RoleSystem (LEADER detection)

  RevengeMotive         → MindContext (revengeMotive, revengeTargetEntity)
                          DecisionEngine Block 14 (revenge ATTACK)

  RoleSystem            → ActionField (final biases після DecisionEngine)
                          LocalSignalField (LEADER broadcasts ATTACK)

  MobBehaviorProfile    → всі базові константи: speeds, radii, booleans
                          ProfileBias block (applyProfileBias)
                          SocialMemory.dispositionToward

  CognitiveTier         → MemorySystem capacity
                          WorldModel resolution
                          LanguageSystem gate
                          canInitiateTrade gate
```

---

## 7. ЧАСОВІ ХАРАКТЕРИСТИКИ (throttle таблиця)

```
  Операція                  Інтервал      Рознесення     Частота/моб
  ────────────────────────  ────────────  ─────────────  ─────────────
  Body tick                 кожен AI-тік  —              ~4/сек (interval=5)
  Threat scan               кожен AI-тік  —              ~4/сек
  WorldModel.observe        кожен AI-тік  —              ~4/сек
  Social exchange           40 game-тіків phase=gT+mobId ~0.5/сек
  Food item scan            25 game-тіків phase=gT+mobId ~0.8/сек
  GroupCapabilityModel      30 game-тіків phase=gT+mobId ~0.67/сек
  WorldModel zone queries   40 game-тіків phase=gT+mobId ~0.5/сек
  WorldModel.tick (decay)   20 game-тіків phase=gT+mobId ~1/сек
  DANGER memory log         20 game-тіків phase=gT+mobId ~1/сек
  Memory auto-flush (DANGER)200 mem-тіків lastFlushTick  ~1 раз/10 сек
  Memory auto-flush (DEATH) завжди        —              негайно

  AI tick interval (config): aiTickInterval=5 → 4 AI-тіки/сек
  Кеш: CACHED_FOOD_POS, CACHED_SAFE_ZONE, CACHED_FOOD_ZONE, CACHED_GROUP
  Очищення кешу: detach() + body.isRemoved() + onLivingDeath()
```

---

## 8. ГРАФ ФАЙЛІВ ПРОЕКТУ

```
src/main/java/com/rayman/
│
├── ai/
│   ├── AttachedMobController.java  ◄── ЦЕНТРАЛЬНИЙ ОРКЕСТРАТОР
│   ├── AgiGoal.java                — Minecraft Goal API wrapper
│   └── AIController.java           — BotEntity окремий контролер
│
├── core/
│   ├── MindContext.java            ◄── ЗНІМОК СТАНУ (50+ полів)
│   ├── DecisionEngine.java         ◄── 16 БЛОКІВ ПРАВИЛ
│   ├── CognitiveLayer.java         — інтерфейс для DecisionEngine
│   ├── ActionField.java            — ваги + softmax + sample
│   ├── GroupCapabilityModel.java   — оцінка балансу сил
│   ├── RevengeMotive.java          — помста
│   ├── RoleSystem.java             — роль із знімку
│   ├── MicroBehaviorSystem.java    — дрібні анімації
│   └── ...                         (GoalSystem, AttentionSystem тощо)
│
├── body/
│   ├── MobAgentBody.java           — рух / атака / стоп
│   ├── core/
│   │   ├── Homeostasis.java        — агрегатор тіла
│   │   ├── HormoneSystem.java      — 7 гормонів
│   │   └── ...
│   └── BotEntity.java              — спеціальна сутність для AIController
│
├── personality/
│   └── FeelingsSystem.java         — 8 емоцій
│
├── memory/
│   ├── MemorySystem.java           — епізодична пам'ять (emotion-weighted)
│   └── PersistentMemoryManager.java — disk JSON persistence
│
├── world/
│   └── WorldModel.java             — просторова карта переконань
│
├── social/
│   ├── LocalSignalField.java       — просторові сигнали (per-dimension)
│   ├── SocialExchangeSystem.java   — передача емоцій між мобами
│   ├── AttachmentSystem.java       — дім + бонди до союзників
│   ├── SocialMemory.java           — диспозиція до конкретних істот
│   ├── SpeciesKnowledgeStore.java  — міжпоколінна пам'ять виду
│   ├── SpeciesMind.java            — успадковані риси per-mob
│   ├── MobBehaviorProfile.java     — константи виду (record)
│   ├── CognitiveTier.java          — когнітивний рівень (enum)
│   └── ResourceExchangeSystem.java — обмін предметами
│
├── language/
│   ├── Phoneme.java                — 16-символьний алфавіт
│   ├── Utterance.java              — слово (1–3 фонеми)
│   └── LexiconEntry.java           — слово + вектор значення
│
├── action/
│   ├── ActionIntent.java           — конкретна дія (з ціллю)
│   └── ActionField.java            — розподіл ймовірностей
│
└── Config.java                     — aiTickInterval, maxAgents
```

---

## 9. ГЕЙМ-РУЛЬОВІ КОМАНДИ

```
  /gamerule globalCognition true/false
    → auto-attach AGI до кожного Mob при EntityJoinLevel
    → увага: maxAgents (default 150) обмежує кількість агентів

  /simpleagi attach          — прикріпити до моба в прицілі
  /simpleagi detach          — відкріпити від моба в прицілі
  /simpleagi attach_type <type> [radius] — прикріпити до всіх мобів типу
  /simpleagi detach_all      — відкріпити всіх агентів
  /simpleagi agents          — показати кількість активних агентів
  /simpleagi spawn / kill    — BotEntity (окремий ІІ)
  /simpleagi build <template>— будування (BotEntity)

  Config (config/simple_agi-common.toml):
    aiTickInterval = 5     # сервер-тіків між AI оновленнями
    maxAgents = 150        # максимум одночасних AGI-мобів (1–1000)
```

---

## 10. КЛЮЧОВІ ВЛАСТИВОСТІ СИСТЕМИ

| Властивість | Механізм |
|---|---|
| **Стохастичність** | `ActionField.sample()` замість argmax → кожен моб унікальний |
| **Епігенетика** | SpeciesKnowledgeStore → риси передаються між поколіннями |
| **Емоційна пам'ять** | importance = base × (1 + fear + adrenaline×0.5) |
| **Просторова пам'ять** | WorldModel — суб'єктивна 8-блокова карта на моба |
| **Колективний розум** | LocalSignalField: один моб сигналить → всі реагують |
| **Соціальні бонди** | AttachmentSystem: 2500 тіків до повного бонду |
| **Мовна емерджентність** | LexiconEntry через co-occurrence без хардкоду |
| **Когнітивна диференціація** | CognitiveTier: риба ≠ вовк ≠ вілладжер |
| **Помста** | RevengeMotive зберігається 500 тіків після травми |
| **Ролева система** | LEADER/SCOUT/ATTACKER/DEFENDER/FOLLOWER — з MindContext |
| **Trauma propagation** | Смерть союзника в радіусі 24 блоків → страх + горе + помста |
