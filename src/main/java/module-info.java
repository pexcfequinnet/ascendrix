module org.example.ascendrix {
    requires com.google.gson;
    requires java.desktop;

    // Entry point & native FFM bridge
    exports org.example.ascendrix;
    exports org.example.ascendrix.shell.nativebridge;

    // Model (unchanged)
    exports org.example.ascendrix.core.mechanics;
    exports org.example.ascendrix.core.mechanics.rotation;
    exports org.example.ascendrix.core.mode;
    exports org.example.ascendrix.core.piece;
    exports org.example.ascendrix.core.profile;
    exports org.example.ascendrix.core.state;

    // View & Controller
    exports org.example.ascendrix.shell.audio;
    exports org.example.ascendrix.shell.ui.render;
    exports org.example.ascendrix.shell.ui.scene;

    // Gson reflection access
    opens org.example.ascendrix.core.profile to com.google.gson;
    exports org.example.ascendrix.core;
    exports org.example.ascendrix.shell;
    opens org.example.ascendrix.shell to com.google.gson;
    opens org.example.ascendrix.core to com.google.gson;
    exports org.example.ascendrix.core.mode.master_extra;
    exports org.example.ascendrix.core.mode.master;
    exports org.example.ascendrix.core.mode.overdrive;
    exports org.example.ascendrix.core.replay;
    opens org.example.ascendrix.core.replay to com.google.gson;
    exports org.example.ascendrix.shell.input;
    opens org.example.ascendrix.shell.input to com.google.gson;
}