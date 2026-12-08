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
import java.awt.event.MouseEvent;
import java.io.File;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public class AudioTrackAssigner extends JFrame {

    private static final Path BGM_DIR = Paths.get("audio", "bgm");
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

    // BGM 2nd-Loop Controls
    private final JPanel loopEditorBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 4));
    private final JLabel selectedBgmLabel = new JLabel("No BGM selected");
    private final JSpinner loopValueSpinner = new JSpinner(new SpinnerNumberModel(0.0, 0.0, 3_600_000.0, 10.0));
    private final JComboBox<TimeUnitOption> loopUnitCombo = new JComboBox<>(TimeUnitOption.values());
    private final JButton saveLoopBtn = makeButton("Save Loop Point", ACCENT_GREEN, Color.BLACK);
    private final JButton testLoopBtn = makeButton("Test Loop Seam", new Color(0x33, 0x41, 0x55), FG_TEXT);
    private boolean updatingLoopControls = false;

    private final SlotPanel bgmPanel;

    private Clip previewClip;
    private File lastDirectory = new File(System.getProperty("user.home"));

    public AudioTrackAssigner() {
        super("Ascendrix — BGM Track & Loop Manager");

        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(980, 640);
        setMinimumSize(new Dimension(820, 500));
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
        bgmPanel = new SlotPanel(Arrays.asList(BgmTrack.values()));
        add(bgmPanel, BorderLayout.CENTER);

        // Bottom Container: Loop Editor Bar + Main Action Bar
        JPanel bottomContainer = new JPanel(new BorderLayout(0, 6));
        bottomContainer.setBackground(BG_DARK);

        buildLoopEditorBar();
        bottomContainer.add(loopEditorBar, BorderLayout.NORTH);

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
        JButton clearBtn = makeButton("Clear", new Color(0x7F, 0x1D, 0x1D), FG_TEXT);
        JButton refreshBtn = makeButton("Refresh", new Color(0x33, 0x41, 0x55), FG_TEXT);

        assignBtn.addActionListener(e -> bgmPanel.promptAndAssignSelected());
        previewBtn.addActionListener(e -> bgmPanel.previewSelected(false));
        stopBtn.addActionListener(e -> stopPreview());
        clearBtn.addActionListener(e -> bgmPanel.clearSelected());
        refreshBtn.addActionListener(e -> {
            loopConfig.reload();
            bgmPanel.refreshAll();
            syncLoopEditorFromSelection();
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

        syncLoopEditorFromSelection();
    }

    private void buildLoopEditorBar() {
        loopEditorBar.setBackground(BG_PANEL);
        loopEditorBar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 1, 0, new Color(0x2E, 0x35, 0x46)),
                BorderFactory.createEmptyBorder(4, 10, 4, 10)
        ));

        JLabel header = new JLabel("2nd Loop Start:");
        header.setForeground(ACCENT_CYAN);
        header.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));

        selectedBgmLabel.setForeground(FG_TEXT);
        selectedBgmLabel.setPreferredSize(new Dimension(170, 22));

        JSpinner.NumberEditor numEditor = new JSpinner.NumberEditor(loopValueSpinner, "0.###");
        loopValueSpinner.setEditor(numEditor);
        loopValueSpinner.setPreferredSize(new Dimension(115, 26));

        loopUnitCombo.setSelectedItem(TimeUnitOption.MS);
        loopUnitCombo.setPreferredSize(new Dimension(85, 26));

        loopUnitCombo.addActionListener(e -> {
            if (updatingLoopControls) return;
            BgmTrack track = bgmPanel.getSelectedTrackQuiet();
            if (track == null) return;

            TimeUnitOption newUnit = (TimeUnitOption) loopUnitCombo.getSelectedItem();
            if (newUnit == null) return;

            TrackConfig current = loopConfig.get(track);
            double rawVal = ((Number) loopValueSpinner.getValue()).doubleValue();
            TrackConfig temp = new TrackConfig(current.filePath(), rawVal, current.unit());

            double sampleRate = resolveTrackSampleRate(track);
            double converted = temp.convertTo(newUnit, sampleRate);

            updatingLoopControls = true;
            loopValueSpinner.setValue(converted);
            updatingLoopControls = false;

            loopConfig.setLoopPoint(track, converted, newUnit);
            bgmPanel.refreshSelectedRow();
            setStatus("Saved loop point for " + track.name() + " -> "
                    + loopConfig.get(track).formatLoopDisplay() + " (" + BgmLoopConfig.CONFIG_PATH + ")", ACCENT_GREEN);
        });

        saveLoopBtn.addActionListener(e -> saveCurrentLoopPoint());
        testLoopBtn.addActionListener(e -> {
            saveCurrentLoopPoint();
            bgmPanel.previewSelected(true);
        });

        loopEditorBar.add(header);
        loopEditorBar.add(selectedBgmLabel);
        loopEditorBar.add(loopValueSpinner);
        loopEditorBar.add(loopUnitCombo);
        loopEditorBar.add(saveLoopBtn);
        loopEditorBar.add(testLoopBtn);
    }

    private void syncLoopEditorFromSelection() {
        BgmTrack track = bgmPanel.getSelectedTrackQuiet();
        boolean enabled = (track != null);

        loopValueSpinner.setEnabled(enabled);
        loopUnitCombo.setEnabled(enabled);
        saveLoopBtn.setEnabled(enabled);
        testLoopBtn.setEnabled(enabled);

        updatingLoopControls = true;
        try {
            if (!enabled) {
                selectedBgmLabel.setText("Select a BGM row...");
                loopValueSpinner.setValue(0.0);
                loopUnitCombo.setSelectedItem(TimeUnitOption.MS);
            } else {
                selectedBgmLabel.setText(track.name());
                TrackConfig cfg = loopConfig.get(track);
                loopValueSpinner.setValue(cfg.loopStart());
                loopUnitCombo.setSelectedItem(cfg.unit());
            }
        } finally {
            updatingLoopControls = false;
        }
    }

    private void saveCurrentLoopPoint() {
        BgmTrack track = bgmPanel.getSelectedTrackQuiet();
        if (track == null) {
            setStatus("Select a BGM track first.", Color.PINK);
            return;
        }
        double val = ((Number) loopValueSpinner.getValue()).doubleValue();
        TimeUnitOption unit = (TimeUnitOption) loopUnitCombo.getSelectedItem();
        if (unit == null) unit = TimeUnitOption.MS;

        loopConfig.setLoopPoint(track, val, unit);
        bgmPanel.refreshSelectedRow();
        setStatus("Saved " + track.name() + " 2nd-loop start = "
                + loopConfig.get(track).formatLoopDisplay() + " in " + BgmLoopConfig.CONFIG_PATH, ACCENT_GREEN);
    }

    private record ResolvedAudio(String displayName, String fullLocation, Path localPath, URL classpathUrl) {}

    private ResolvedAudio resolveActiveAudio(BgmTrack track) {
        TrackConfig cfg = loopConfig.get(track);
        Path assigned = cfg.resolveAssignedPath();
        if (assigned != null) {
            return new ResolvedAudio(
                    assigned.getFileName().toString(),
                    assigned.toString(),
                    assigned,
                    null
            );
        }

        if (cfg.filePath() != null) {
            Path missing = Paths.get(cfg.filePath());
            String name = (missing.getFileName() != null) ? missing.getFileName().toString() : cfg.filePath();
            return new ResolvedAudio("Missing: " + name, cfg.filePath(), null, null);
        }

        Path folderDrop = BGM_DIR.resolve(track.getFileStem() + ".wav");
        if (Files.isRegularFile(folderDrop)) {
            return new ResolvedAudio(
                    folderDrop.getFileName().toString(),
                    folderDrop.toAbsolutePath().normalize().toString(),
                    folderDrop,
                    null
            );
        }

        URL builtIn = getClass().getResource(CLASSPATH_BGM_PREFIX + track.getFileStem() + ".wav");
        if (builtIn != null) {
            return new ResolvedAudio(
                    "Built-in (" + track.getFileStem() + ".wav)",
                    builtIn.toExternalForm(),
                    null,
                    builtIn
            );
        }

        return new ResolvedAudio("—", "No WAV assigned", null, null);
    }

    private double resolveTrackSampleRate(BgmTrack track) {
        ResolvedAudio resolved = resolveActiveAudio(track);
        try {
            if (resolved.localPath != null) {
                return AudioSystem.getAudioFileFormat(resolved.localPath.toFile()).getFormat().getSampleRate();
            }
            if (resolved.classpathUrl != null) {
                return AudioSystem.getAudioFileFormat(resolved.classpathUrl).getFormat().getSampleRate();
            }
        } catch (Exception ignored) {
        }
        return 44100.0;
    }

    /* ========================== WAV VALIDATION & LINKING ========================== */

    private boolean assignWavFile(BgmTrack track, File sourceFile) {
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
            loopConfig.setFile(track, chosenPath);
            lastDirectory = sourceFile.getParentFile();
            setStatus("Assigned " + track.name() + " -> " + chosenPath.getFileName()
                    + " (" + describeWav(chosenPath) + ")", ACCENT_GREEN);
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

    private void playPreview(BgmTrack track, boolean testLoopSeam) {
        stopPreview();

        ResolvedAudio resolved = resolveActiveAudio(track);
        AudioInputStream rawIn = null;
        try {
            if (resolved.localPath != null) {
                rawIn = AudioSystem.getAudioInputStream(resolved.localPath.toFile());
            } else if (resolved.classpathUrl != null) {
                rawIn = AudioSystem.getAudioInputStream(resolved.classpathUrl);
            }

            if (rawIn == null) {
                setStatus("No .wav assigned for " + track.name() + ".", FG_MUTED);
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

                    int totalFrames = clip.getFrameLength();
                    int loopStartFrame = loopConfig.get(track).toFrame(rate, totalFrames);
                    clip.setLoopPoints(loopStartFrame, -1);
                    clip.loop(Clip.LOOP_CONTINUOUSLY);

                    if (testLoopSeam && totalFrames > 0) {
                        int preRoll = Math.round(rate * 2.0f);
                        int seekFrame = Math.max(0, totalFrames - preRoll);
                        clip.setFramePosition(seekFrame);
                        setStatus("Testing loop seam on " + resolved.displayName + " -> wraps to frame "
                                + loopStartFrame + " (" + loopConfig.get(track).formatLoopDisplay() + ")", ACCENT_CYAN);
                    } else {
                        setStatus("Playing " + resolved.displayName + " (2nd loop starts at "
                                + loopConfig.get(track).formatLoopDisplay() + ")", ACCENT_CYAN);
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
            return formatAudioSummary(aff);
        } catch (Exception e) {
            return "Invalid WAV";
        }
    }

    private static String describeWav(URL url) {
        if (url == null) return "—";
        try {
            AudioFileFormat aff = AudioSystem.getAudioFileFormat(url);
            return formatAudioSummary(aff);
        } catch (Exception e) {
            return "Invalid WAV";
        }
    }

    private static String formatAudioSummary(AudioFileFormat aff) {
        AudioFormat fmt = aff.getFormat();
        int rateHz = Math.round(fmt.getSampleRate());
        int bits = fmt.getSampleSizeInBits();
        String ch = fmt.getChannels() == 1 ? "Mono" : "Stereo";
        long frames = aff.getFrameLength();
        String dur = (frames > 0 && fmt.getSampleRate() > 0)
                ? String.format(Locale.ROOT, "%.2fs", frames / fmt.getSampleRate())
                : "?s";
        return rateHz + " Hz, " + bits + "-bit " + ch + " (" + dur + ")";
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

        SlotPanel(List<BgmTrack> tracks) {
            super(new BorderLayout());
            setBackground(BG_DARK);

            this.model = new SlotTableModel(tracks);
            this.sorter = new TableRowSorter<>(model);
            this.table = new JTable(model) {
                @Override
                public String getToolTipText(MouseEvent e) {
                    int viewRow = rowAtPoint(e.getPoint());
                    if (viewRow >= 0) {
                        int modelRow = convertRowIndexToModel(viewRow);
                        return resolveActiveAudio(model.getTrack(modelRow)).fullLocation;
                    }
                    return super.getToolTipText(e);
                }
            };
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

            this.table.getColumnModel().getColumn(0).setPreferredWidth(190);
            this.table.getColumnModel().getColumn(1).setPreferredWidth(250);
            this.table.getColumnModel().getColumn(2).setPreferredWidth(240);
            this.table.getColumnModel().getColumn(3).setPreferredWidth(150);

            this.table.setDefaultRenderer(Object.class, new DefaultTableCellRenderer() {
                @Override
                public Component getTableCellRendererComponent(JTable tbl, Object val, boolean isSel, boolean hasFocus, int row, int col) {
                    Component c = super.getTableCellRendererComponent(tbl, val, isSel, hasFocus, row, col);
                    if (!isSel) {
                        c.setBackground((row % 2 == 0) ? BG_DARK : BG_ROW_ALT);
                        String text = String.valueOf(val);
                        if (col == 1) {
                            if (text.startsWith("Missing:")) {
                                c.setForeground(Color.PINK);
                            } else if ("—".equals(text) || text.startsWith("Built-in")) {
                                c.setForeground(FG_MUTED);
                            } else {
                                c.setForeground(ACCENT_GREEN);
                            }
                        } else if (col == 3) {
                            c.setForeground(text.startsWith("0 ") ? FG_MUTED : ACCENT_CYAN);
                        } else {
                            c.setForeground(FG_TEXT);
                        }
                    }
                    setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 8));
                    return c;
                }
            });

            this.table.getSelectionModel().addListSelectionListener(e -> {
                if (!e.getValueIsAdjusting()) {
                    syncLoopEditorFromSelection();
                }
            });

            // Double-click row to pick a .wav file
            this.table.addMouseListener(new java.awt.event.MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent e) {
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
                        BgmTrack track = model.getTrack(modelRow);
                        if (assignWavFile(track, files.get(0))) {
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

        BgmTrack getSelectedTrackQuiet() {
            int viewRow = table.getSelectedRow();
            if (viewRow < 0) return null;
            return model.getTrack(table.convertRowIndexToModel(viewRow));
        }

        BgmTrack getSelectedTrack() {
            BgmTrack track = getSelectedTrackQuiet();
            if (track == null) {
                setStatus("Select a BGM slot first.", Color.PINK);
            }
            return track;
        }

        void promptAndAssignSelected() {
            BgmTrack track = getSelectedTrack();
            if (track == null) return;

            JFileChooser chooser = new JFileChooser(lastDirectory);
            chooser.setDialogTitle("Select WAV file for " + track.name());
            chooser.setFileFilter(new FileNameExtensionFilter("WAV Audio (*.wav)", "wav"));
            chooser.setAcceptAllFileFilterUsed(false);

            if (chooser.showOpenDialog(AudioTrackAssigner.this) == JFileChooser.APPROVE_OPTION) {
                if (assignWavFile(track, chooser.getSelectedFile())) {
                    refreshSelectedRow();
                }
            }
        }

        void previewSelected(boolean testLoopSeam) {
            BgmTrack track = getSelectedTrack();
            if (track != null) {
                playPreview(track, testLoopSeam);
            }
        }

        void clearSelected() {
            BgmTrack track = getSelectedTrack();
            if (track == null) return;
            TrackConfig current = loopConfig.get(track);
            if (current.filePath() == null) {
                setStatus("No custom WAV path set for " + track.name() + ".", FG_MUTED);
                return;
            }
            stopPreview();
            loopConfig.setFile(track, null);
            refreshSelectedRow();
            setStatus("Cleared custom WAV assignment for " + track.name() + " (original file untouched).", FG_MUTED);
        }
    }

    private final class SlotTableModel extends AbstractTableModel {
        private static final String[] COLUMNS = {"BGM Slot", "Active File", "WAV Format", "2nd Loop Start"};
        private final List<BgmTrack> tracks;

        SlotTableModel(List<BgmTrack> tracks) {
            this.tracks = tracks;
        }

        BgmTrack getTrack(int row) {
            return tracks.get(row);
        }

        @Override public int getRowCount() { return tracks.size(); }
        @Override public int getColumnCount() { return COLUMNS.length; }
        @Override public String getColumnName(int column) { return COLUMNS[column]; }

        @Override
        public Object getValueAt(int rowIndex, int columnIndex) {
            BgmTrack track = tracks.get(rowIndex);
            ResolvedAudio resolved = resolveActiveAudio(track);
            return switch (columnIndex) {
                case 0 -> track.name();
                case 1 -> resolved.displayName;
                case 2 -> (resolved.localPath != null)
                        ? describeWav(resolved.localPath)
                        : describeWav(resolved.classpathUrl);
                case 3 -> loopConfig.get(track).formatLoopDisplay();
                default -> "";
            };
        }
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());
            } catch (Exception ignored) {
            }
            new AudioTrackAssigner().setVisible(true);
        });
    }
}