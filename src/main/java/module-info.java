module org.example.ascendrix {
    requires com.google.gson;
    requires java.desktop;

    // Entry point & native FFM bridge
    exports org.example.ascendrix;
    exports org.example.ascendrix.nativebridge;

    // Model (unchanged)
    exports org.example.ascendrix.model.board;
    exports org.example.ascendrix.model.input;
    exports org.example.ascendrix.model.mechanics;
    exports org.example.ascendrix.model.mechanics.rotation;
    exports org.example.ascendrix.model.mode;
    exports org.example.ascendrix.model.mode.shared;
    exports org.example.ascendrix.model.piece;
    exports org.example.ascendrix.model.progression;
    exports org.example.ascendrix.model.state;

    // View & Controller
    exports org.example.ascendrix.controller;
    exports org.example.ascendrix.view.audio;
    exports org.example.ascendrix.view.render;
    exports org.example.ascendrix.view.scene;

    // Gson reflection access
    opens org.example.ascendrix.model.progression to com.google.gson;
    opens org.example.ascendrix.model.input to com.google.gson;
    opens org.example.ascendrix.controller to com.google.gson;
}