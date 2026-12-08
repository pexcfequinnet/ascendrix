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

    public record TrackConfig(String filePath, double loopStart, TimeUnitOption unit) {
        public static final TrackConfig DEFAULT = new TrackConfig(null, 0.0, TimeUnitOption.MS);

        public TrackConfig {
            if (filePath != null && filePath.isBlank()) {
                filePath = null;
            }
            if (Double.isNaN(loopStart) || Double.isInfinite(loopStart) || loopStart < 0.0) {
                loopStart = 0.0;
            }
            if (unit == null) {
                unit = TimeUnitOption.MS;
            }
        }

        public boolean isDefault() {
            return filePath == null && loopStart <= 0.0 && unit == TimeUnitOption.MS;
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

        public int toFrame(double sampleRate, int totalFrames) {
            if (totalFrames <= 1 || loopStart <= 0.0) return 0;
            double rate = sampleRate > 0 ? sampleRate : 44100.0;
            long rawFrame = switch (unit) {
                case MS -> Math.round((loopStart / 1000.0) * rate);
                case SECONDS -> Math.round(loopStart * rate);
                case FRAMES -> Math.round(loopStart);
            };
            return (int) Math.clamp(rawFrame, 0L, (long) totalFrames - 1L);
        }

        public double convertTo(TimeUnitOption targetUnit, double sampleRate) {
            if (targetUnit == null || targetUnit == unit) return loopStart;
            double rate = sampleRate > 0 ? sampleRate : 44100.0;
            double ms = switch (unit) {
                case MS -> loopStart;
                case SECONDS -> loopStart * 1000.0;
                case FRAMES -> (loopStart / rate) * 1000.0;
            };
            return switch (targetUnit) {
                case MS -> ms;
                case SECONDS -> ms / 1000.0;
                case FRAMES -> Math.round((ms / 1000.0) * rate);
            };
        }

        public String formatLoopDisplay() {
            if (loopStart <= 0.0) {
                return "0 " + unit.getLabel() + " (Start)";
            }
            if (unit == TimeUnitOption.FRAMES) {
                return Math.round(loopStart) + " frames";
            }
            return String.format(Locale.ROOT, "%.2f %s", loopStart, unit.getLabel());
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
            String rawVal = props.getProperty(stem + ".loopStart");
            String rawUnit = props.getProperty(stem + ".unit");

            double val = 0.0;
            if (rawVal != null) {
                try {
                    val = Double.parseDouble(rawVal.trim());
                } catch (NumberFormatException ignored) {
                }
            }
            TimeUnitOption unit = TimeUnitOption.fromString(rawUnit);
            TrackConfig cfg = new TrackConfig(rawFile, val, unit);
            if (!cfg.isDefault()) {
                entries.put(track, cfg);
            }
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
                    if (cfg.loopStart() > 0.0 || cfg.unit() != TimeUnitOption.MS) {
                        props.setProperty(stem + ".loopStart", Double.toString(cfg.loopStart()));
                        props.setProperty(stem + ".unit", cfg.unit().name());
                    }
                }
            }
            try (OutputStream out = Files.newOutputStream(CONFIG_PATH)) {
                props.store(out, "Ascendrix BGM file assignments & 2nd-loop start offsets (default unit: MS)");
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
        set(track, new TrackConfig(normalized, current.loopStart(), current.unit()));
    }

    public synchronized void setLoopPoint(BgmTrack track, double loopStart, TimeUnitOption unit) {
        if (track == null) return;
        TrackConfig current = get(track);
        set(track, new TrackConfig(current.filePath(), loopStart, unit));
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