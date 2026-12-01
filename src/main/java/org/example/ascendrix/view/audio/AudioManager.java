package org.example.ascendrix.view.audio;

import org.example.ascendrix.model.mode.GameMode;
import org.example.ascendrix.model.mode.shared.RollPhase;
import org.example.ascendrix.model.progression.PlayerProfile;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.FloatControl;
import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.net.URI;
import java.net.URL;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public class AudioManager {

    private static final List<String> SUPPORTED_EXTENSIONS = List.of(".wav", ".aiff");
    private static final Path EXTERNAL_SE_DIR = Paths.get("audio", "se");
    private static final Path EXTERNAL_BGM_DIR = Paths.get("audio", "bgm");
    private static final String CLASSPATH_SE_PREFIX = "/audio/se/";
    private static final String CLASSPATH_BGM_PREFIX = "/audio/bgm/";

    private static final int SE_VOICES_PER_CLIP = System.getProperty("os.name", "")
            .toLowerCase(java.util.Locale.ROOT).contains("win") ? 4 : 2;
    private static final AudioFormat TARGET_FORMAT = new AudioFormat(
            AudioFormat.Encoding.PCM_SIGNED,
            44100f,
            16,
            2,
            4,
            44100f,
            false
    );

    private double masterVolume = PlayerProfile.DEFAULT_MASTER_VOLUME;
    private double bgmVolume = PlayerProfile.DEFAULT_BGM_VOLUME;
    private double seVolume = PlayerProfile.DEFAULT_SE_VOLUME;

    private final Map<SoundEffect, PcmBuffer> seBuffers = new EnumMap<>(SoundEffect.class);
    private final Map<SoundEffect, ClipPool> sePools = new EnumMap<>(SoundEffect.class);

    private Clip bgmClip;
    private long bgmPausePositionUs = 0L;
    private boolean bgmPaused = false;
    private BgmTrack currentTrack;

    private boolean muted = false;

    public AudioManager(PlayerProfile profile) {
        ensureModDirectories();
        applyProfile(profile);
        startAsyncPreload();
    }
    private void startAsyncPreload() {
        Thread loader = new Thread(this::preloadSoundEffects, "ascendrix-audio-loader");
        loader.setDaemon(true);
        loader.start();
    }


    /* ========================== MOD & ASSET LOADING ========================== */

    private void ensureModDirectories() {
        try {
            Files.createDirectories(EXTERNAL_SE_DIR);
            Files.createDirectories(EXTERNAL_BGM_DIR);
        } catch (Exception ignored) {
            // Read-only working directory; classpath audio still works
        }
    }

    public void preloadSoundEffects() {
        disposeSePools();
        seBuffers.clear();

        for (SoundEffect effect : SoundEffect.values()) {
            String uri = resolveAudioUri(EXTERNAL_SE_DIR, CLASSPATH_SE_PREFIX, effect.getFileStem());
            if (uri != null) {
                try {
                    PcmBuffer buffer = loadPcmBuffer(uri);
                    seBuffers.put(effect, buffer);
                    sePools.put(effect, new ClipPool(buffer, SE_VOICES_PER_CLIP));
                } catch (Exception e) {
                    System.err.println("Failed to load SE [" + effect.getFileStem() + "]: " + e.getMessage());
                }
            }
        }
    }

    public void reloadMods() {
        startAsyncPreload();
        if (currentTrack != null) {
            BgmTrack trackToRestart = currentTrack;
            currentTrack = null;
            playBgm(trackToRestart);
        }
    }

    private String resolveAudioUri(Path externalDir, String classpathPrefix, String fileStem) {
        for (String ext : SUPPORTED_EXTENSIONS) {
            Path candidate = externalDir.resolve(fileStem + ext);
            if (Files.isRegularFile(candidate)) {
                return candidate.toUri().toString();
            }
        }

        for (String ext : SUPPORTED_EXTENSIONS) {
            URL resource = getClass().getResource(classpathPrefix + fileStem + ext);
            if (resource != null) {
                return resource.toExternalForm();
            }
        }

        return null;
    }

    /* ========================== SOUND EFFECTS (SE) ========================== */

    public void playSe(SoundEffect effect) {
        playSe(effect, 1.0, 1.0);
    }

    public void playSe(SoundEffect effect, double volumeScale, double pitchRate) {
        if (effect == null || muted) return;

        double effectiveVolume = clamp(masterVolume * seVolume * volumeScale);
        if (effectiveVolume <= 0.0) return;

        double clampedRate = Math.clamp(pitchRate, 0.5, 2.0);
        if (Math.abs(clampedRate - 1.0) < 0.01) {
            ClipPool pool = sePools.get(effect);
            if (pool != null) {
                pool.play(effectiveVolume);
            }
            return;
        }

        // Pitch-shifted one-shot playback
        PcmBuffer base = seBuffers.get(effect);
        if (base == null) return;
        try {
            PcmBuffer pitched = resamplePcm(base, clampedRate);
            Clip clip = AudioSystem.getClip();
            clip.open(pitched.format, pitched.data, 0, pitched.data.length);
            applyGain(clip, effectiveVolume);
            clip.addLineListener(event -> {
                if (event.getType() == javax.sound.sampled.LineEvent.Type.STOP) {
                    clip.close();
                }
            });
            clip.start();
        } catch (Exception ignored) {
        }
    }

    public void playCombo(int comboCount) {
        if (comboCount <= 0) return;
        for (int step = Math.min(comboCount, 20); step >= 1; step--) {
            SoundEffect effect = SoundEffect.forCombo(step);
            if (effect != null && sePools.containsKey(effect)) {
                playSe(effect);
                return;
            }
        }
    }

    /* ========================== BACKGROUND MUSIC (BGM) ========================== */

    public void playModeBgm(GameMode mode) {
        updateModeBgm(mode, 0, 1, false, RollPhase.NORMAL);
    }

    public void updateModeBgm(GameMode mode, int level, int speedLevel, boolean rollActive, RollPhase rollPhase) {
        playBgm(BgmTrack.resolve(mode, level, speedLevel, rollActive, rollPhase));
    }

    public void playBgm(BgmTrack requestedTrack) {
        if (requestedTrack == null) return;

        if (requestedTrack == currentTrack) {
            if (bgmClip != null && !bgmClip.isRunning() && !bgmPaused) {
                bgmClip.loop(Clip.LOOP_CONTINUOUSLY);
            }
            return;
        }

        stopBgm();
        currentTrack = requestedTrack;

        String uri = resolveAudioUri(EXTERNAL_BGM_DIR, CLASSPATH_BGM_PREFIX, requestedTrack.getFileStem());
        if (uri == null) {
            return;
        }

        try {
            PcmBuffer buffer = loadPcmBuffer(uri);
            bgmClip = AudioSystem.getClip();
            bgmClip.open(buffer.format, buffer.data, 0, buffer.data.length);
            applyBgmVolume();
            bgmPaused = false;
            bgmPausePositionUs = 0L;
            bgmClip.loop(Clip.LOOP_CONTINUOUSLY);
        } catch (Exception e) {
            System.err.println("Failed to play BGM [" + requestedTrack.getFileStem() + "]: " + e.getMessage());
            bgmClip = null;
        }
    }

    public void pauseBgm() {
        if (bgmClip != null && bgmClip.isRunning()) {
            bgmPausePositionUs = bgmClip.getMicrosecondPosition();
            bgmPaused = true;
            bgmClip.stop();
        }
    }

    public void resumeBgm() {
        if (bgmClip != null && bgmPaused) {
            bgmPaused = false;
            bgmClip.setMicrosecondPosition(bgmPausePositionUs);
            applyBgmVolume();
            bgmClip.loop(Clip.LOOP_CONTINUOUSLY);
        }
    }

    public void stopBgm() {
        if (bgmClip != null) {
            bgmClip.stop();
            bgmClip.close();
            bgmClip = null;
        }
        bgmPaused = false;
        bgmPausePositionUs = 0L;
        currentTrack = null;
    }

    public void shutdown() {
        stopBgm();
        disposeSePools();
    }

    /* ========================== VOLUME & MUTE CONTROLS ========================== */

    public void applyProfile(PlayerProfile profile) {
        if (profile == null) return;
        this.masterVolume = clamp(profile.getMasterVolume());
        this.bgmVolume = clamp(profile.getBgmVolume());
        this.seVolume = clamp(profile.getSeVolume());
        this.muted = profile.isMuted();
        applyBgmVolume();
    }

    public double getMasterVolume() { return masterVolume; }
    public void setMasterVolume(double masterVolume) {
        this.masterVolume = clamp(masterVolume);
        applyBgmVolume();
    }

    public double getBgmVolume() { return bgmVolume; }
    public void setBgmVolume(double bgmVolume) {
        this.bgmVolume = clamp(bgmVolume);
        applyBgmVolume();
    }

    public double getSeVolume() { return seVolume; }
    public void setSeVolume(double seVolume) {
        this.seVolume = clamp(seVolume);
    }

    public boolean isMuted() { return muted; }
    public void setMuted(boolean muted) {
        this.muted = muted;
        applyBgmVolume();
    }

    public void toggleMute() {
        setMuted(!muted);
    }

    private void applyBgmVolume() {
        if (bgmClip != null && bgmClip.isOpen()) {
            double effective = muted ? 0.0 : clamp(masterVolume * bgmVolume);
            applyGain(bgmClip, effective);
        }
    }

    private static void applyGain(Clip clip, double linearVolume) {
        if (clip == null || !clip.isOpen()) return;
        if (clip.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
            FloatControl gain = (FloatControl) clip.getControl(FloatControl.Type.MASTER_GAIN);
            if (linearVolume <= 0.0001) {
                gain.setValue(gain.getMinimum());
            } else {
                float dB = (float) (20.0 * Math.log10(linearVolume));
                dB = Math.max(gain.getMinimum(), Math.min(gain.getMaximum(), dB));
                gain.setValue(dB);
            }
        }
    }

    private void disposeSePools() {
        for (ClipPool pool : sePools.values()) {
            pool.close();
        }
        sePools.clear();
    }

    private static double clamp(double v) {
        return Math.clamp(v, 0.0, 1.0);
    }

    /* ========================== PCM DECODING & POOLING ========================== */

    private record PcmBuffer(AudioFormat format, byte[] data) {}

    private static PcmBuffer loadPcmBuffer(String uri) throws Exception {
        URL url = URI.create(uri).toURL();
        try (InputStream raw = new BufferedInputStream(url.openStream());
             AudioInputStream sourceStream = AudioSystem.getAudioInputStream(raw);
             AudioInputStream pcmStream = AudioSystem.getAudioInputStream(TARGET_FORMAT, sourceStream)) {
            byte[] bytes = pcmStream.readAllBytes();
            return new PcmBuffer(TARGET_FORMAT, bytes);
        }
    }

    private static PcmBuffer resamplePcm(PcmBuffer src, double pitchRate) {
        int frameSize = src.format.getFrameSize(); // 4 bytes (stereo 16-bit)
        int srcFrames = src.data.length / frameSize;
        int dstFrames = Math.max(1, (int) (srcFrames / pitchRate));

        ByteBuffer in = ByteBuffer.wrap(src.data).order(ByteOrder.LITTLE_ENDIAN);
        byte[] outBytes = new byte[dstFrames * frameSize];
        ByteBuffer out = ByteBuffer.wrap(outBytes).order(ByteOrder.LITTLE_ENDIAN);

        for (int i = 0; i < dstFrames; i++) {
            double srcPos = i * pitchRate;
            int idx0 = Math.min((int) srcPos, srcFrames - 1);
            int idx1 = Math.min(idx0 + 1, srcFrames - 1);
            double frac = srcPos - idx0;

            short l0 = in.getShort(idx0 * frameSize);
            short r0 = in.getShort(idx0 * frameSize + 2);
            short l1 = in.getShort(idx1 * frameSize);
            short r1 = in.getShort(idx1 * frameSize + 2);

            short l = (short) (l0 + (l1 - l0) * frac);
            short r = (short) (r0 + (r1 - r0) * frac);
            out.putShort(l);
            out.putShort(r);
        }
        return new PcmBuffer(src.format, outBytes);
    }

    private static final class ClipPool {
        private final Clip[] voices;
        private int cursor = 0;

        ClipPool(PcmBuffer buffer, int voiceCount) throws Exception {
            this.voices = new Clip[voiceCount];
            for (int i = 0; i < voiceCount; i++) {
                Clip clip = AudioSystem.getClip();
                clip.open(buffer.format, buffer.data, 0, buffer.data.length);
                voices[i] = clip;
            }
        }

        void play(double volume) {
            Clip clip = voices[cursor];
            cursor = (cursor + 1) % voices.length;
            if (clip == null || !clip.isOpen()) return;
            clip.stop();
            clip.setFramePosition(0);
            applyGain(clip, volume);
            clip.start();
        }

        void close() {
            for (Clip clip : voices) {
                if (clip != null) {
                    clip.stop();
                    clip.close();
                }
            }
        }
    }
}