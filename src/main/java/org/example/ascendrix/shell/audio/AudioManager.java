package org.example.ascendrix.shell.audio;

import org.example.ascendrix.core.mode.GameMode;
import org.example.ascendrix.core.mode.RollPhase;
import org.example.ascendrix.core.profile.PlayerProfile;
import org.example.ascendrix.shell.nativebridge.Sdl3Native;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.Line;
import javax.sound.sampled.Mixer;
import javax.sound.sampled.SourceDataLine;
import java.io.BufferedInputStream;
import java.io.InputStream;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.invoke.VarHandle;
import java.net.URI;
import java.net.URL;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;

import static java.lang.foreign.MemoryLayout.PathElement.groupElement;
import static java.lang.foreign.ValueLayout.JAVA_INT;

public class AudioManager {

    private static final List<String> SUPPORTED_EXTENSIONS = List.of(".wav", ".aiff");
    private static final Path EXTERNAL_SE_DIR = Paths.get("audio", "se");
    private static final Path EXTERNAL_BGM_DIR = Paths.get("audio", "bgm");
    private static final String CLASSPATH_SE_PREFIX = "/audio/se/";
    private static final String CLASSPATH_BGM_PREFIX = "/audio/bgm/";

    private static final int MAX_ACTIVE_VOICES = 16;
    private static final int FALLBACK_SAMPLE_RATE = 44100;
    private static final long BGM_FADE_OUT_NS = 1_000_000_000L; // 1.0 second

    private static final VarHandle SPEC_FREQ =
            Sdl3Native.SDL_AUDIO_SPEC_LAYOUT.varHandle(groupElement("freq"));

    private final int systemSampleRate;
    private final AudioFormat outputFormat;
    private final int mixChunkFrames;
    private final BgmLoopConfig loopConfig = new BgmLoopConfig();

    private volatile double masterVolume = PlayerProfile.DEFAULT_MASTER_VOLUME;
    private volatile double bgmVolume = PlayerProfile.DEFAULT_BGM_VOLUME;
    private volatile double seVolume = PlayerProfile.DEFAULT_SE_VOLUME;
    private volatile boolean muted = false;

    private final Map<SoundEffect, PcmBuffer> seBuffers = new ConcurrentHashMap<>();
    private final ConcurrentLinkedQueue<ActiveVoice> activeVoices = new ConcurrentLinkedQueue<>();

    private volatile long bgmFadeStartNs = -1L;
    private volatile double bgmFadeMultiplier = 1.0;
    private volatile BgmTrack suppressedTrack = null;
    private volatile BgmStream activeBgm;
    private volatile boolean bgmPaused = false;
    private volatile BgmTrack currentTrack;
    private volatile BgmTrack loadingTrack;
    private final AtomicInteger bgmGeneration = new AtomicInteger(0);

    private volatile boolean running = true;
    private SourceDataLine mixerLine;
    private Thread mixerThread;

    // Section-locked BGM speed state (shell-only; guarded by `this`)
    private GameMode trackedBgmMode;
    private int lastBgmSection = -1;
    private int lastBgmLevel = -1;
    private int latchedBgmSpeedLevel = -1;

    public AudioManager(PlayerProfile profile) {
        this.systemSampleRate = detectSystemSampleRate();
        this.outputFormat = new AudioFormat(
                AudioFormat.Encoding.PCM_SIGNED,
                (float) systemSampleRate,
                16,
                2,
                4,
                (float) systemSampleRate,
                false
        );
        // ~10ms per write chunk regardless of 44.1kHz, 48kHz, 96kHz, or 192kHz
        this.mixChunkFrames = Math.max(256, Math.round(systemSampleRate * 0.010f));

        System.out.println("[Ascendrix] Audio output sample rate: " + systemSampleRate + " Hz");

        ensureModDirectories();
        applyProfile(profile);
        startMixerThread();
        startAsyncPreload();
    }

    public int getSystemSampleRate() {
        return systemSampleRate;
    }

    public BgmLoopConfig getLoopConfig() {
        return loopConfig;
    }

    /* ========================== SYSTEM SAMPLE RATE DETECTION ========================== */

    private static int detectSystemSampleRate() {
        // 1. Query SDL3 default playback device (PipeWire / PulseAudio / WASAPI / CoreAudio)
        try (Arena arena = Arena.ofConfined()) {
            boolean ignored = (boolean) Sdl3Native.SDL_Init.invokeExact(Sdl3Native.SDL_INIT_AUDIO);
            MemorySegment spec = arena.allocate(Sdl3Native.SDL_AUDIO_SPEC_LAYOUT);
            MemorySegment sampleFrames = arena.allocate(JAVA_INT);

            boolean ok = (boolean) Sdl3Native.SDL_GetAudioDeviceFormat.invokeExact(
                    Sdl3Native.SDL_AUDIO_DEVICE_DEFAULT_PLAYBACK,
                    spec,
                    sampleFrames
            );
            if (ok) {
                int freq = (int) SPEC_FREQ.get(spec, 0L);
                if (freq >= 8000 && freq <= 384000) {
                    return freq;
                }
            }
        } catch (Throwable ignored) {
        }

        // 2. Fallback: inspect default javax.sound.sampled mixer formats
        try {
            SourceDataLine defaultLine = AudioSystem.getSourceDataLine(null);
            float lineRate = defaultLine.getFormat().getSampleRate();
            if (lineRate > 0 && lineRate != 44100f) {
                return Math.round(lineRate);
            }

            Mixer mixer = AudioSystem.getMixer(null);
            int[] preferredRates = {192000, 176400, 96000, 88200, 48000, 44100};
            for (Line.Info info : mixer.getSourceLineInfo()) {
                if (info instanceof DataLine.Info dataInfo) {
                    for (AudioFormat fmt : dataInfo.getFormats()) {
                        float r = fmt.getSampleRate();
                        if (r > 0) {
                            return Math.round(r);
                        }
                    }
                    for (int rate : preferredRates) {
                        AudioFormat candidate = new AudioFormat(
                                AudioFormat.Encoding.PCM_SIGNED, rate, 16, 2, 4, rate, false);
                        if (dataInfo.isFormatSupported(candidate)) {
                            return rate;
                        }
                    }
                }
            }
        } catch (Exception ignored) {
        }

        return FALLBACK_SAMPLE_RATE;
    }

    /* ========================== MOD & ASSET LOADING ========================== */

    private void ensureModDirectories() {
        try {
            Files.createDirectories(EXTERNAL_SE_DIR);
            Files.createDirectories(EXTERNAL_BGM_DIR);
        } catch (Exception ignored) {
        }
    }

    private void startAsyncPreload() {
        Thread loader = new Thread(this::preloadSoundEffects, "ascendrix-audio-loader");
        loader.setDaemon(true);
        loader.start();
    }

    public void preloadSoundEffects() {
        for (SoundEffect effect : SoundEffect.values()) {
            String uri = resolveAudioUri(EXTERNAL_SE_DIR, CLASSPATH_SE_PREFIX, effect.getFileStem());
            if (uri != null) {
                try {
                    seBuffers.put(effect, loadPcmBuffer(uri));
                } catch (Exception e) {
                    System.err.println("Failed to load SE [" + effect.getFileStem() + "]: " + e.getMessage());
                }
            }
        }
    }

    public void reloadMods() {
        loopConfig.reload();
        seBuffers.clear();
        startAsyncPreload();
        if (currentTrack != null) {
            BgmTrack trackToRestart = currentTrack;
            currentTrack = null;
            loadingTrack = null;
            playBgm(trackToRestart);
        }
    }

    private String resolveBgmUri(BgmTrack track) {
        Path assigned = loopConfig.get(track).resolveAssignedPath();
        if (assigned != null) {
            return assigned.toUri().toString();
        }
        return resolveAudioUri(EXTERNAL_BGM_DIR, CLASSPATH_BGM_PREFIX, track.getFileStem());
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

    /* ========================== UNIFIED NATIVE-RATE MIXER ========================== */

    private void startMixerThread() {
        mixerThread = new Thread(this::runMixerLoop, "ascendrix-audio-mixer");
        mixerThread.setDaemon(true);
        mixerThread.start();
    }

    private void runMixerLoop() {
        try {
            mixerLine = AudioSystem.getSourceDataLine(outputFormat);
            // ~120ms ring buffer scaled to the user's exact sample rate to prevent underruns during disk reads
            mixerLine.open(outputFormat, mixChunkFrames * 4 * 12);
            mixerLine.start();
        } catch (Exception e) {
            System.err.println("[Audio] Output line unavailable: " + e.getMessage());
            return;
        }

        byte[] outBytes = new byte[mixChunkFrames * 4];
        int[] mixL = new int[mixChunkFrames];
        int[] mixR = new int[mixChunkFrames];

        while (running) {
            Arrays.fill(mixL, 0);
            Arrays.fill(mixR, 0);

            if (!muted) {
                BgmStream bgm = activeBgm;
                if (bgm != null && !bgmPaused) {
                    float bgmGain = (float) clamp(masterVolume * bgmVolume * bgmFadeMultiplier);
                    if (!bgm.mixLoopInto(mixL, mixR, mixChunkFrames, bgmGain)) {
                        synchronized (this) {
                            if (activeBgm == bgm) {
                                activeBgm = null;
                            }
                        }
                    }
                }

                if (!activeVoices.isEmpty()) {
                    activeVoices.removeIf(v -> !v.mixInto(mixL, mixR, mixChunkFrames));
                }
            } else {
                activeVoices.clear();
            }

            int byteIdx = 0;
            for (int i = 0; i < mixChunkFrames; i++) {
                int l = Math.clamp(mixL[i], -32768, 32767);
                int r = Math.clamp(mixR[i], -32768, 32767);
                outBytes[byteIdx++] = (byte) (l & 0xFF);
                outBytes[byteIdx++] = (byte) ((l >>> 8) & 0xFF);
                outBytes[byteIdx++] = (byte) (r & 0xFF);
                outBytes[byteIdx++] = (byte) ((r >>> 8) & 0xFF);
            }

            try {
                mixerLine.write(outBytes, 0, outBytes.length);
            } catch (Exception ignored) {
                break;
            }
        }
    }

    /* ========================== SOUND EFFECTS (SE) ========================== */

    public void playSe(SoundEffect effect) {
        playSe(effect, 1.0, 1.0);
    }

    public void playSe(SoundEffect effect, double volumeScale, double pitchRate) {
        if (effect == null || muted) return;

        double effectiveVolume = clamp(masterVolume * seVolume * volumeScale);
        if (effectiveVolume <= 0.001) return;

        PcmBuffer buffer = seBuffers.get(effect);
        if (buffer == null) return;

        while (activeVoices.size() >= MAX_ACTIVE_VOICES) {
            activeVoices.poll();
        }
        double clampedRate = Math.clamp(pitchRate, 0.5, 2.0);
        double step = (buffer.sampleRate / systemSampleRate) * clampedRate;
        activeVoices.offer(new ActiveVoice(buffer.samples, (float) effectiveVolume, step));
    }

    public void playCombo(int comboCount) {
        if (comboCount <= 0) return;
        for (int step = Math.min(comboCount, 20); step >= 1; step--) {
            SoundEffect effect = SoundEffect.forCombo(step);
            if (effect != null && seBuffers.containsKey(effect)) {
                playSe(effect);
                return;
            }
        }
    }

    /* ========================== BACKGROUND MUSIC (BGM) ========================== */

    private int latchBgmSpeedLevel(GameMode mode, int level, int speedLevel) {
        if (mode != GameMode.MASTER) {
            trackedBgmMode = mode;
            lastBgmSection = -1;
            lastBgmLevel = -1;
            latchedBgmSpeedLevel = speedLevel;
            return speedLevel;
        }

        int currentSection = Math.max(0, level) / 100;
        // Re-latch on mode entry, crossing into a new 100-level section,
        // or moving backwards (retry / restart / debug jump)
        if (mode != trackedBgmMode
                || currentSection != lastBgmSection
                || level < lastBgmLevel) {
            trackedBgmMode = mode;
            lastBgmSection = currentSection;
            latchedBgmSpeedLevel = speedLevel;
        }
        lastBgmLevel = level;
        return latchedBgmSpeedLevel;
    }

    private void resetBgmSectionTracking() {
        trackedBgmMode = null;
        lastBgmSection = -1;
        lastBgmLevel = -1;
        latchedBgmSpeedLevel = -1;
    }

    public void playModeBgm(GameMode mode) {
        synchronized (this) {
            suppressedTrack = null;
            bgmFadeStartNs = -1L;
            bgmFadeMultiplier = 1.0;
            resetBgmSectionTracking();
        }
        updateModeBgm(mode, 0, 0, 1, false, RollPhase.NORMAL);
    }

    public void updateModeBgm(GameMode mode,
                              int level,
                              int speedLevel,
                              boolean rollActive,
                              RollPhase rollPhase) {
        updateModeBgm(mode, level, 0, speedLevel, rollActive, rollPhase);
    }

    public void updateModeBgm(GameMode mode,
                              int level,
                              int lines,
                              int speedLevel,
                              boolean rollActive,
                              RollPhase rollPhase) {
        long nowNs = System.nanoTime();
        BgmTrack trackToPlay = null;

        synchronized (this) {
            int bgmSpeedLevel = latchBgmSpeedLevel(mode, level, speedLevel);
            BgmTrack target = BgmTrack.resolve(mode, level, bgmSpeedLevel, rollActive, rollPhase);
            boolean shouldFade = BgmTrack.shouldFadeOutBeforeTransition(
                    mode, level, lines, bgmSpeedLevel, speedLevel, rollActive, rollPhase
            );

            if (shouldFade) {
                if (suppressedTrack != target) {
                    suppressedTrack = target;
                    if (activeBgm != null || loadingTrack != null) {
                        if (currentTrack != target && loadingTrack != target) {
                            // Wrong track was active (e.g., debug jump straight into x70..x99)
                            stopBgmPlayback(false);
                        } else {
                            bgmFadeStartNs = nowNs;
                        }
                    } else {
                        bgmFadeStartNs = -1L;
                        bgmFadeMultiplier = 0.0;
                    }
                }
                updateBgmFadeOut(nowNs);
                return;
            }

            // Outside any fade-out window: restore full volume and allow playback
            if (suppressedTrack != null || bgmFadeStartNs >= 0L || bgmFadeMultiplier < 1.0) {
                suppressedTrack = null;
                bgmFadeStartNs = -1L;
                bgmFadeMultiplier = 1.0;
            }
            if (target != currentTrack && target != loadingTrack) {
                trackToPlay = target;
            }
        }

        if (trackToPlay != null) {
            playBgm(trackToPlay);
        }
    }

    private void updateBgmFadeOut(long nowNs) {
        if (bgmFadeStartNs < 0L) return;

        long elapsed = nowNs - bgmFadeStartNs;
        if (elapsed >= BGM_FADE_OUT_NS) {
            bgmFadeMultiplier = 0.0;
            if (activeBgm != null || loadingTrack != null) {
                stopBgmPlayback(false); // keeps multiplier at 0.0 and preserves latched speed
            } else {
                bgmFadeStartNs = -1L;
            }
        } else {
            bgmFadeMultiplier = Math.clamp(1.0 - ((double) elapsed / BGM_FADE_OUT_NS), 0.0, 1.0);
        }
    }

    public void playBgm(BgmTrack track) {
        if (track == null) {
            stopBgm();
            return;
        }

        final int gen;
        synchronized (this) {
            if (track == BgmTrack.MENU) {
                resetBgmSectionTracking();
            }
            if (track == currentTrack || track == loadingTrack) {
                suppressedTrack = null;
                bgmFadeStartNs = -1L;
                bgmFadeMultiplier = 1.0;
                return;
            }
            suppressedTrack = null;
            stopBgmPlayback(true);
            loadingTrack = track;
            gen = bgmGeneration.get();
        }

        String uri = resolveBgmUri(track);
        if (uri == null) {
            synchronized (this) {
                if (gen == bgmGeneration.get()) {
                    currentTrack = track;
                    loadingTrack = null;
                }
            }
            return;
        }

        final boolean shouldLoop = track.isLooping();

        Thread bgmLoader = new Thread(() -> {
            try {
                PcmBuffer buffer = loadPcmBuffer(uri);
                double step = buffer.sampleRate / systemSampleRate;
                int fadeInSamples = Math.max(1, Math.round(systemSampleRate * 0.020f));
                int totalFrames = Math.max(1, buffer.samples.length / 2);
                int loopStartFrame = shouldLoop
                        ? loopConfig.get(track).toFrame(buffer.sampleRate, totalFrames)
                        : 0;

                BgmStream stream = new BgmStream(
                        buffer.samples,
                        step,
                        fadeInSamples,
                        loopStartFrame,
                        shouldLoop
                );

                synchronized (this) {
                    if (gen == bgmGeneration.get()) {
                        activeBgm = stream;
                        currentTrack = track;
                        loadingTrack = null;
                    }
                }
            } catch (Exception e) {
                System.err.println("Failed to load BGM [" + track.getFileStem() + "]: " + e.getMessage());
                synchronized (this) {
                    if (gen == bgmGeneration.get()) {
                        currentTrack = track;
                        loadingTrack = null;
                    }
                }
            }
        }, "ascendrix-bgm-loader");
        bgmLoader.setDaemon(true);
        bgmLoader.start();
    }

    public void pauseBgm() {
        bgmPaused = true;
    }

    public void resumeBgm() {
        bgmPaused = false;
    }

    public synchronized void stopBgm() {
        suppressedTrack = null;
        resetBgmSectionTracking();
        stopBgmPlayback(true);
    }

    private synchronized void stopBgmPlayback(boolean resetFadeToFull) {
        bgmGeneration.incrementAndGet();
        activeBgm = null;
        bgmPaused = false;
        currentTrack = null;
        loadingTrack = null;
        bgmFadeStartNs = -1L;
        bgmFadeMultiplier = resetFadeToFull ? 1.0 : 0.0;
    }

    public void shutdown() {
        running = false;
        activeVoices.clear();
        stopBgm();
        if (mixerLine != null) {
            try {
                mixerLine.stop();
                mixerLine.close();
            } catch (Exception ignored) {
            }
            mixerLine = null;
        }
    }

    /* ========================== VOLUME & MUTE CONTROLS ========================== */

    public void applyProfile(PlayerProfile profile) {
        if (profile == null) return;
        this.masterVolume = clamp(profile.getMasterVolume());
        this.bgmVolume = clamp(profile.getBgmVolume());
        this.seVolume = clamp(profile.getSeVolume());
        this.muted = profile.isMuted();
    }

    public double getMasterVolume() { return masterVolume; }
    public void setMasterVolume(double masterVolume) { this.masterVolume = clamp(masterVolume); }

    public double getBgmVolume() { return bgmVolume; }
    public void setBgmVolume(double bgmVolume) { this.bgmVolume = clamp(bgmVolume); }

    public double getSeVolume() { return seVolume; }
    public void setSeVolume(double seVolume) { this.seVolume = clamp(seVolume); }

    public boolean isMuted() { return muted; }
    public void setMuted(boolean muted) { this.muted = muted; }

    public void toggleMute() { setMuted(!muted); }

    private static double clamp(double v) {
        return Math.clamp(v, 0.0, 1.0);
    }

    /* ========================== NATIVE-RATE PCM DECODING & VOICES ========================== */

    private record PcmBuffer(double sampleRate, short[] samples) {}

    private static PcmBuffer loadPcmBuffer(String uri) throws Exception {
        URL url = URI.create(uri).toURL();
        try (InputStream raw = new BufferedInputStream(url.openStream(), 65536);
             AudioInputStream sourceStream = AudioSystem.getAudioInputStream(raw)) {

            AudioFormat srcFmt = sourceStream.getFormat();
            float srcRate = srcFmt.getSampleRate() > 0 ? srcFmt.getSampleRate() : FALLBACK_SAMPLE_RATE;
            int channels = Math.max(1, srcFmt.getChannels());
            int bits = srcFmt.getSampleSizeInBits();
            boolean bigEndian = srcFmt.isBigEndian();
            AudioFormat.Encoding enc = srcFmt.getEncoding();

            // Fast path for standard 16-bit little-endian signed PCM (avoids readAllBytes() reallocation spikes)
            if (enc == AudioFormat.Encoding.PCM_SIGNED && bits == 16 && !bigEndian && (channels == 1 || channels == 2)) {
                byte[] bytes = readAllExact(sourceStream);
                int srcSamples = bytes.length / 2;
                if (channels == 2) {
                    short[] stereo = new short[srcSamples];
                    ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(stereo);
                    return new PcmBuffer(srcRate, stereo);
                } else {
                    short[] stereo = new short[srcSamples * 2];
                    ByteBuffer bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
                    for (int i = 0; i < srcSamples; i++) {
                        short s = bb.getShort();
                        stereo[i * 2] = s;
                        stereo[i * 2 + 1] = s;
                    }
                    return new PcmBuffer(srcRate, stereo);
                }
            }

            // Keep the asset's original sample rate; normalize to 16-bit signed stereo PCM
            AudioFormat pcmFmt = new AudioFormat(
                    AudioFormat.Encoding.PCM_SIGNED,
                    srcRate,
                    16,
                    2,
                    4,
                    srcRate,
                    false
            );

            try (AudioInputStream pcmStream = AudioSystem.getAudioInputStream(pcmFmt, sourceStream)) {
                byte[] bytes = readAllExact(pcmStream);
                short[] samples = new short[bytes.length / 2];
                ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(samples);
                return new PcmBuffer(srcRate, samples);
            }
        }
    }

    private static byte[] readAllExact(AudioInputStream stream) throws Exception {
        long frameLen = stream.getFrameLength();
        int frameSize = stream.getFormat().getFrameSize();
        if (frameLen > 0 && frameSize > 0 && frameLen * frameSize <= Integer.MAX_VALUE) {
            byte[] buf = new byte[(int) (frameLen * frameSize)];
            int offset = 0;
            while (offset < buf.length) {
                int read = stream.read(buf, offset, buf.length - offset);
                if (read < 0) break;
                offset += read;
            }
            return (offset == buf.length) ? buf : Arrays.copyOf(buf, offset);
        }
        return stream.readAllBytes();
    }

    private static final class ActiveVoice {
        private final short[] samples; // interleaved stereo (L, R)
        private final int totalFrames;
        private final float gain;
        private final double step;
        private double framePos = 0.0;

        ActiveVoice(short[] samples, float gain, double step) {
            this.samples = samples;
            this.totalFrames = samples.length / 2;
            this.gain = gain;
            this.step = step;
        }

        boolean mixInto(int[] mixL, int[] mixR, int chunkFrames) {
            for (int i = 0; i < chunkFrames; i++) {
                int idx0 = (int) framePos;
                if (idx0 >= totalFrames) {
                    return false;
                }
                int idx1 = Math.min(idx0 + 1, totalFrames - 1);
                float frac = (float) (framePos - idx0);

                int base0 = idx0 * 2;
                int base1 = idx1 * 2;
                float l = samples[base0] + (samples[base1] - samples[base0]) * frac;
                float r = samples[base0 + 1] + (samples[base1 + 1] - samples[base0 + 1]) * frac;

                mixL[i] += (int) (l * gain);
                mixR[i] += (int) (r * gain);
                framePos += step;
            }
            return (int) framePos < totalFrames;
        }
    }

    private static final class BgmStream {
        private final short[] samples;
        private final int totalFrames;
        private final int loopStartFrame;
        private final int loopLengthFrames;
        private final double step;
        private final int fadeInSamples;
        private final boolean loop;
        private double framePos = 0.0;
        private int playedSamples = 0;

        BgmStream(short[] samples, double step, int fadeInSamples, int loopStartFrame, boolean loop) {
            this.samples = samples;
            this.totalFrames = Math.max(1, samples.length / 2);
            this.loop = loop;
            this.loopStartFrame = Math.clamp(loopStartFrame, 0, this.totalFrames - 1);
            this.loopLengthFrames = Math.max(1, this.totalFrames - this.loopStartFrame);
            this.step = step;
            this.fadeInSamples = Math.max(1, fadeInSamples);
        }

        /** Returns false once a non-looping track finishes playing. */
        boolean mixLoopInto(int[] mixL, int[] mixR, int chunkFrames, float gain) {
            for (int i = 0; i < chunkFrames; i++) {
                int idx0 = (int) framePos;
                if (idx0 >= totalFrames) {
                    if (!loop) {
                        return false;
                    }
                    framePos = wrapLoopPosition(framePos);
                    idx0 = (int) framePos;
                }
                int idx1;
                if (idx0 + 1 < totalFrames) {
                    idx1 = idx0 + 1;
                } else {
                    idx1 = loop ? loopStartFrame : (totalFrames - 1);
                }
                float frac = (float) (framePos - idx0);

                int base0 = idx0 * 2;
                int base1 = idx1 * 2;
                float l = samples[base0] + (samples[base1] - samples[base0]) * frac;
                float r = samples[base0 + 1] + (samples[base1 + 1] - samples[base0 + 1]) * frac;

                float envGain = gain;
                if (playedSamples < fadeInSamples) {
                    envGain *= (float) playedSamples / fadeInSamples;
                    playedSamples++;
                }

                if (envGain > 0.0005f) {
                    mixL[i] += (int) (l * envGain);
                    mixR[i] += (int) (r * envGain);
                }
                framePos += step;
                if (framePos >= totalFrames) {
                    if (!loop) {
                        return false;
                    }
                    framePos = wrapLoopPosition(framePos);
                }
            }
            return true;
        }

        private double wrapLoopPosition(double pos) {
            double overflow = (pos - totalFrames) % loopLengthFrames;
            return loopStartFrame + overflow;
        }

    }
}