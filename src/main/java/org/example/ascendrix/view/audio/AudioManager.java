package org.example.ascendrix.view.audio;

import org.example.ascendrix.model.mode.GameMode;
import org.example.ascendrix.model.mode.shared.RollPhase;
import org.example.ascendrix.model.progression.PlayerProfile;
import org.example.ascendrix.nativebridge.Sdl3Native;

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
    private static final int FALLBACK_SAMPLE_RATE = 48000;

    private static final VarHandle SPEC_FREQ =
            Sdl3Native.SDL_AUDIO_SPEC_LAYOUT.varHandle(groupElement("freq"));

    private final int systemSampleRate;
    private final AudioFormat outputFormat;
    private final int mixChunkFrames;

    private volatile double masterVolume = PlayerProfile.DEFAULT_MASTER_VOLUME;
    private volatile double bgmVolume = PlayerProfile.DEFAULT_BGM_VOLUME;
    private volatile double seVolume = PlayerProfile.DEFAULT_SE_VOLUME;
    private volatile boolean muted = false;

    private final Map<SoundEffect, PcmBuffer> seBuffers = new ConcurrentHashMap<>();
    private final ConcurrentLinkedQueue<ActiveVoice> activeVoices = new ConcurrentLinkedQueue<>();

    private volatile BgmStream activeBgm;
    private volatile boolean bgmPaused = false;
    private volatile BgmTrack currentTrack;
    private volatile BgmTrack loadingTrack;
    private final AtomicInteger bgmGeneration = new AtomicInteger(0);

    private volatile boolean running = true;
    private SourceDataLine mixerLine;
    private Thread mixerThread;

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
        seBuffers.clear();
        startAsyncPreload();
        if (currentTrack != null) {
            BgmTrack trackToRestart = currentTrack;
            currentTrack = null;
            loadingTrack = null;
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
                    float bgmGain = (float) clamp(masterVolume * bgmVolume);
                    if (bgmGain > 0.0005f) {
                        bgm.mixLoopInto(mixL, mixR, mixChunkFrames, bgmGain);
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

    public void playModeBgm(GameMode mode) {
        updateModeBgm(mode, 0, 1, false, RollPhase.NORMAL);
    }

    public void updateModeBgm(GameMode mode, int level, int speedLevel, boolean rollActive, RollPhase rollPhase) {
        playBgm(BgmTrack.resolve(mode, level, speedLevel, rollActive, rollPhase));
    }

    public synchronized void playBgm(BgmTrack requestedTrack) {
        if (requestedTrack == null) return;

        // Already playing or already loading this exact track — do NOT spawn duplicate loader threads
        if (requestedTrack == currentTrack && (activeBgm != null || loadingTrack == requestedTrack)) {
            bgmPaused = false;
            return;
        }

        currentTrack = requestedTrack;
        loadingTrack = requestedTrack;
        bgmPaused = false;
        activeBgm = null;
        int gen = bgmGeneration.incrementAndGet();

        String uri = resolveAudioUri(EXTERNAL_BGM_DIR, CLASSPATH_BGM_PREFIX, requestedTrack.getFileStem());
        if (uri == null) {
            loadingTrack = null;
            return;
        }

        int fadeInSamples = Math.max(1, Math.round(systemSampleRate * 0.020f)); // 20ms click-free fade-in

        Thread bgmLoader = new Thread(() -> {
            try {
                PcmBuffer buffer = loadPcmBuffer(uri);
                synchronized (AudioManager.this) {
                    if (bgmGeneration.get() == gen && currentTrack == requestedTrack && running) {
                        double step = buffer.sampleRate / systemSampleRate;
                        activeBgm = new BgmStream(buffer.samples, step, fadeInSamples);
                        loadingTrack = null;
                    }
                }
            } catch (Exception e) {
                synchronized (AudioManager.this) {
                    if (bgmGeneration.get() == gen) {
                        loadingTrack = null;
                    }
                }
                System.err.println("Failed to play BGM [" + requestedTrack.getFileStem() + "]: " + e.getMessage());
            }
        }, "ascendrix-bgm-loader-" + gen);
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
        bgmGeneration.incrementAndGet();
        activeBgm = null;
        bgmPaused = false;
        currentTrack = null;
        loadingTrack = null;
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
        private final double step;
        private final int fadeInSamples;
        private double framePos = 0.0;
        private int playedSamples = 0;

        BgmStream(short[] samples, double step, int fadeInSamples) {
            this.samples = samples;
            this.totalFrames = Math.max(1, samples.length / 2);
            this.step = step;
            this.fadeInSamples = Math.max(1, fadeInSamples);
        }

        void mixLoopInto(int[] mixL, int[] mixR, int chunkFrames, float gain) {
            for (int i = 0; i < chunkFrames; i++) {
                int idx0 = (int) framePos;
                if (idx0 >= totalFrames) {
                    framePos %= totalFrames;
                    idx0 = (int) framePos;
                }
                int idx1 = (idx0 + 1) % totalFrames;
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

                mixL[i] += (int) (l * envGain);
                mixR[i] += (int) (r * envGain);
                framePos += step;
                if (framePos >= totalFrames) {
                    framePos %= totalFrames;
                }
            }
        }
    }
}