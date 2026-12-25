package org.example.ascendrix.shell;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.ToNumberPolicy;
import com.google.gson.reflect.TypeToken;
import org.example.ascendrix.shell.input.KeyBindingConfig;
import org.example.ascendrix.shell.input.KeyBindingConfig.InputAction;
import org.example.ascendrix.core.mechanics.HandlingConfig;
import org.example.ascendrix.core.mode.GameMode;
import org.example.ascendrix.core.piece.TetrominoType;
import org.example.ascendrix.core.profile.*;
import org.example.ascendrix.core.replay.EventKind;
import org.example.ascendrix.core.replay.PiecePlacement;
import org.example.ascendrix.core.replay.ReplayData;
import org.example.ascendrix.core.replay.ReplayEvent;
import org.example.ascendrix.core.replay.ReplayMetadata;

import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

public class StorageAdapter {
    private static final Path DATA_DIR = Paths.get("data");
    private static final Path PROFILE_PATH = DATA_DIR.resolve("profile.json");
    private static final Path REPLAY_DIR = DATA_DIR.resolve("replays");

    private static final boolean IS_WINDOWS = System.getProperty("os.name", "")
            .toLowerCase(Locale.ROOT)
            .contains("win");
    private static final Gson GSON = new GsonBuilder()
            .setObjectToNumberStrategy(ToNumberPolicy.LONG_OR_DOUBLE)
            .setPrettyPrinting()
            .create();
    private static final Gson COMPACT_GSON = new Gson();

    private static final Type MAP_OBJECT_TYPE = TypeToken.getParameterized(
            Map.class,
            String.class,
            Object.class
    ).getType();

    private PlayerProfile activeProfile;
    private GraphicsBackend graphicsBackend = GraphicsBackend.defaultForOs(IS_WINDOWS);

    // ==================== Unified Save File (profile.json) ====================

    public PlayerProfile loadProfile() {
        if (!Files.exists(PROFILE_PATH)) {
            this.activeProfile = new PlayerProfile();
            this.graphicsBackend = GraphicsBackend.defaultForOs(IS_WINDOWS);
            return this.activeProfile;
        }

        try (Reader reader = Files.newBufferedReader(PROFILE_PATH, StandardCharsets.UTF_8)) {
            Map<String, Object> raw = GSON.fromJson(reader, MAP_OBJECT_TYPE);
            if (raw == null || raw.isEmpty()) {
                this.activeProfile = new PlayerProfile();
                this.graphicsBackend = GraphicsBackend.defaultForOs(IS_WINDOWS);
                return this.activeProfile;
            }

            long bestSprint = getLong(raw, "bestSprintTimeMs", Long.MAX_VALUE);
            long bestMarathon = getLong(raw, "bestMarathonScore", 0L);
            long bestUltra = getLong(raw, "bestUltraScore", 0L);
            boolean masterGm = Boolean.TRUE.equals(raw.get("masterGM"))
                    || Boolean.TRUE.equals(raw.get("master10GM"));
            boolean masterExtraGm = Boolean.TRUE.equals(raw.get("masterExtraGM"))
                    || Boolean.TRUE.equals(raw.get("master11GM"));
            boolean masterExtraUnlocked = Boolean.TRUE.equals(raw.get("masterExtraUnlocked"))
                    || Boolean.TRUE.equals(raw.get("master11Unlocked"));
            boolean odUnlocked = Boolean.TRUE.equals(raw.get("overdriveUnlocked"));
            boolean tutorialCompleted = Boolean.TRUE.equals(raw.get("tutorialCompleted"));



            var scores = parseScoreMap(raw.get("scores"));
            var keybinds = parseKeybindMap(raw.get("keybinds"));
            HandlingConfig handling = parseHandling(raw.get("handling"));

            this.activeProfile = new PlayerProfile(
                    scores,
                    keybinds,
                    handling,
                    bestSprint,
                    bestMarathon,
                    bestUltra,
                    masterGm,
                    masterExtraGm,
                    masterExtraUnlocked,
                    odUnlocked,
                    tutorialCompleted
            );

            if (raw.get("audio") instanceof Map<?, ?> audioMap) {
                this.activeProfile.setMasterVolume(getRawDouble(audioMap.get("masterVolume"), PlayerProfile.DEFAULT_MASTER_VOLUME));
                this.activeProfile.setBgmVolume(getRawDouble(audioMap.get("bgmVolume"), PlayerProfile.DEFAULT_BGM_VOLUME));
                this.activeProfile.setSeVolume(getRawDouble(audioMap.get("seVolume"), PlayerProfile.DEFAULT_SE_VOLUME));
                this.activeProfile.setMuted(Boolean.TRUE.equals(audioMap.get("muted")));
            }
            if (raw.get("graphicsBackend") instanceof String backendStr) {
                this.graphicsBackend = GraphicsBackend.fromString(backendStr).normalizeForOs(IS_WINDOWS);
            } else {
                this.graphicsBackend = GraphicsBackend.defaultForOs(IS_WINDOWS);
            }
            if (raw.get("vsyncEnabled") instanceof Boolean vsyncBool) {
                this.activeProfile.setVsyncEnabled(vsyncBool);
            }
            return this.activeProfile;
        } catch (Exception e) {
            System.err.println("Error reading player profile: " + e.getMessage());
            this.activeProfile = new PlayerProfile();
            this.graphicsBackend = GraphicsBackend.defaultForOs(IS_WINDOWS);
            return this.activeProfile;
        }
    }

    public void saveProfile(PlayerProfile profile) {
        if (profile == null) return;
        this.activeProfile = profile;
        try {
            if (PROFILE_PATH.getParent() != null) {
                Files.createDirectories(PROFILE_PATH.getParent());
            }

            Map<String, Object> data = new LinkedHashMap<>();
            data.put("bestSprintTimeMs", profile.getBestSprintTimeMs());
            data.put("bestMarathonScore", profile.getBestMarathonScore());
            data.put("bestUltraScore", profile.getBestUltraScore());
            data.put("masterGM", profile.isMasterGM());
            data.put("masterExtraGM", profile.isMasterExtraGM());
            data.put("masterExtraUnlocked", profile.isMasterExtraUnlocked());
            data.put("overdriveUnlocked", profile.isOverdriveUnlocked());
            data.put("tutorialCompleted", profile.isTutorialCompleted());
            data.put("handling", serializeHandling(profile.getHandlingConfig()));
            data.put("keybinds", new LinkedHashMap<>(profile.getKeyBindingConfig().toSerializableMap()));

            Map<String, Object> audioData = new LinkedHashMap<>();
            audioData.put("masterVolume", profile.getMasterVolume());
            audioData.put("bgmVolume", profile.getBgmVolume());
            audioData.put("seVolume", profile.getSeVolume());
            audioData.put("muted", profile.isMuted());
            data.put("audio", audioData);

            data.put("scores", serializeScoreMap(profile.getScoreManager()));
            data.put("graphicsBackend", graphicsBackend.name());
            data.put("vsyncEnabled", profile.isVsyncEnabled());
            try (Writer writer = Files.newBufferedWriter(PROFILE_PATH, StandardCharsets.UTF_8)) {
                GSON.toJson(data, writer);
            }
        } catch (IOException e) {
            System.err.println("Error saving player profile: " + e.getMessage());
        }
    }

    public GraphicsBackend loadGraphicsBackend() {
        if (activeProfile == null) {
            loadProfile();
        }
        return graphicsBackend;
    }

    public void saveGraphicsBackend(GraphicsBackend backend) {
        if (backend == null) return;
        if (activeProfile == null) {
            loadProfile();
        }
        this.graphicsBackend = backend.normalizeForOs(IS_WINDOWS);
        saveProfile(activeProfile);
    }

    public boolean recordAndSaveRun(
            PlayerProfile profile,
            GameMode mode,
            ScoreRecord record,
            boolean isClear,
            boolean achievedGM
    ) {
        if (profile == null || mode == null || record == null) {
            System.err.println("[StorageAdapter] Skipping save: null profile, mode, or record");
            return false;
        }
        boolean newlyUnlocked = profile.recordRun(
                mode,
                record,
                isClear,
                achievedGM
        );
        saveProfile(profile);
        return newlyUnlocked;
    }

    // ==================== Handling Delegation ====================

    public HandlingConfig loadHandling() {
        if (activeProfile == null) {
            loadProfile();
        }
        return activeProfile.getHandlingConfig();
    }

    public void saveHandling(HandlingConfig config) {
        if (config == null) return;
        if (activeProfile == null) {
            loadProfile();
        }
        activeProfile.setHandlingConfig(config);
        saveProfile(activeProfile);
    }

    private HandlingConfig parseHandling(Object handlingObj) {
        if (!(handlingObj instanceof Map<?, ?> raw)) {
            return HandlingConfig.defaultConfig();
        }
        long dasNs = getRawLong(raw.get("dasNs"), HandlingConfig.DEFAULT_DAS_NS);
        long arrNs = getRawLong(raw.get("arrNs"), HandlingConfig.DEFAULT_ARR_NS);
        long sdfNs = getRawLong(raw.get("sdfNs"), HandlingConfig.DEFAULT_SDF_NS);
        boolean instantArr = Boolean.TRUE.equals(raw.get("instantArr"));
        boolean instantSdf = Boolean.TRUE.equals(raw.get("instantSdf"));
        return new HandlingConfig(dasNs, arrNs, sdfNs, instantArr, instantSdf);
    }

    private Map<String, Object> serializeHandling(HandlingConfig config) {
        HandlingConfig safe = (config != null) ? config : HandlingConfig.defaultConfig();
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("dasNs", safe.getDasNs());
        data.put("arrNs", safe.getArrNs());
        data.put("sdfNs", safe.getSdfNs());
        data.put("instantArr", safe.isInstantArr());
        data.put("instantSdf", safe.isInstantSdf());
        return data;
    }

    // ==================== Keybinds Delegation ====================

    public boolean loadKeybinds(KeyBindingConfig config) {
        if (config == null) return false;
        if (activeProfile == null) {
            loadProfile();
        }
        Map<String, String> saved = activeProfile.getKeyBindingConfig().toSerializableMap();
        if (saved.isEmpty()) {
            return false;
        }
        if (config != activeProfile.getKeyBindingConfig()) {
            config.replaceAll(saved);
        }
        return true;
    }

    public void saveKeybinds(KeyBindingConfig config) {
        if (config == null) return;
        if (activeProfile == null) {
            loadProfile();
        }
        if (config != activeProfile.getKeyBindingConfig()) {
            activeProfile.getKeyBindingConfig().replaceAll(config.toSerializableMap());
        }
        saveProfile(activeProfile);
    }

    private Map<String, String> parseKeybindMap(Object keybindsObj) {
        Map<String, String> result = new LinkedHashMap<>();
        if (!(keybindsObj instanceof Map<?, ?> rawMap)) {
            return result;
        }
        for (var entry : rawMap.entrySet()) {
            if (entry.getKey() instanceof String action && entry.getValue() instanceof String key) {
                result.put(action, key);
            }
        }
        return result;
    }

    // ==================== Scores Serialization ====================

    private Map<String, List<ScoreRecord>> parseScoreMap(Object scoresObj) {
        Map<String, List<ScoreRecord>> result = new LinkedHashMap<>();
        if (!(scoresObj instanceof Map<?, ?> rawMap)) {
            return result;
        }

        for (var entry : rawMap.entrySet()) {
            if (!(entry.getKey() instanceof String rawMode) || !(entry.getValue() instanceof List<?> rawList)) {
                continue;
            }
            String modeKey = "MASTER_11".equalsIgnoreCase(rawMode)
                    ? GameMode.MASTER_EXTRA.name()
                    : rawMode.toUpperCase(Locale.ROOT);

            List<ScoreRecord> records = new ArrayList<>(rawList.size());
            for (Object itemObj : rawList) {
                if (!(itemObj instanceof Map<?, ?> item)) continue;

                long elapsedMs = getRawLong(item.get("elapsedMs"), 0L);

                ScoreRecord record = switch (modeKey) {
                    case "SPRINT" -> {
                        long time = (elapsedMs > 0L) ? elapsedMs : getRawLong(item.get("sortValue"), 0L);
                        double pps = getRawDouble(item.get("pps"), 0.0);
                        yield ScoreRecord.forSprint(time, pps);
                    }
                    case "MARATHON", "ULTRA" -> {
                        long score = item.containsKey("score")
                                ? getRawLong(item.get("score"), 0L)
                                : getRawLong(item.get("sortValue"), 0L);
                        yield ScoreRecord.forScoreAttack(score, elapsedMs);
                    }
                    default -> { // MASTER, MASTER_EXTRA, OVERDRIVE
                        String grade = (item.get("grade") instanceof String g)
                                ? g
                                : (item.get("displayValue") instanceof String d ? d : "");
                        int gradeRank = item.containsKey("gradeRank")
                                ? (int) getRawLong(item.get("gradeRank"), 0L)
                                : (int) getRawLong(item.get("sortValue"), 0L);
                        yield ScoreRecord.forGradeMode(gradeRank, grade, elapsedMs);
                    }
                };
                records.add(record);
            }
            result.put(modeKey, records);
        }
        return result;
    }

    private Map<String, Object> serializeScoreMap(ScoreManager scoreManager) {
        Map<String, Object> serialized = new LinkedHashMap<>();
        for (var entry : scoreManager.getAllScoresSnapshot().entrySet()) {
            String modeKey = "MASTER_11".equalsIgnoreCase(entry.getKey())
                    ? GameMode.MASTER_EXTRA.name()
                    : entry.getKey().toUpperCase(Locale.ROOT);

            List<Object> rawList = new ArrayList<>();
            for (ScoreRecord record : entry.getValue()) {
                Map<String, Object> item = new LinkedHashMap<>();
                switch (modeKey) {
                    case "SPRINT" -> {
                        item.put("elapsedMs", record.elapsedMs());
                        item.put("pps", Math.round(record.pps() * 100.0) / 100.0);
                    }
                    case "MARATHON", "ULTRA" -> {
                        item.put("score", record.score());
                        item.put("elapsedMs", record.elapsedMs());
                    }
                    default -> { // MASTER, MASTER_EXTRA, OVERDRIVE
                        item.put("grade", record.grade());
                        item.put("gradeRank", record.gradeRank());
                        item.put("elapsedMs", record.elapsedMs());
                    }
                }
                rawList.add(item);
            }
            serialized.put(modeKey, rawList);
        }
        return serialized;
    }

    // ==================== Replays Persistence ====================

    public Path saveReplay(ReplayData replay) {
        Objects.requireNonNull(replay, "replay");
        try {
            Files.createDirectories(REPLAY_DIR);
            String safeId = replay.getReplayId().replaceAll("[^a-zA-Z0-9._-]", "_");
            Path target = REPLAY_DIR.resolve(safeId + ".json");
            String json = formatReplayJson(replay);
            Files.writeString(target, json, StandardCharsets.UTF_8);
            return target;
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to save replay: " + replay.getReplayId(), e);
        }
    }

    public Optional<ReplayData> loadReplay(String replayId) {
        if (replayId == null || replayId.isBlank()) return Optional.empty();
        String safeId = replayId.replaceAll("[^a-zA-Z0-9._-]", "_");
        Path file = REPLAY_DIR.resolve(safeId + ".json");
        if (!Files.exists(file)) return Optional.empty();

        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            Map<String, Object> raw = GSON.fromJson(reader, MAP_OBJECT_TYPE);
            if (raw == null || raw.isEmpty()) {
                return Optional.empty();
            }
            return Optional.of(parseReplay(raw));
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    public List<ReplayMetadata> listReplays() {
        if (!Files.isDirectory(REPLAY_DIR)) return List.of();
        List<ReplayMetadata> list = new ArrayList<>();
        try (var stream = Files.list(REPLAY_DIR)) {
            stream.filter(p -> p.toString().endsWith(".json"))
                    .forEach(path -> {
                        try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
                            Map<String, Object> raw = GSON.fromJson(reader, MAP_OBJECT_TYPE);
                            if (raw != null && !raw.isEmpty()) {
                                list.add(parseReplayMetadata(raw));
                            }
                        } catch (Exception ignored) {
                            // Skip corrupted replay file
                        }
                    });
        } catch (IOException ignored) {
        }
        list.sort(Comparator.comparingLong(ReplayMetadata::getRecordedAtEpochMs).reversed());
        return list;
    }

    public boolean deleteReplay(String replayId) {
        if (replayId == null || replayId.isBlank()) return false;
        String safeId = replayId.replaceAll("[^a-zA-Z0-9._-]", "_");
        try {
            return Files.deleteIfExists(REPLAY_DIR.resolve(safeId + ".json"));
        } catch (IOException e) {
            return false;
        }
    }

    /**
     * Pretty-prints top-level replay metadata while keeping each ReplayEvent and PiecePlacement
     * on a single compact line so full runs stay ~400-550 lines instead of 3,600+.
     */
    private String formatReplayJson(ReplayData replay) {
        StringBuilder sb = new StringBuilder(16_384);
        sb.append("{\n");
        sb.append("  \"replayId\": ").append(COMPACT_GSON.toJson(replay.getReplayId())).append(",\n");
        sb.append("  \"playerName\": ").append(COMPACT_GSON.toJson(replay.getPlayerName())).append(",\n");
        sb.append("  \"recordedAtEpochMs\": ").append(replay.getRecordedAtEpochMs()).append(",\n");
        sb.append("  \"mode\": ").append(COMPACT_GSON.toJson(replay.getMode().name())).append(",\n");
        sb.append("  \"rngSeed\": \"").append(replay.getRngSeed()).append("\",\n");
        sb.append("  \"cleared\": ").append(replay.isCleared()).append(",\n");
        sb.append("  \"record\": ").append(COMPACT_GSON.toJson(replay.getRecord())).append(",\n");
        sb.append("  \"handling\": ").append(COMPACT_GSON.toJson(serializeHandling(replay.getHandling()))).append(",\n");

        List<ReplayEvent> events = replay.getEvents();
        sb.append("  \"events\": [");
        if (!events.isEmpty()) {
            sb.append('\n');
            for (int i = 0; i < events.size(); i++) {
                ReplayEvent ev = events.get(i);
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("t", ev.offsetNs());
                m.put("k", ev.kind().name());
                m.put("a", ev.action().name());
                sb.append("    ").append(COMPACT_GSON.toJson(m));
                if (i + 1 < events.size()) sb.append(',');
                sb.append('\n');
            }
            sb.append("  ");
        }
        sb.append("],\n");

        List<PiecePlacement> placements = replay.getPlacements();
        sb.append("  \"placements\": [");
        if (!placements.isEmpty()) {
            sb.append('\n');
            for (int i = 0; i < placements.size(); i++) {
                PiecePlacement p = placements.get(i);
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("i", p.pieceIndex());
                m.put("t", p.offsetMs());
                m.put("p", p.type().name());
                m.put("x", p.x());
                m.put("y", p.y());
                m.put("r", p.rotation());
                m.put("c", p.cells());
                m.put("l", p.linesCleared());
                sb.append("    ").append(COMPACT_GSON.toJson(m));
                if (i + 1 < placements.size()) sb.append(',');
                sb.append('\n');
            }
            sb.append("  ");
        }
        sb.append("]\n");
        sb.append("}\n");
        return sb.toString();
    }

    private ReplayMetadata parseReplayMetadata(Map<String, Object> raw) {
        String replayId = String.valueOf(raw.get("replayId"));
        String playerName = String.valueOf(raw.getOrDefault("playerName", "PLAYER"));
        long recordedAt = getLong(raw, "recordedAtEpochMs", 0L);
        GameMode mode = GameMode.valueOf(String.valueOf(raw.get("mode")));
        boolean cleared = Boolean.TRUE.equals(raw.get("cleared"));

        ScoreRecord record;
        if (raw.get("record") instanceof Map<?, ?> recMap) {
            long sortVal = getRawLong(recMap.get("sortValue"), 0L);
            long elapsedMs = getRawLong(recMap.get("elapsedMs"), 0L);
            double pps = (recMap.get("pps") instanceof Number n) ? n.doubleValue() : 0.0;
            String grade = (recMap.get("grade") != null) ? String.valueOf(recMap.get("grade")) : "";
            record = new ScoreRecord(sortVal, elapsedMs, pps, grade);
        } else {
            long legacyMs = getLong(raw, "durationMs", 0L);
            String legacyText = String.valueOf(raw.getOrDefault("finalResultText", ""));
            record = new ScoreRecord(0L, legacyMs, 0.0, legacyText);
        }

        return new ReplayMetadata(replayId, playerName, recordedAt, mode, cleared, record);
    }

    private ReplayData parseReplay(Map<String, Object> raw) {
        ReplayMetadata meta = parseReplayMetadata(raw);
        Object rawSeed = raw.get("rngSeed");
        long rngSeed = (rawSeed instanceof Number n)
                ? n.longValue()
                : Long.parseLong(String.valueOf(rawSeed));
        HandlingConfig handling = parseHandling(raw.get("handling"));

        List<ReplayEvent> events = new ArrayList<>();
        if (raw.get("events") instanceof List<?> rawEvents) {
            for (Object itemObj : rawEvents) {
                if (!(itemObj instanceof Map<?, ?> m)) continue;
                long t = getRawLong(m.get("t"), 0L);
                EventKind kind = EventKind.valueOf(String.valueOf(m.get("k")));
                InputAction action = InputAction.valueOf(String.valueOf(m.get("a")));
                events.add(new ReplayEvent(t, kind, action));
            }
        }

        List<PiecePlacement> placements = new ArrayList<>();
        if (raw.get("placements") instanceof List<?> rawPlacements) {
            for (Object itemObj : rawPlacements) {
                if (!(itemObj instanceof Map<?, ?> m)) continue;
                int index = (int) getRawLong(m.get("i"), placements.size());
                long offsetMs = getRawLong(m.get("t"), 0L);
                TetrominoType type = TetrominoType.valueOf(String.valueOf(m.get("p")));
                int x = (int) getRawLong(m.get("x"), 0L);
                int y = (int) getRawLong(m.get("y"), 0L);
                int rotation = (int) getRawLong(m.get("r"), 0L);
                int linesCleared = (int) getRawLong(m.get("l"), 0L);
                int[][] cells = parseCells(m.get("c"));
                placements.add(new PiecePlacement(index, offsetMs, type, x, y, rotation, cells, linesCleared));
            }
        }

        return new ReplayData(
                meta.getReplayId(),
                meta.getPlayerName(),
                meta.getRecordedAtEpochMs(),
                meta.getMode(),
                rngSeed,
                handling,
                meta.isCleared(),
                meta.getRecord(),
                events,
                placements
        );
    }

    private int[][] parseCells(Object rawCells) {
        if (!(rawCells instanceof List<?> outer)) {
            return new int[0][2];
        }
        int[][] cells = new int[outer.size()][2];
        for (int i = 0; i < outer.size(); i++) {
            if (outer.get(i) instanceof List<?> pair && pair.size() >= 2) {
                cells[i][0] = (int) getRawLong(pair.get(0), 0L);
                cells[i][1] = (int) getRawLong(pair.get(1), 0L);
            }
        }
        return cells;
    }

    // ==================== Raw Map Helpers ====================

    private long getLong(Map<String, Object> map, String key, long fallback) {
        return getRawLong(map.get(key), fallback);
    }

    private long getRawLong(Object val, long fallback) {
        return (val instanceof Number num) ? num.longValue() : fallback;
    }

    private double getRawDouble(Object val, double fallback) {
        return (val instanceof Number num) ? num.doubleValue() : fallback;
    }
}