/*
 * CoopRando: drives the Universal Pokemon Randomizer ZX (GPL-3.0) for the co-op
 * launcher.  UPR's own command line takes a settings file and picks a random
 * seed; co-op play needs both players to build the very same ROM, so this
 * builds the settings from a short option list and imposes the seed.
 *
 *   java -cp PokeRandoZX.jar;CoopRando.jar CoopRando --in <rom> --out <rom>
 *        --seed <n> --opts starters,wild,trainers,... [--trainer-levels <pct>]
 *        [--wild-levels <pct>] [--log]
 *
 * The rebalancing options (see REBALANCING, --trainer-levels, --wild-levels) are
 * not random picks: with only those, the seed is fixed by the launcher and the
 * game keeps its intro Pokemon.
 *
 *   java -cp PokeRandoZX.jar;CoopRando.jar CoopRando caps <rom> [--trainer-levels <pct>]
 *
 * prints "OK 15,19,24,..." instead: the level cap for 0, 1, 2... badges (the
 * Soul Link and level cap mods of the emulators), see caps() below.
 *
 * Prints "OK <check value hex>" on success, "ERROR <reason>" otherwise (exit 1).
 * The check value is UPR's digest of the randomization: equal values on two
 * machines mean the same game.
 *
 * This program is free software: you can redistribute it and/or modify it
 * under the terms of the GNU General Public License as published by the Free
 * Software Foundation, either version 3 of the License, or (at your option)
 * any later version.
 */

import com.dabomstew.pkrandom.FileFunctions;
import com.dabomstew.pkrandom.MiscTweak;
import com.dabomstew.pkrandom.RandomSource;
import com.dabomstew.pkrandom.Randomizer;
import com.dabomstew.pkrandom.Settings;
import com.dabomstew.pkrandom.pokemon.Evolution;
import com.dabomstew.pkrandom.pokemon.EvolutionType;
import com.dabomstew.pkrandom.pokemon.ExpCurve;
import com.dabomstew.pkrandom.pokemon.Pokemon;
import com.dabomstew.pkrandom.pokemon.Trainer;
import com.dabomstew.pkrandom.pokemon.TrainerPokemon;
import com.dabomstew.pkrandom.romhandlers.Gen4RomHandler;
import com.dabomstew.pkrandom.romhandlers.Gen5RomHandler;
import com.dabomstew.pkrandom.romhandlers.Gen1RomHandler;
import com.dabomstew.pkrandom.romhandlers.Gen2RomHandler;
import com.dabomstew.pkrandom.romhandlers.Gen3RomHandler;
import com.dabomstew.pkrandom.romhandlers.Gen6RomHandler;
import com.dabomstew.pkrandom.romhandlers.Gen7RomHandler;
import com.dabomstew.pkrandom.romhandlers.RomHandler;

import java.io.ByteArrayOutputStream;
import java.util.LinkedHashSet;
import java.io.File;
import java.io.FileOutputStream;
import java.io.PrintStream;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.ResourceBundle;
import java.util.Set;

public class CoopRando {

    static final List<String> KNOWN = Arrays.asList(
            "starters", "starters2evo", "wild", "wildarea", "simstr", "noleg", "statics",
            "trades", "trainers", "abilities", "movesets", "types", "items", "tms",
            "challenge", "natdex", "evofix", "evoeasy",
            "hmall", "tmall", "expfast", "catcheasy", "notime", "modern", "run", "fastbars", "nolowhp", "fastdistortion",
            "evolved", "doubles");

    // The hand-made patches of the DS games' ARM9: nothing of the kind on 3DS.
    static boolean rebalancingArm9(Set<String> o) {
        return o.contains("challenge") || o.contains("natdex") || o.contains("evoeasy") || o.contains("modern")
                || o.contains("run") || o.contains("fastbars") || o.contains("nolowhp") || o.contains("fastdistortion");
    }

    static final List<String> REBALANCING = Arrays.asList("challenge", "natdex", "evofix", "evoeasy",
            "hmall", "tmall", "expfast", "catcheasy", "notime", "modern", "run", "fastbars", "nolowhp", "fastdistortion",
            "evolved", "doubles");

    // The newest generation UPR knows: what "modern rules" update to.
    static final int LATEST_GENERATION = 9;

    // UPR's public enum setters take one boolean per enum value, exactly one true.
    static boolean[] pick(int count, int index) {
        boolean[] b = new boolean[count];
        b[index] = true;
        return b;
    }

    static Settings build(Set<String> o, int trainerLevels, int wildLevels) {
        Settings s = new Settings();
        boolean similar = o.contains("simstr");
        boolean noLegendaries = o.contains("noleg");

        if (o.contains("starters2evo"))
            s.setStartersMod(pick(4, 3));                   // RANDOM_WITH_TWO_EVOLUTIONS
        else if (o.contains("starters"))
            s.setStartersMod(pick(4, 2));                   // COMPLETELY_RANDOM

        if (o.contains("wild") || o.contains("wildarea")) {
            s.setWildPokemonMod(pick(4, o.contains("wildarea") ? 2 : 1));   // AREA_MAPPING : RANDOM
            s.setWildPokemonRestrictionMod(pick(4, similar ? 1 : 0));        // SIMILAR_STRENGTH : NONE
            s.setUseTimeBasedEncounters(true);
            s.setBalanceShakingGrass(true);
        }
        s.setBlockWildLegendaries(noLegendaries);

        if (o.contains("statics")) {
            s.setStaticPokemonMod(pick(4, similar ? 3 : 1));                 // SIMILAR_STRENGTH : RANDOM_MATCHING
            s.setLimitMainGameLegendaries(noLegendaries);
        }

        if (o.contains("trades"))
            s.setInGameTradesMod(pick(3, 1));               // RANDOMIZE_GIVEN

        if (o.contains("trainers")) {
            s.setTrainersMod(pick(6, 1));                   // RANDOM
            s.setTrainersUsePokemonOfSimilarStrength(similar);
            s.setRivalCarriesStarterThroughout(true);
        }
        s.setTrainersBlockLegendaries(noLegendaries);

        if (o.contains("abilities")) {
            s.setAbilitiesMod(pick(2, 1));                  // RANDOMIZE
            s.setAbilitiesFollowEvolutions(true);
            s.setBanTrappingAbilities(true);
            s.setBanNegativeAbilities(true);
        }

        if (o.contains("movesets")) {
            s.setMovesetsMod(pick(4, 1));                   // RANDOM_PREFER_SAME_TYPE
            s.setStartWithGuaranteedMoves(true);
            s.setReorderDamagingMoves(true);
        }

        if (o.contains("types"))
            s.setTypesMod(pick(3, 1));                      // RANDOM_FOLLOW_EVOLUTIONS

        if (o.contains("items"))
            s.setFieldItemsMod(pick(4, 2));                 // RANDOM
        if (o.contains("tms"))
            s.setTmsMod(pick(2, 1));                        // RANDOM

        // Rebalancing.
        if (trainerLevels != 0) {
            s.setTrainersLevelModified(true);
            s.setTrainersLevelModifier(trainerLevels);
        }
        if (wildLevels != 0) {
            s.setWildLevelsModified(true);
            s.setWildLevelModifier(wildLevels);
        }
        s.setChangeImpossibleEvolutions(o.contains("evofix"));
        s.setMakeEvolutionsEasier(o.contains("evoeasy"));
        s.setFullHMCompat(o.contains("hmall"));
        if (o.contains("tmall"))
            s.setTmsHmsCompatibilityMod(pick(4, 3));        // FULL
        if (o.contains("expfast")) {
            s.setStandardizeEXPCurves(true);
            s.setExpCurveMod(pick(3, 2));                   // ALL
        }
        if (o.contains("catcheasy")) {
            s.setUseMinimumCatchRate(true);
            s.setMinimumCatchRateLevel(2);                  // at least 128, 64 for the legendaries
        }
        s.setRemoveTimeBasedEvolutions(o.contains("notime"));
        if (o.contains("modern")) {
            s.setUpdateMoves(true);
            s.setUpdateMovesToGeneration(LATEST_GENERATION);
            s.setUpdateBaseStats(true);
            s.setUpdateBaseStatsToGeneration(LATEST_GENERATION);
        }
        if (o.contains("evolved")) {
            s.setTrainersForceFullyEvolved(true);
            s.setTrainersForceFullyEvolvedLevel(35);
        }
        s.setDoubleBattleMode(o.contains("doubles"));
        int tweaks = 0;
        if (o.contains("challenge")) tweaks |= MiscTweak.FORCE_CHALLENGE_MODE.getValue();
        if (o.contains("natdex")) tweaks |= MiscTweak.NATIONAL_DEX_AT_START.getValue();
        if (o.contains("modern")) tweaks |= MiscTweak.UPDATE_TYPE_EFFECTIVENESS.getValue();
        if (o.contains("run")) tweaks |= MiscTweak.RUN_WITHOUT_RUNNING_SHOES.getValue();
        if (o.contains("fastbars")) tweaks |= MiscTweak.FASTER_HP_AND_EXP_BARS.getValue();
        if (o.contains("nolowhp")) tweaks |= MiscTweak.DISABLE_LOW_HP_MUSIC.getValue();
        if (o.contains("fastdistortion")) tweaks |= MiscTweak.FAST_DISTORTION_WORLD.getValue();
        s.setCurrentMiscTweaks(tweaks);
        return s;
    }

    // UPR always draws a new intro Pokemon, whatever the settings (in HeartGold it
    // even replaces the rival's Marill in the dialogues).  A rebalanced game keeps its own.
    static RomHandler keepingIntroPokemon(final RomHandler rom) {
        return (RomHandler) Proxy.newProxyInstance(RomHandler.class.getClassLoader(), new Class<?>[] { RomHandler.class },
                (proxy, method, args) -> {
                    if (method.getName().equals("randomizeIntroPokemon")) return null;
                    try {
                        return method.invoke(rom, args);
                    } catch (InvocationTargetException e) {
                        throw e.getCause();
                    }
                });
    }

    // Pure level evolutions: the conditions they keep (stats, personality, gender) need nothing
    // from the player.  Everything else (a stone, a trade, friendship, a place, the time, the
    // weather, the version...) becomes a plain level.
    static boolean plainLevel(EvolutionType t) {
        return t == EvolutionType.LEVEL || t == EvolutionType.LEVEL_ATTACK_HIGHER || t == EvolutionType.LEVEL_DEFENSE_HIGHER
                || t == EvolutionType.LEVEL_ATK_DEF_SAME || t == EvolutionType.LEVEL_LOW_PV || t == EvolutionType.LEVEL_HIGH_PV
                || t == EvolutionType.LEVEL_CREATE_EXTRA || t == EvolutionType.LEVEL_IS_EXTRA
                || t == EvolutionType.LEVEL_MALE_ONLY || t == EvolutionType.LEVEL_FEMALE_ONLY || t == EvolutionType.LEVEL_FEMALE_ESPURR;
    }

    // Every evolution reached by levelling: 30 for a first stage, 37 for a second (Kadabra's level
    // in the remakes), or the level the evolution already asked for.  A Pokemon with several
    // branches (Eevee) gets its first one by level; the others keep their item, which can still be
    // used before that level.
    static void levelAllEvolutions(RomHandler rom) {
        Set<Pokemon> all = new LinkedHashSet<>(rom.getPokemon());
        try {
            all.addAll(rom.getPokemonInclFormes());
        } catch (RuntimeException ignored) {
        }
        all.remove(null);
        for (Pokemon p : all) {
            boolean levelled = false;
            for (Evolution e : p.evolutionsFrom) {
                if (plainLevel(e.type)) {
                    levelled = true;
                }
            }
            for (Evolution e : p.evolutionsFrom) {
                if (plainLevel(e.type) || levelled) {
                    continue;
                }
                int level = e.type.usesLevel() && e.extraInfo > 0 ? e.extraInfo : (p.evolutionsTo.isEmpty() ? 30 : 37);
                e.type = EvolutionType.LEVEL;
                e.extraInfo = level;
                e.level = level;
                levelled = true;
            }
        }
    }

    static RomHandler levellingEvolutions(final RomHandler rom) {
        return (RomHandler) Proxy.newProxyInstance(RomHandler.class.getClassLoader(), new Class<?>[] { RomHandler.class },
                (proxy, method, args) -> {
                    if (method.getName().equals("saveRomFile") || method.getName().equals("saveRomDirectory")) {
                        levelAllEvolutions(rom);
                    }
                    try {
                        return method.invoke(rom, args);
                    } catch (InvocationTargetException e) {
                        throw e.getCause();
                    }
                });
    }

    static int fail(String why) {
        System.out.println("ERROR " + why);
        return 1;
    }

    // ---- Level caps -------------------------------------------------------------------

    // Ultra Sun and Ultra Moon: the grand trials' kahunas (Hala, Olivia, Nanu, Hapu), then Hau,
    // the first champion; the strongest Pokemon of each first battle (Serebii, "Grand Trials" of
    // Ultra Sun and Ultra Moon; Pokemon Database, Kahunas and Elite Four).  UPR does not tag
    // them.  The launcher keeps the same table (Mods.cpp) and does not load a 3DS game for it.
    static final int[] USUM_CAPS = { 16, 28, 44, 54, 60 };

    // The strongest Pokemon of a trainer.
    static int ace(Trainer t) {
        int max = 0;
        for (TrainerPokemon p : t.pokemon) max = Math.max(max, p.level);
        return max;
    }

    // The ace of the trainers carrying this tag; the lowest one when there are several (the gym
    // rematches of HeartGold and SoulSilver carry the same tags), -1 when none.
    static int tagged(List<Trainer> trainers, String tag) {
        int best = -1;
        for (Trainer t : trainers) {
            if (t == null || !tag.equals(t.tag) || t.pokemon == null || t.pokemon.isEmpty()) continue;
            int a = ace(t);
            if (best < 0 || a < best) best = a;
        }
        return best;
    }

    static int need(List<Trainer> trainers, String tag) {
        int v = tagged(trainers, tag);
        if (v <= 0) throw new IllegalStateException("no trainer tagged " + tag);
        return v;
    }

    // The cap for 0, 1, 2... badges: the ace of the next gym leader, in the game's order, then of
    // the League's champion.
    //   Black and White: the first gym has three leaders (GYM1, GYM9 and GYM10).  After the
    //     Elite Four the story ends with N (52) and Ghetsis (54), both UBER, not the champion
    //     Alder (77, after the story): the lowest UBER is N, the other UBER come later.
    //   HeartGold and SoulSilver: the 8 Johto leaders, then with 8 badges the higher of Lance and
    //     the weakest Kanto leader (the Kanto gyms come in any order: with 8 + k badges, the cap
    //     is the (k+1)-th weakest), then with 16 badges Red (UBER).  17 values.
    // The highest level among the trainers carrying this tag (UPR's Game Boy tags have no "-LEADER":
    // a gym's tag is shared by its trainers, whose strongest Pokemon is the leader's), -1 when none.
    static int tagMax(List<Trainer> trainers, String tag) {
        int best = -1;
        for (Trainer t : trainers) {
            if (t == null || !tag.equals(t.tag) || t.pokemon == null) continue;
            best = Math.max(best, ace(t));
        }
        return best;
    }

    static int needMax(List<Trainer> trainers, String tag) {
        int v = tagMax(trainers, tag);
        if (v <= 0) throw new IllegalStateException("no trainer tagged " + tag);
        return v;
    }

    // Red, Blue and Yellow (generation 1): the 8 gym leaders, then with 8 badges the strongest of the
    // Elite Four and of the League's rival (the champion).
    // Gold, Silver and Crystal (generation 2): the 8 Johto leaders, then with 8 badges the higher of the
    // champion and the weakest Kanto leader, the other Kanto leaders by strength, then Red (UBER): 17 values,
    // as HeartGold and SoulSilver.  The badges counted by the games are the two bytes' bits together.
    static List<Integer> gbCaps(List<Trainer> trainers, int gen) {
        List<Integer> out = new ArrayList<>();
        for (int g = 1; g <= 8; g++) out.add(needMax(trainers, "GYM" + g));
        if (gen == 1) {
            int top = 0;
            for (int e = 1; e <= 4; e++) top = Math.max(top, needMax(trainers, "ELITE" + e));
            for (int k = 0; k < 3; k++) top = Math.max(top, Math.max(0, tagMax(trainers, "RIVAL8-" + k)));
            out.add(top);
        } else {
            List<Integer> kanto = new ArrayList<>();
            for (int g = 9; g <= 16; g++) kanto.add(needMax(trainers, "GYM" + g));
            Collections.sort(kanto);
            out.add(Math.max(needMax(trainers, "CHAMPION"), kanto.get(0)));
            out.addAll(kanto.subList(1, kanto.size()));
            out.add(needMax(trainers, "UBER"));
        }
        for (int i = 1; i < out.size(); i++) out.set(i, Math.max(out.get(i), out.get(i - 1)));
        return out;
    }

    // Sun and Moon: the four kahunas' grand trials (tags ELITE1 to ELITE4, the lowest ace of each: the
    // Elite Four rematches carry the same tags), then Professor Kukui, the champion (RIVAL2-0 to 2).
    static List<Integer> sunMoonCaps(List<Trainer> trainers) {
        List<Integer> out = new ArrayList<>();
        for (int k = 1; k <= 4; k++) out.add(need(trainers, "ELITE" + k));
        int kukui = 0;
        for (int k = 0; k < 3; k++) kukui = Math.max(kukui, Math.max(0, tagMax(trainers, "RIVAL2-" + k)));
        if (kukui <= 0) throw new IllegalStateException("no trainer tagged RIVAL2");
        out.add(kukui);
        for (int i = 1; i < out.size(); i++) out.set(i, Math.max(out.get(i), out.get(i - 1)));
        return out;
    }

    // X, Y, Omega Ruby and Alpha Sapphire: the League's champion (Diantha, Steven).  Omega Ruby and
    // Alpha Sapphire also tag Steven's earlier and later battles CHAMPION: only the trainer class
    // "Champion", the lowest (the League's first battle).
    static int champion6(List<Trainer> trainers) {
        int best = -1;
        for (Trainer t : trainers) {
            if (t == null || !"CHAMPION".equals(t.tag) || t.pokemon == null || t.pokemon.isEmpty()) continue;
            if (t.fullDisplayName == null || !t.fullDisplayName.startsWith("Champion ")) continue;
            int a = ace(t);
            if (best < 0 || a < best) best = a;
        }
        if (best <= 0) throw new IllegalStateException("no trainer tagged CHAMPION");
        return best;
    }

    static List<Integer> caps(RomHandler rom, int trainerLevels) {
        List<Integer> out = new ArrayList<>();
        int gen = rom.generationOfPokemon();
        String code = rom.getROMCode();
        if (gen == 7 && (code.contains("-BND") || code.contains("-BNE"))) {
            return sunMoonCaps(rom.getTrainers());
        }
        if (gen == 7) {
            for (int v : USUM_CAPS) out.add(Math.min(100, (int) Math.round(v * (1 + trainerLevels / 100.0))));
            return out;
        }
        if (gen < 1 || gen > 6) throw new IllegalStateException("level caps: generations 1 to 6, Sun, Moon, Ultra Sun and Ultra Moon only");
        List<Trainer> trainers = rom.getTrainers();
        if (gen <= 2) return gbCaps(trainers, gen);
        boolean bw1 = gen == 5 && (code.startsWith("IRB") || code.startsWith("IRA"));
        boolean hgss = gen == 4 && (code.startsWith("IPK") || code.startsWith("IPG"));
        for (int g = 1; g <= 8; g++) {
            int v = need(trainers, "GYM" + g + "-LEADER");
            if (bw1 && g == 1) v = Math.max(v, Math.max(tagged(trainers, "GYM9-LEADER"), tagged(trainers, "GYM10-LEADER")));
            out.add(v);
        }
        if (hgss) {
            List<Integer> kanto = new ArrayList<>();
            for (int g = 9; g <= 16; g++) kanto.add(need(trainers, "GYM" + g + "-LEADER"));
            Collections.sort(kanto);
            out.add(Math.max(need(trainers, "CHAMPION"), kanto.get(0)));
            out.addAll(kanto.subList(1, kanto.size()));
            out.add(need(trainers, "UBER"));
        } else {
            out.add(gen == 6 ? champion6(trainers) : need(trainers, bw1 ? "UBER" : "CHAMPION"));
        }
        // Never down: a cap lower than the one before would take EXP away.
        for (int i = 1; i < out.size(); i++) out.set(i, Math.max(out.get(i), out.get(i - 1)));
        return out;
    }

    static RomHandler load(File inFile) throws Exception {
        RomHandler.Factory[] factories = { new Gen1RomHandler.Factory(), new Gen2RomHandler.Factory(), new Gen3RomHandler.Factory(),
                                           new Gen4RomHandler.Factory(), new Gen5RomHandler.Factory(),
                                           new Gen6RomHandler.Factory(), new Gen7RomHandler.Factory() };
        for (RomHandler.Factory f : factories) {
            if (f.isLoadable(inFile.getPath())) {
                RomHandler rom = f.create(RandomSource.instance());
                rom.loadRom(inFile.getPath());
                return rom;
            }
        }
        return null;
    }

    static int runCaps(String[] args) throws Exception {
        if (args.length < 2) return fail("usage: caps <rom> [--trainer-levels <pct>]");
        int trainerLevels = 0;
        for (int i = 2; i < args.length; i++) {
            if (args[i].equals("--trainer-levels") && i + 1 < args.length) {
                try { trainerLevels = Integer.parseInt(args[++i]); }
                catch (NumberFormatException e) { return fail("bad trainer level percentage"); }
            } else return fail("unknown argument " + args[i]);
        }
        File inFile = new File(args[1]).getAbsoluteFile();
        if (!inFile.isFile()) return fail("input ROM not found");
        RomHandler rom = load(inFile);
        if (rom == null) return fail("unsupported ROM (Pokemon games of generations 1 to 7)");
        StringBuilder sb = new StringBuilder();
        for (int v : caps(rom, trainerLevels)) sb.append(sb.length() > 0 ? "," : "").append(v);
        System.out.println("OK " + sb);
        return 0;
    }

    static int run(String[] args) throws Exception {
        if (args.length > 0 && args[0].equals("caps")) return runCaps(args);
        String in = null, out = null, opts = "";
        Long seed = null;
        int trainerLevels = 0, wildLevels = 0;
        boolean writeLog = false;
        for (int i = 0; i < args.length; i++) {
            String a = args[i];
            boolean hasValue = i + 1 < args.length;
            if (a.equals("--in") && hasValue) in = args[++i];
            else if (a.equals("--out") && hasValue) out = args[++i];
            else if (a.equals("--opts") && hasValue) opts = args[++i];
            else if (a.equals("--seed") && hasValue) {
                try { seed = Long.parseLong(args[++i]); }
                catch (NumberFormatException e) { return fail("bad seed"); }
            }
            else if (a.equals("--trainer-levels") && hasValue) {
                try { trainerLevels = Integer.parseInt(args[++i]); }
                catch (NumberFormatException e) { return fail("bad trainer level percentage"); }
                // UPR's own slider range.
                if (trainerLevels < -50 || trainerLevels > 50) return fail("trainer level percentage out of -50..50");
            }
            else if (a.equals("--wild-levels") && hasValue) {
                try { wildLevels = Integer.parseInt(args[++i]); }
                catch (NumberFormatException e) { return fail("bad wild level percentage"); }
                if (wildLevels < -50 || wildLevels > 50) return fail("wild level percentage out of -50..50");
            }
            else if (a.equals("--log")) writeLog = true;
            else return fail("unknown argument " + a);
        }
        if (in == null || out == null || seed == null) return fail("usage: --in <rom> --out <rom> --seed <n> [--opts a,b] [--log]");
        File inFile = new File(in).getAbsoluteFile();
        File outFile = new File(out).getAbsoluteFile();
        if (!inFile.isFile()) return fail("input ROM not found");
        if (inFile.equals(outFile)) return fail("output must differ from input");

        Set<String> o = new HashSet<>();
        for (String t : opts.split(",")) {
            t = t.trim();
            if (t.isEmpty()) continue;
            if (!KNOWN.contains(t)) return fail("unknown option " + t);
            o.add(t);
        }

        RomHandler rom = load(inFile);
        if (rom == null) return fail("unsupported ROM (Pokemon games of generations 1 to 7)");

        Settings settings = build(o, trainerLevels, wildLevels);
        int tweaks = settings.getCurrentMiscTweaks();
        if ((rom.miscTweaksAvailable() & tweaks) != tweaks) return fail("option not supported by this game");
        if ((rom.generationOfPokemon() <= 3 || rom.generationOfPokemon() >= 6) && rebalancingArm9(o)) return fail("option not supported by this game");
        // Fields the GUI always fills and the settings string (logged) reads.
        settings.setRomName(rom.getROMName());
        settings.setSelectedEXPCurve(o.contains("expfast") ? ExpCurve.FAST : ExpCurve.MEDIUM_FAST);
        settings.setCustomNames(FileFunctions.getCustomNames());
        settings.tweakForRom(rom);

        ByteArrayOutputStream logBytes = new ByteArrayOutputStream();
        PrintStream log = new PrintStream(logBytes, false, "UTF-8");
        ResourceBundle bundle = ResourceBundle.getBundle("com/dabomstew/pkrandom/newgui/Bundle");
        boolean rebalancing = trainerLevels != 0 || wildLevels != 0 || !Collections.disjoint(o, REBALANCING);
        boolean drawsNothing = rebalancing && REBALANCING.containsAll(o);
        RomHandler handler = drawsNothing ? keepingIntroPokemon(rom) : rom;
        if (o.contains("evofix")) handler = levellingEvolutions(handler);
        Randomizer randomizer = new Randomizer(settings, handler, bundle, false);
        int check = randomizer.randomize(outFile.getPath(), log, seed);
        log.close();
        if (!outFile.isFile()) return fail("randomizer wrote no ROM");

        if (writeLog) {
            try (FileOutputStream fos = new FileOutputStream(outFile.getPath() + ".log")) {
                fos.write(new byte[] { (byte) 0xEF, (byte) 0xBB, (byte) 0xBF });
                fos.write(logBytes.toByteArray());
            }
        }
        System.out.println("OK " + Integer.toHexString(check).toUpperCase());
        return 0;
    }

    public static void main(String[] args) {
        int code;
        try {
            code = run(args);
        } catch (Throwable t) {
            String m = t.getMessage();
            code = fail(t.getClass().getSimpleName() + (m != null ? ": " + m.replace('\n', ' ') : ""));
        }
        System.out.flush();
        System.exit(code);
    }
}
