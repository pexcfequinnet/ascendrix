package org.example.ascendrix.shell;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import org.example.ascendrix.core.input.KeyBindingConfig;
import org.example.ascendrix.core.mechanics.HandlingConfig;
import org.example.ascendrix.core.mode.GameMode;
import org.example.ascendrix.core.profile.*;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class StorageAdapter {
    private static final Path DATA_DIR = Paths.get("data");
    private static final Path PROFILE_PATH = DATA_DIR.resolve("profile.json");

    private static final boolean IS_WINDOWS = System.getProperty("os.name", "")
            .toLowerCase(Locale.ROOT)
            .contains("win");

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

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
            boolean m10Gm = Boolean.TRUE.equals(raw.get("master10GM"));
            boolean m11Gm = Boolean.TRUE.equals(raw.get("master11GM"));
            boolean m11Unlocked = Boolean.TRUE.equals(raw.get("master11Unlocked"));
            boolean odUnlocked = Boolean.TRUE.equals(raw.get("overdriveUnlocked"));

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
                    m10Gm,
                    m11Gm,
                    m11Unlocked,
                    odUnlocked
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
            data.put("master10GM", profile.isMaster10GM());
            data.put("master11GM", profile.isMaster11GM());
            data.put("master11Unlocked", profile.isMaster11Unlocked());
            data.put("overdriveUnlocked", profile.isOverdriveUnlocked());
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
            String playerName,
            long sortValue,
            String displayValue,
            long elapsedMs,
            boolean isClear,
            boolean achievedGM
    ) {
        if (profile == null) return false;
        boolean newlyUnlocked = profile.recordRun(
                mode,
                playerName,
                sortValue,
                displayValue,
                elapsedMs,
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
            if (!(entry.getKey() instanceof String mode) || !(entry.getValue() instanceof List<?> rawList)) {
                continue;
            }
            List<ScoreRecord> records = new ArrayList<>(rawList.size());
            for (Object itemObj : rawList) {
                if (!(itemObj instanceof Map<?, ?> item)) continue;

                String playerName = (item.get("playerName") instanceof String s) ? s : "PLAYER";
                long sortValue = getRawLong(item.get("sortValue"), 0L);
                String displayValue = (item.get("displayValue") instanceof String s)
                        ? s
                        : String.valueOf(sortValue);
                long elapsedMs = getRawLong(item.get("elapsedMs"), 0L);

                if (elapsedMs <= 0L && "SPRINT".equalsIgnoreCase(mode) && sortValue > 0L) {
                    elapsedMs = sortValue;
                }
                records.add(new ScoreRecord(playerName, sortValue, displayValue, elapsedMs));
            }
            result.put(mode, records);
        }
        return result;
    }

    private Map<String, Object> serializeScoreMap(ScoreManager scoreManager) {
        Map<String, Object> serialized = new LinkedHashMap<>();
        for (var entry : scoreManager.getAllScoresSnapshot().entrySet()) {
            List<Object> rawList = new ArrayList<>();
            for (ScoreRecord record : entry.getValue()) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("playerName", record.getPlayerName());
                item.put("sortValue", record.getSortValue());
                item.put("displayValue", record.getDisplayValue());
                item.put("elapsedMs", record.getElapsedMs());
                rawList.add(item);
            }
            serialized.put(entry.getKey(), rawList);
        }
        return serialized;
    }

    public Path getProfilePath() {
        return PROFILE_PATH;
    }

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