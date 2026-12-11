package org.example.ascendrix.shell.audio;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;

public final class BgmLoopConfig {

    public static final Path CONFIG_PATH = Paths.get("audio", "bgm_loops.properties");

    public enum TimeUnitOption {
        MS("ms"),
        SECONDS("s"),
        FRAMES("frames");

        private final String label;

        TimeUnitOption(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }

        @Override
        public String toString() {
            return label;
        }

        public static TimeUnitOption fromString(String raw) {
            if (raw == null || raw.isBlank()) return MS;
            for (TimeUnitOption opt : values()) {
                if (opt.name().equalsIgnoreCase(raw) || opt.label.equalsIgnoreCase(raw)) {
                    return opt;
                }
            }
            return MS;
        }
    }

    public record TrackConfig(
            String filePath,
            double startTime,
            TimeUnitOption startUnit,
            double loopStart,
            TimeUnitOption loopUnit
    ) {
        public static final TrackConfig DEFAULT =
                new TrackConfig(null, 0.0, TimeUnitOption.MS, 0.0, TimeUnitOption.MS);

        public TrackConfig(String filePath, double loopStart, TimeUnitOption unit) {
            this(filePath, 0.0, TimeUnitOption.MS, loopStart, unit);
        }

        public TrackConfig {
            if (filePath != null && filePath.isBlank()) {
                filePath = null;
            }
            if (Double.isNaN(startTime) || Double.isInfinite(startTime) || startTime < 0.0) {
                startTime = 0.0;
            }
            if (startUnit == null) {
                startUnit = TimeUnitOption.MS;
            }
            if (Double.isNaN(loopStart) || Double.isInfinite(loopStart) || loopStart < 0.0) {
                loopStart = 0.0;
            }
            if (loopUnit == null) {
                loopUnit = TimeUnitOption.MS;
            }
        }

        public TimeUnitOption unit() {
            return loopUnit;
        }

        public boolean isDefault() {
            return filePath == null
                    && startTime <= 0.0 && startUnit == TimeUnitOption.MS
                    && loopStart <= 0.0 && loopUnit == TimeUnitOption.MS;
        }

        public Path resolveAssignedPath() {
            if (filePath == null) return null;
            try {
                Path p = Paths.get(filePath);
                return Files.isRegularFile(p) ? p : null;
            } catch (Exception ignored) {
                return null;
            }
        }

        public int startToFrame(double sampleRate, int totalFrames) {
            return offsetToFrame(startTime, startUnit, sampleRate, totalFrames);
        }

        public int loopToFrame(double sampleRate, int totalFrames) {
            return offsetToFrame(loopStart, loopUnit, sampleRate, totalFrames);
        }

        public int toFrame(double sampleRate, int totalFrames) {
            return loopToFrame(sampleRate, totalFrames);
        }

        public double convertStartTo(TimeUnitOption targetUnit, double sampleRate) {
            return convertValue(startTime, startUnit, targetUnit, sampleRate);
        }

        public double convertLoopTo(TimeUnitOption targetUnit, double sampleRate) {
            return convertValue(loopStart, loopUnit, targetUnit, sampleRate);
        }

        public double convertTo(TimeUnitOption targetUnit, double sampleRate) {
            return convertLoopTo(targetUnit, sampleRate);
        }

        public String formatStartDisplay() {
            return formatOffset(startTime, startUnit, "0:00");
        }

        public String formatLoopDisplay() {
            return formatOffset(loopStart, loopUnit, "Start");
        }

        private static int offsetToFrame(double value, TimeUnitOption unit, double sampleRate, int totalFrames) {
            if (totalFrames <= 1 || value <= 0.0) return 0;
            double rate = sampleRate > 0 ? sampleRate : 44100.0;
            long rawFrame = switch (unit) {
                case MS -> Math.round((value / 1000.0) * rate);
                case SECONDS -> Math.round(value * rate);
                case FRAMES -> Math.round(value);
            };
            return (int) Math.clamp(rawFrame, 0L, (long) totalFrames - 1L);
        }

        private static double convertValue(
                double value,
                TimeUnitOption fromUnit,
                TimeUnitOption targetUnit,
                double sampleRate
        ) {
            if (targetUnit == null || targetUnit == fromUnit) return value;
            double rate = sampleRate > 0 ? sampleRate : 44100.0;
            double ms = switch (fromUnit) {
                case MS -> value;
                case SECONDS -> value * 1000.0;
                case FRAMES -> (value / rate) * 1000.0;
            };
            return switch (targetUnit) {
                case MS -> ms;
                case SECONDS -> ms / 1000.0;
                case FRAMES -> Math.round((ms / 1000.0) * rate);
            };
        }

        private static String formatOffset(double value, TimeUnitOption unit, String zeroTag) {
            if (value <= 0.0) {
                return "0 " + unit.getLabel() + " (" + zeroTag + ")";
            }
            if (unit == TimeUnitOption.FRAMES) {
                return Math.round(value) + " frames";
            }
            return String.format(Locale.ROOT, "%.2f %s", value, unit.getLabel());
        }
    }

    private final Map<BgmTrack, TrackConfig> entries = new EnumMap<>(BgmTrack.class);

    public BgmLoopConfig() {
        reload();
    }

    public synchronized void reload() {
        entries.clear();
        if (!Files.isRegularFile(CONFIG_PATH)) {
            return;
        }
        Properties props = new Properties();
        try (InputStream in = Files.newInputStream(CONFIG_PATH)) {
            props.load(in);
        } catch (IOException e) {
            System.err.println("[Audio] Failed to read " + CONFIG_PATH + ": " + e.getMessage());
            return;
        }

        for (BgmTrack track : BgmTrack.values()) {
            String stem = track.getFileStem();
            String rawFile = props.getProperty(stem + ".file");

            double startVal = parseDouble(props.getProperty(stem + ".start"));
            TimeUnitOption startUnit = TimeUnitOption.fromString(props.getProperty(stem + ".startUnit"));

            double loopVal = parseDouble(props.getProperty(stem + ".loopStart"));
            String rawLoopUnit = props.getProperty(stem + ".loopUnit");
            if (rawLoopUnit == null) {
                rawLoopUnit = props.getProperty(stem + ".unit");
            }
            TimeUnitOption loopUnit = TimeUnitOption.fromString(rawLoopUnit);

            TrackConfig cfg = new TrackConfig(rawFile, startVal, startUnit, loopVal, loopUnit);
            if (!cfg.isDefault()) {
                entries.put(track, cfg);
            }
        }
    }

    private static double parseDouble(String raw) {
        if (raw == null) return 0.0;
        try {
            return Double.parseDouble(raw.trim());
        } catch (NumberFormatException ignored) {
            return 0.0;
        }
    }

    public synchronized void save() {
        try {
            if (CONFIG_PATH.getParent() != null) {
                Files.createDirectories(CONFIG_PATH.getParent());
            }
            Properties props = new Properties();
            for (BgmTrack track : BgmTrack.values()) {
                TrackConfig cfg = entries.get(track);
                if (cfg != null && !cfg.isDefault()) {
                    String stem = track.getFileStem();
                    if (cfg.filePath() != null) {
                        props.setProperty(stem + ".file", cfg.filePath());
                    }
                    if (cfg.startTime() > 0.0 || cfg.startUnit() != TimeUnitOption.MS) {
                        props.setProperty(stem + ".start", Double.toString(cfg.startTime()));
                        props.setProperty(stem + ".startUnit", cfg.startUnit().name());
                    }
                    if (cfg.loopStart() > 0.0 || cfg.loopUnit() != TimeUnitOption.MS) {
                        props.setProperty(stem + ".loopStart", Double.toString(cfg.loopStart()));
                        props.setProperty(stem + ".loopUnit", cfg.loopUnit().name());
                    }
                }
            }
            try (OutputStream out = Files.newOutputStream(CONFIG_PATH)) {
                props.store(out, "Ascendrix BGM file assignments, start offsets & 2nd-loop start offsets (default unit: MS)");
            }
        } catch (IOException e) {
            System.err.println("[Audio] Failed to save " + CONFIG_PATH + ": " + e.getMessage());
        }
    }

    public synchronized TrackConfig get(BgmTrack track) {
        if (track == null) return TrackConfig.DEFAULT;
        return entries.getOrDefault(track, TrackConfig.DEFAULT);
    }

    public synchronized void setFile(BgmTrack track, Path wavPath) {
        if (track == null) return;
        TrackConfig current = get(track);
        String normalized = (wavPath != null) ? wavPath.toAbsolutePath().normalize().toString() : null;
        set(track, new TrackConfig(
                normalized,
                current.startTime(),
                current.startUnit(),
                current.loopStart(),
                current.loopUnit()
        ));
    }

    public synchronized void setStartTime(BgmTrack track, double startTime, TimeUnitOption startUnit) {
        if (track == null) return;
        TrackConfig current = get(track);
        set(track, new TrackConfig(
                current.filePath(),
                startTime,
                startUnit,
                current.loopStart(),
                current.loopUnit()
        ));
    }

    public synchronized void setLoopPoint(BgmTrack track, double loopStart, TimeUnitOption loopUnit) {
        if (track == null) return;
        TrackConfig current = get(track);
        set(track, new TrackConfig(
                current.filePath(),
                current.startTime(),
                current.startUnit(),
                loopStart,
                loopUnit
        ));
    }

    public synchronized void setTimings(
            BgmTrack track,
            double startTime,
            TimeUnitOption startUnit,
            double loopStart,
            TimeUnitOption loopUnit
    ) {
        if (track == null) return;
        TrackConfig current = get(track);
        set(track, new TrackConfig(current.filePath(), startTime, startUnit, loopStart, loopUnit));
    }

    public synchronized void set(BgmTrack track, TrackConfig config) {
        if (track == null) return;
        if (config == null || config.isDefault()) {
            entries.remove(track);
        } else {
            entries.put(track, config);
        }
        save();
    }
}