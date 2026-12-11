package org.example.ascendrix.shell.audio;

import org.example.ascendrix.shell.audio.BgmLoopConfig.TimeUnitOption;
import org.example.ascendrix.shell.audio.BgmLoopConfig.TrackConfig;

import javax.sound.sampled.AudioFileFormat;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.LineEvent;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.RowFilter;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingUtilities;
import javax.swing.TransferHandler;
import javax.swing.UIManager;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.TableRowSorter;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.datatransfer.DataFlavor;
import java.io.File;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class AudioTrackAssigner extends JFrame {

    private static final Path FALLBACK_BGM_DIR = Paths.get("audio", "bgm");
    private static final String CLASSPATH_BGM_PREFIX = "/audio/bgm/";

    private static final Color BG_DARK = new Color(0x16, 0x18, 0x1F);
    private static final Color BG_PANEL = new Color(0x1F, 0x23, 0x2E);
    private static final Color BG_ROW_ALT = new Color(0x1B, 0x1E, 0x28);
    private static final Color FG_TEXT = new Color(0xE6, 0xE9, 0xF0);
    private static final Color FG_MUTED = new Color(0x8C, 0x96, 0xA8);
    private static final Color ACCENT_CYAN = new Color(0x00, 0xE5, 0xC3);
    private static final Color ACCENT_GREEN = new Color(0x4A, 0xDE, 0x80);

    private final BgmLoopConfig loopConfig = new BgmLoopConfig();

    private final JLabel statusLabel = new JLabel("Select a BGM slot and click 'Set .wav...' or drag a .wav file onto a row.");
    private final JTextField searchField = new JTextField(22);

    // BGM Timing Controls (Initial Start Time + 2nd-Loop Start)
    private final JPanel timingEditorBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
    private final JLabel selectedBgmLabel = new JLabel("No BGM selected");

    private final JSpinner startValueSpinner = new JSpinner(new SpinnerNumberModel(0.0, 0.0, 3_600_000.0, 10.0));
    private final JComboBox<TimeUnitOption> startUnitCombo = new JComboBox<>(TimeUnitOption.values());

    private final JSpinner loopValueSpinner = new JSpinner(new SpinnerNumberModel(0.0, 0.0, 3_600_000.0, 10.0));
    private final JComboBox<TimeUnitOption> loopUnitCombo = new JComboBox<>(TimeUnitOption.values());

    private final JButton saveTimingsBtn = makeButton("Save Timings", ACCENT_GREEN, Color.BLACK);
    private final JButton testLoopBtn = makeButton("Test Loop Seam", new Color(0x33, 0x41, 0x55), FG_TEXT);
    private boolean updatingTimingControls = false;

    private final SlotPanel bgmPanel;

    private Clip previewClip;
    private File lastDirectory = new File(System.getProperty("user.home"));

    public AudioTrackAssigner() {
        super("Ascendrix — BGM Track & Loop Manager");

        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(1080, 650);
        setMinimumSize(new Dimension(920, 500));
        setLocationRelativeTo(null);
        getContentPane().setBackground(BG_DARK);
        setLayout(new BorderLayout(10, 10));

        // Top Bar: Title + Search Filter
        JPanel topBar = new JPanel(new BorderLayout(12, 0));
        topBar.setBackground(BG_PANEL);
        topBar.setBorder(BorderFactory.createEmptyBorder(10, 14, 10, 14));

        JLabel title = new JLabel("ASCENDRIX BGM TRACK & LOOP MANAGER");
        title.setForeground(ACCENT_CYAN);
        title.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 15));
        topBar.add(title, BorderLayout.WEST);

        JPanel searchBox = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        searchBox.setOpaque(false);
        JLabel filterLbl = new JLabel("Filter:");
        filterLbl.setForeground(FG_MUTED);
        searchField.setBackground(BG_DARK);
        searchField.setForeground(FG_TEXT);
        searchField.setCaretColor(ACCENT_CYAN);
        searchField.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(0x36, 0x3D, 0x4E)),
                BorderFactory.createEmptyBorder(4, 8, 4, 8)
        ));
        searchBox.add(filterLbl);
        searchBox.add(searchField);
        topBar.add(searchBox, BorderLayout.EAST);

        add(topBar, BorderLayout.NORTH);

        // Center: BGM Tracks Table
        bgmPanel = new SlotPanel(buildBgmSlots());
        add(bgmPanel, BorderLayout.CENTER);

        // Bottom Container: Timing Editor Bar + Main Action Bar
        JPanel bottomContainer = new JPanel(new BorderLayout(0, 6));
        bottomContainer.setBackground(BG_DARK);

        buildTimingEditorBar();
        bottomContainer.add(timingEditorBar, BorderLayout.NORTH);

        JPanel bottomBar = new JPanel(new BorderLayout(10, 0));
        bottomBar.setBackground(BG_PANEL);
        bottomBar.setBorder(BorderFactory.createEmptyBorder(8, 14, 8, 14));

        statusLabel.setForeground(FG_MUTED);
        bottomBar.add(statusLabel, BorderLayout.CENTER);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actions.setOpaque(false);

        JButton assignBtn = makeButton("Set .wav...", ACCENT_CYAN, Color.BLACK);
        JButton previewBtn = makeButton("Preview", new Color(0x33, 0x41, 0x55), FG_TEXT);
        JButton stopBtn = makeButton("Stop", new Color(0x33, 0x41, 0x55), FG_TEXT);
        JButton clearBtn = makeButton("Unassign", new Color(0x7F, 0x1D, 0x1D), FG_TEXT);
        JButton refreshBtn = makeButton("Refresh", new Color(0x33, 0x41, 0x55), FG_TEXT);

        assignBtn.addActionListener(e -> bgmPanel.promptAndAssignSelected());
        previewBtn.addActionListener(e -> bgmPanel.previewSelected(false));
        stopBtn.addActionListener(e -> stopPreview());
        clearBtn.addActionListener(e -> bgmPanel.clearSelected());
        refreshBtn.addActionListener(e -> {
            loopConfig.reload();
            bgmPanel.refreshAll();
            syncTimingEditorFromSelection();
            setStatus("Reloaded " + BgmLoopConfig.CONFIG_PATH + ".", FG_MUTED);
        });

        actions.add(assignBtn);
        actions.add(previewBtn);
        actions.add(stopBtn);
        actions.add(clearBtn);
        actions.add(refreshBtn);
        bottomBar.add(actions, BorderLayout.EAST);

        bottomContainer.add(bottomBar, BorderLayout.SOUTH);
        add(bottomContainer, BorderLayout.SOUTH);

        searchField.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { bgmPanel.setFilter(searchField.getText().trim()); }
            @Override public void removeUpdate(DocumentEvent e) { bgmPanel.setFilter(searchField.getText().trim()); }
            @Override public void changedUpdate(DocumentEvent e) { bgmPanel.setFilter(searchField.getText().trim()); }
        });

        syncTimingEditorFromSelection();
    }

    private void buildTimingEditorBar() {
        timingEditorBar.setBackground(BG_PANEL);
        timingEditorBar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 1, 0, new Color(0x2E, 0x35, 0x46)),
                BorderFactory.createEmptyBorder(4, 10, 4, 10)
        ));

        selectedBgmLabel.setForeground(FG_TEXT);
        selectedBgmLabel.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));
        selectedBgmLabel.setPreferredSize(new Dimension(180, 22));

        // 1. Initial Start Time Controls
        JLabel startHeader = new JLabel("Start Time:");
        startHeader.setForeground(ACCENT_CYAN);
        startHeader.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));

        startValueSpinner.setEditor(new JSpinner.NumberEditor(startValueSpinner, "0.###"));
        startValueSpinner.setPreferredSize(new Dimension(95, 26));

        startUnitCombo.setSelectedItem(TimeUnitOption.MS);
        startUnitCombo.setPreferredSize(new Dimension(78, 26));

        startUnitCombo.addActionListener(e -> {
            if (updatingTimingControls) return;
            BgmSlot slot = bgmPanel.getSelectedSlotQuiet();
            if (slot == null) return;

            TimeUnitOption newUnit = (TimeUnitOption) startUnitCombo.getSelectedItem();
            if (newUnit == null) return;

            TrackConfig current = loopConfig.get(slot.bgmTrack);
            double rawVal = ((Number) startValueSpinner.getValue()).doubleValue();
            TrackConfig temp = new TrackConfig(
                    current.filePath(),
                    rawVal,
                    current.startUnit(),
                    current.loopStart(),
                    current.loopUnit()
            );

            double sampleRate = resolveTrackSampleRate(slot);
            double converted = temp.convertStartTo(newUnit, sampleRate);

            updatingTimingControls = true;
            startValueSpinner.setValue(converted);
            updatingTimingControls = false;

            loopConfig.setStartTime(slot.bgmTrack, converted, newUnit);
            bgmPanel.refreshSelectedRow();
            setStatus("Saved start time for " + slot.bgmTrack.name() + " -> "
                    + loopConfig.get(slot.bgmTrack).formatStartDisplay(), ACCENT_GREEN);
        });

        // 2. 2nd Loop Start Controls
        JLabel loopHeader = new JLabel("2nd Loop Start:");
        loopHeader.setForeground(ACCENT_CYAN);
        loopHeader.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));

        loopValueSpinner.setEditor(new JSpinner.NumberEditor(loopValueSpinner, "0.###"));
        loopValueSpinner.setPreferredSize(new Dimension(95, 26));

        loopUnitCombo.setSelectedItem(TimeUnitOption.MS);
        loopUnitCombo.setPreferredSize(new Dimension(78, 26));

        loopUnitCombo.addActionListener(e -> {
            if (updatingTimingControls) return;
            BgmSlot slot = bgmPanel.getSelectedSlotQuiet();
            if (slot == null || !slot.bgmTrack.isLooping()) return;

            TimeUnitOption newUnit = (TimeUnitOption) loopUnitCombo.getSelectedItem();
            if (newUnit == null) return;

            TrackConfig current = loopConfig.get(slot.bgmTrack);
            double rawVal = ((Number) loopValueSpinner.getValue()).doubleValue();
            TrackConfig temp = new TrackConfig(
                    current.filePath(),
                    current.startTime(),
                    current.startUnit(),
                    rawVal,
                    current.loopUnit()
            );

            double sampleRate = resolveTrackSampleRate(slot);
            double converted = temp.convertLoopTo(newUnit, sampleRate);

            updatingTimingControls = true;
            loopValueSpinner.setValue(converted);
            updatingTimingControls = false;

            loopConfig.setLoopPoint(slot.bgmTrack, converted, newUnit);
            bgmPanel.refreshSelectedRow();
            setStatus("Saved 2nd-loop start for " + slot.bgmTrack.name() + " -> "
                    + loopConfig.get(slot.bgmTrack).formatLoopDisplay(), ACCENT_GREEN);
        });

        saveTimingsBtn.addActionListener(e -> saveCurrentTimings());
        testLoopBtn.addActionListener(e -> {
            saveCurrentTimings();
            bgmPanel.previewSelected(true);
        });

        timingEditorBar.add(selectedBgmLabel);
        timingEditorBar.add(startHeader);
        timingEditorBar.add(startValueSpinner);
        timingEditorBar.add(startUnitCombo);
        timingEditorBar.add(loopHeader);
        timingEditorBar.add(loopValueSpinner);
        timingEditorBar.add(loopUnitCombo);
        timingEditorBar.add(saveTimingsBtn);
        timingEditorBar.add(testLoopBtn);
    }

    private void syncTimingEditorFromSelection() {
        BgmSlot slot = bgmPanel.getSelectedSlotQuiet();
        boolean hasSelection = (slot != null);
        boolean loopingEnabled = hasSelection && slot.bgmTrack.isLooping();

        startValueSpinner.setEnabled(hasSelection);
        startUnitCombo.setEnabled(hasSelection);
        saveTimingsBtn.setEnabled(hasSelection);

        loopValueSpinner.setEnabled(loopingEnabled);
        loopUnitCombo.setEnabled(loopingEnabled);
        testLoopBtn.setEnabled(loopingEnabled);

        updatingTimingControls = true;
        try {
            if (!hasSelection) {
                selectedBgmLabel.setText("Select a BGM row...");
                startValueSpinner.setValue(0.0);
                startUnitCombo.setSelectedItem(TimeUnitOption.MS);
                loopValueSpinner.setValue(0.0);
                loopUnitCombo.setSelectedItem(TimeUnitOption.MS);
            } else {
                TrackConfig cfg = loopConfig.get(slot.bgmTrack);
                selectedBgmLabel.setText(slot.bgmTrack.isLooping()
                        ? slot.bgmTrack.name()
                        : slot.bgmTrack.name() + " (One-shot)");

                startValueSpinner.setValue(cfg.startTime());
                startUnitCombo.setSelectedItem(cfg.startUnit());

                if (slot.bgmTrack.isLooping()) {
                    loopValueSpinner.setValue(cfg.loopStart());
                    loopUnitCombo.setSelectedItem(cfg.loopUnit());
                } else {
                    loopValueSpinner.setValue(0.0);
                    loopUnitCombo.setSelectedItem(TimeUnitOption.MS);
                }
            }
        } finally {
            updatingTimingControls = false;
        }
    }

    private void saveCurrentTimings() {
        BgmSlot slot = bgmPanel.getSelectedSlotQuiet();
        if (slot == null) {
            setStatus("Select a BGM track first.", Color.PINK);
            return;
        }

        double startVal = ((Number) startValueSpinner.getValue()).doubleValue();
        TimeUnitOption startUnit = (TimeUnitOption) startUnitCombo.getSelectedItem();
        if (startUnit == null) startUnit = TimeUnitOption.MS;

        if (!slot.bgmTrack.isLooping()) {
            loopConfig.setStartTime(slot.bgmTrack, startVal, startUnit);
            bgmPanel.refreshSelectedRow();
            setStatus("Saved " + slot.bgmTrack.name() + " start = "
                    + loopConfig.get(slot.bgmTrack).formatStartDisplay()
                    + " in " + BgmLoopConfig.CONFIG_PATH, ACCENT_GREEN);
            return;
        }

        double loopVal = ((Number) loopValueSpinner.getValue()).doubleValue();
        TimeUnitOption loopUnit = (TimeUnitOption) loopUnitCombo.getSelectedItem();
        if (loopUnit == null) loopUnit = TimeUnitOption.MS;

        loopConfig.setTimings(slot.bgmTrack, startVal, startUnit, loopVal, loopUnit);
        bgmPanel.refreshSelectedRow();
        TrackConfig saved = loopConfig.get(slot.bgmTrack);
        setStatus("Saved " + slot.bgmTrack.name()
                + " | Start = " + saved.formatStartDisplay()
                + " | 2nd Loop = " + saved.formatLoopDisplay(), ACCENT_GREEN);
    }

    private static List<BgmSlot> buildBgmSlots() {
        List<BgmSlot> list = new ArrayList<>();
        for (BgmTrack track : BgmTrack.values()) {
            list.add(new BgmSlot(track));
        }
        return list;
    }

    private Path resolveEffectiveWavPath(BgmTrack track) {
        Path assigned = loopConfig.get(track).resolveAssignedPath();
        if (assigned != null) {
            return assigned;
        }
        Path fallback = FALLBACK_BGM_DIR.resolve(track.getFileStem() + ".wav");
        if (Files.isRegularFile(fallback)) {
            return fallback;
        }
        return null;
    }

    private double resolveTrackSampleRate(BgmSlot slot) {
        try {
            Path effective = resolveEffectiveWavPath(slot.bgmTrack);
            if (effective != null) {
                return AudioSystem.getAudioFileFormat(effective.toFile()).getFormat().getSampleRate();
            }
            URL builtIn = getClass().getResource(CLASSPATH_BGM_PREFIX + slot.bgmTrack.getFileStem() + ".wav");
            if (builtIn != null) {
                return AudioSystem.getAudioFileFormat(builtIn).getFormat().getSampleRate();
            }
        } catch (Exception ignored) {
        }
        return 44100.0;
    }

    /* ========================== WAV VALIDATION & DIRECT ASSIGNMENT ========================== */

    private boolean assignWavFile(BgmSlot slot, File sourceFile) {
        if (sourceFile == null || !sourceFile.isFile()) {
            setStatus("Selected file does not exist.", Color.PINK);
            return false;
        }
        if (!sourceFile.getName().toLowerCase(Locale.ROOT).endsWith(".wav")) {
            JOptionPane.showMessageDialog(
                    this,
                    "Only .wav files are supported.\nRejected: " + sourceFile.getName(),
                    "Invalid File Type",
                    JOptionPane.WARNING_MESSAGE
            );
            return false;
        }

        try {
            AudioFileFormat fileFormat = AudioSystem.getAudioFileFormat(sourceFile);
            if (fileFormat.getType() != AudioFileFormat.Type.WAVE) {
                throw new IllegalArgumentException("File header is not a valid RIFF/WAVE container.");
            }

            try (AudioInputStream rawStream = AudioSystem.getAudioInputStream(sourceFile)) {
                AudioFormat fmt = rawStream.getFormat();
                float rate = fmt.getSampleRate() > 0 ? fmt.getSampleRate() : 44100f;
                AudioFormat targetPcm = new AudioFormat(
                        AudioFormat.Encoding.PCM_SIGNED,
                        rate,
                        16,
                        2,
                        4,
                        rate,
                        false
                );

                boolean compatible = (fmt.getEncoding() == AudioFormat.Encoding.PCM_SIGNED
                        && fmt.getSampleSizeInBits() == 16
                        && !fmt.isBigEndian()
                        && (fmt.getChannels() == 1 || fmt.getChannels() == 2))
                        || AudioSystem.isConversionSupported(targetPcm, fmt);

                if (!compatible) {
                    throw new IllegalArgumentException(
                            "Unsupported WAV encoding (" + fmt.getEncoding() + ", " + fmt.getSampleSizeInBits() + "-bit). "
                                    + "Export as standard 16-bit PCM WAV."
                    );
                }
            }

            stopPreview();
            Path chosenPath = sourceFile.toPath().toAbsolutePath().normalize();
            loopConfig.setFile(slot.bgmTrack, chosenPath);
            lastDirectory = sourceFile.getParentFile();
            setStatus("Assigned " + chosenPath.getFileName() + " (" + describeWav(chosenPath) + ")", ACCENT_GREEN);
            return true;
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(
                    this,
                    "Could not load WAV file:\n" + ex.getMessage(),
                    "WAV Validation Failed",
                    JOptionPane.ERROR_MESSAGE
            );
            setStatus("Failed to assign " + sourceFile.getName() + ": " + ex.getMessage(), Color.PINK);
            return false;
        }
    }

    private void playPreview(BgmSlot slot, boolean testLoopSeam) {
        stopPreview();

        AudioInputStream rawIn = null;
        try {
            Path effective = resolveEffectiveWavPath(slot.bgmTrack);
            if (effective != null) {
                rawIn = AudioSystem.getAudioInputStream(effective.toFile());
            } else {
                URL builtIn = getClass().getResource(CLASSPATH_BGM_PREFIX + slot.bgmTrack.getFileStem() + ".wav");
                if (builtIn != null) {
                    rawIn = AudioSystem.getAudioInputStream(builtIn);
                }
            }

            if (rawIn == null) {
                setStatus("No .wav assigned yet for " + slot.bgmTrack.name(), FG_MUTED);
                return;
            }

            try (AudioInputStream in = rawIn) {
                AudioFormat base = in.getFormat();
                float rate = base.getSampleRate() > 0 ? base.getSampleRate() : 44100f;
                int ch = Math.min(2, Math.max(1, base.getChannels()));
                AudioFormat pcm = new AudioFormat(
                        AudioFormat.Encoding.PCM_SIGNED,
                        rate,
                        16,
                        ch,
                        ch * 2,
                        rate,
                        false
                );

                try (AudioInputStream decoded = AudioSystem.getAudioInputStream(pcm, in)) {
                    Clip clip = AudioSystem.getClip();
                    clip.open(decoded);
                    clip.addLineListener(ev -> {
                        if (ev.getType() == LineEvent.Type.STOP) {
                            clip.close();
                        }
                    });
                    previewClip = clip;

                    TrackConfig cfg = loopConfig.get(slot.bgmTrack);
                    int totalFrames = clip.getFrameLength();
                    int startFrame = cfg.startToFrame(rate, totalFrames);

                    if (!slot.bgmTrack.isLooping()) {
                        if (startFrame > 0) {
                            clip.setFramePosition(startFrame);
                        }
                        clip.start();
                        setStatus("Playing one-shot " + slot.bgmTrack.name()
                                + " from " + cfg.formatStartDisplay(), ACCENT_CYAN);
                        return;
                    }

                    int loopStartFrame = cfg.loopToFrame(rate, totalFrames);
                    clip.setLoopPoints(loopStartFrame, -1);
                    clip.loop(Clip.LOOP_CONTINUOUSLY);

                    if (testLoopSeam && totalFrames > 0) {
                        int preRoll = Math.round(rate * 2.0f);
                        int seekFrame = Math.max(0, totalFrames - preRoll);
                        clip.setFramePosition(seekFrame);
                        setStatus("Testing loop seam -> wraps to frame " + loopStartFrame
                                + " (" + cfg.formatLoopDisplay() + ")", ACCENT_CYAN);
                    } else {
                        if (startFrame > 0) {
                            clip.setFramePosition(startFrame);
                        }
                        setStatus("Previewing " + slot.bgmTrack.name()
                                + " (Start: " + cfg.formatStartDisplay()
                                + ", 2nd loop: " + cfg.formatLoopDisplay() + ")", ACCENT_CYAN);
                    }
                }
            }
        } catch (Exception ex) {
            setStatus("Preview failed: " + ex.getMessage(), Color.PINK);
        }
    }

    private void stopPreview() {
        if (previewClip != null) {
            try {
                previewClip.stop();
                previewClip.close();
            } catch (Exception ignored) {
            }
            previewClip = null;
        }
    }

    private void setStatus(String text, Color color) {
        statusLabel.setText(text);
        statusLabel.setForeground(color);
    }

    private static String describeWav(Path path) {
        if (path == null || !Files.isRegularFile(path)) return "—";
        try {
            AudioFileFormat aff = AudioSystem.getAudioFileFormat(path.toFile());
            AudioFormat fmt = aff.getFormat();
            int rateHz = Math.round(fmt.getSampleRate());
            int bits = fmt.getSampleSizeInBits();
            String ch = fmt.getChannels() == 1 ? "Mono" : "Stereo";
            long frames = aff.getFrameLength();
            String dur = (frames > 0 && fmt.getSampleRate() > 0)
                    ? String.format(Locale.ROOT, "%.2fs", frames / fmt.getSampleRate())
                    : "?s";
            return rateHz + " Hz, " + bits + "-bit " + ch + " (" + dur + ")";
        } catch (Exception e) {
            return "Invalid WAV";
        }
    }

    private static JButton makeButton(String label, Color bg, Color fg) {
        JButton btn = new JButton(label);
        btn.setBackground(bg);
        btn.setForeground(fg);
        btn.setFocusPainted(false);
        btn.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));
        btn.setBorder(BorderFactory.createEmptyBorder(6, 12, 6, 12));
        return btn;
    }

    /* ========================== SLOT TABLE PANEL ========================== */

    private final class SlotPanel extends JPanel {
        private final SlotTableModel model;
        private final TableRowSorter<SlotTableModel> sorter;
        private final JTable table;

        SlotPanel(List<BgmSlot> slots) {
            super(new BorderLayout());
            setBackground(BG_DARK);

            this.model = new SlotTableModel(slots);
            this.sorter = new TableRowSorter<>(model);
            this.table = new JTable(model);
            this.table.setRowSorter(sorter);
            this.table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
            this.table.setRowHeight(28);
            this.table.setBackground(BG_DARK);
            this.table.setForeground(FG_TEXT);
            this.table.setGridColor(new Color(0x28, 0x2D, 0x3B));
            this.table.setSelectionBackground(new Color(0x1E, 0x3A, 0x4C));
            this.table.setSelectionForeground(Color.WHITE);
            this.table.getTableHeader().setBackground(BG_PANEL);
            this.table.getTableHeader().setForeground(FG_MUTED);
            this.table.getTableHeader().setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));

            this.table.getColumnModel().getColumn(0).setPreferredWidth(180);
            this.table.getColumnModel().getColumn(1).setPreferredWidth(215);
            this.table.getColumnModel().getColumn(2).setPreferredWidth(95);
            this.table.getColumnModel().getColumn(3).setPreferredWidth(205);
            this.table.getColumnModel().getColumn(4).setPreferredWidth(145);
            this.table.getColumnModel().getColumn(5).setPreferredWidth(155);

            this.table.setDefaultRenderer(Object.class, new DefaultTableCellRenderer() {
                @Override
                public Component getTableCellRendererComponent(JTable tbl, Object val, boolean isSel, boolean hasFocus, int row, int col) {
                    Component c = super.getTableCellRendererComponent(tbl, val, isSel, hasFocus, row, col);
                    int modelRow = tbl.convertRowIndexToModel(row);
                    BgmSlot slot = model.getSlot(modelRow);

                    if (!isSel) {
                        c.setBackground((row % 2 == 0) ? BG_DARK : BG_ROW_ALT);
                        if (col == 2) {
                            String status = String.valueOf(val);
                            c.setForeground("ASSIGNED".equals(status) || "LOCAL".equals(status) ? ACCENT_GREEN : FG_MUTED);
                        } else if (col == 4) {
                            String text = String.valueOf(val);
                            c.setForeground(text.startsWith("0 ") ? FG_MUTED : ACCENT_CYAN);
                        } else if (col == 5) {
                            String text = String.valueOf(val);
                            boolean mutedLoop = !slot.bgmTrack.isLooping() || text.startsWith("0 ");
                            c.setForeground(mutedLoop ? FG_MUTED : ACCENT_CYAN);
                        } else {
                            c.setForeground(FG_TEXT);
                        }
                    }

                    if (col == 1) {
                        Path assigned = loopConfig.get(slot.bgmTrack).resolveAssignedPath();
                        setToolTipText(assigned != null ? assigned.toString() : null);
                    } else {
                        setToolTipText(null);
                    }

                    setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 8));
                    return c;
                }
            });

            this.table.getSelectionModel().addListSelectionListener(e -> {
                if (!e.getValueIsAdjusting()) {
                    syncTimingEditorFromSelection();
                }
            });

            // Double-click row to pick a .wav file
            this.table.addMouseListener(new java.awt.event.MouseAdapter() {
                @Override
                public void mouseClicked(java.awt.event.MouseEvent e) {
                    if (e.getClickCount() == 2) {
                        promptAndAssignSelected();
                    }
                }
            });

            // Drag-and-drop .wav file onto any row
            this.table.setTransferHandler(new TransferHandler() {
                @Override
                public boolean canImport(TransferSupport support) {
                    return support.isDataFlavorSupported(DataFlavor.javaFileListFlavor);
                }

                @Override
                @SuppressWarnings("unchecked")
                public boolean importData(TransferSupport support) {
                    if (!canImport(support)) return false;
                    try {
                        List<File> files = (List<File>) support.getTransferable()
                                .getTransferData(DataFlavor.javaFileListFlavor);
                        if (files.isEmpty()) return false;

                        int viewRow = table.getSelectedRow();
                        if (support.isDrop()) {
                            JTable.DropLocation dl = (JTable.DropLocation) support.getDropLocation();
                            if (dl.getRow() >= 0) {
                                viewRow = dl.getRow();
                                table.setRowSelectionInterval(viewRow, viewRow);
                            }
                        }
                        if (viewRow < 0) return false;
                        int modelRow = table.convertRowIndexToModel(viewRow);
                        BgmSlot slot = model.getSlot(modelRow);
                        if (assignWavFile(slot, files.get(0))) {
                            model.fireTableRowsUpdated(modelRow, modelRow);
                            return true;
                        }
                    } catch (Exception ignored) {
                    }
                    return false;
                }
            });

            JScrollPane scroll = new JScrollPane(table);
            scroll.getViewport().setBackground(BG_DARK);
            scroll.setBorder(BorderFactory.createEmptyBorder());
            add(scroll, BorderLayout.CENTER);
        }

        void setFilter(String query) {
            if (query.isEmpty()) {
                sorter.setRowFilter(null);
            } else {
                sorter.setRowFilter(RowFilter.regexFilter("(?i)" + java.util.regex.Pattern.quote(query)));
            }
        }

        void refreshAll() {
            model.fireTableDataChanged();
        }

        void refreshSelectedRow() {
            int viewRow = table.getSelectedRow();
            if (viewRow >= 0) {
                int modelRow = table.convertRowIndexToModel(viewRow);
                model.fireTableRowsUpdated(modelRow, modelRow);
            }
        }

        BgmSlot getSelectedSlotQuiet() {
            int viewRow = table.getSelectedRow();
            if (viewRow < 0) return null;
            return model.getSlot(table.convertRowIndexToModel(viewRow));
        }

        BgmSlot getSelectedSlot() {
            BgmSlot slot = getSelectedSlotQuiet();
            if (slot == null) {
                setStatus("Select a BGM slot first.", Color.PINK);
            }
            return slot;
        }

        void promptAndAssignSelected() {
            BgmSlot slot = getSelectedSlot();
            if (slot == null) return;

            JFileChooser chooser = new JFileChooser(lastDirectory);
            chooser.setDialogTitle("Select WAV file for " + slot.bgmTrack.name());
            chooser.setFileFilter(new FileNameExtensionFilter("WAV Audio (*.wav)", "wav"));
            chooser.setAcceptAllFileFilterUsed(false);

            if (chooser.showOpenDialog(AudioTrackAssigner.this) == JFileChooser.APPROVE_OPTION) {
                if (assignWavFile(slot, chooser.getSelectedFile())) {
                    refreshSelectedRow();
                }
            }
        }

        void previewSelected(boolean testLoopSeam) {
            BgmSlot slot = getSelectedSlot();
            if (slot != null) {
                playPreview(slot, testLoopSeam);
            }
        }

        void clearSelected() {
            BgmSlot slot = getSelectedSlot();
            if (slot == null) return;

            TrackConfig current = loopConfig.get(slot.bgmTrack);
            if (current.filePath() == null) {
                setStatus("No external .wav is assigned to " + slot.bgmTrack.name() + ".", FG_MUTED);
                return;
            }
            stopPreview();
            loopConfig.setFile(slot.bgmTrack, null);
            refreshSelectedRow();
            setStatus("Unassigned custom .wav from " + slot.bgmTrack.name(), FG_MUTED);
        }
    }

    private record BgmSlot(BgmTrack bgmTrack) {}

    private final class SlotTableModel extends AbstractTableModel {
        private static final String[] COLUMNS = {
                "BGM Slot", "Assigned File", "Status", "WAV Format", "Start Time", "2nd Loop Start"
        };
        private final List<BgmSlot> slots;

        SlotTableModel(List<BgmSlot> slots) {
            this.slots = slots;
        }

        BgmSlot getSlot(int row) {
            return slots.get(row);
        }

        @Override public int getRowCount() { return slots.size(); }
        @Override public int getColumnCount() { return COLUMNS.length; }
        @Override public String getColumnName(int column) { return COLUMNS[column]; }

        @Override
        public Object getValueAt(int rowIndex, int columnIndex) {
            BgmSlot slot = slots.get(rowIndex);
            TrackConfig cfg = loopConfig.get(slot.bgmTrack);
            Path assigned = cfg.resolveAssignedPath();
            Path fallback = FALLBACK_BGM_DIR.resolve(slot.bgmTrack.getFileStem() + ".wav");
            boolean hasFallback = Files.isRegularFile(fallback);
            Path effective = (assigned != null) ? assigned : (hasFallback ? fallback : null);

            return switch (columnIndex) {
                case 0 -> slot.bgmTrack.name();
                case 1 -> {
                    if (assigned != null) {
                        yield assigned.getFileName().toString();
                    }
                    if (cfg.filePath() != null) {
                        yield "Missing: " + Paths.get(cfg.filePath()).getFileName();
                    }
                    if (hasFallback) {
                        yield fallback.getFileName().toString();
                    }
                    yield "— (Default / Empty)";
                }
                case 2 -> {
                    if (assigned != null) yield "ASSIGNED";
                    if (cfg.filePath() != null) yield "MISSING";
                    if (hasFallback) yield "LOCAL";
                    yield "Empty";
                }
                case 3 -> describeWav(effective);
                case 4 -> cfg.formatStartDisplay();
                case 5 -> slot.bgmTrack.isLooping()
                        ? cfg.formatLoopDisplay()
                        : "One-shot (No Loop)";
                default -> "";
            };
        }
    }

    static void main() {
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());
            } catch (Exception ignored) {
            }
            new AudioTrackAssigner().setVisible(true);
        });
    }
}