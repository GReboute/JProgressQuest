/**
 * Module descriptor for the JProgressQuest application.
 * Defines the application's dependencies on other modules
 * and specifies which packages are opened for reflection (e.g., by JavaFX FXML or Jackson).
 */
module com.jprogressquest {
    // Standard Java modules required by the application
    requires java.base;    // Implicitly required, but good practice to be explicit
    requires java.desktop; // Often needed for JavaFX applications (e.g., AWT/Swing interop, clipboard)
    requires java.logging; // If using java.util.logging, though project uses SLF4J/Logback
    requires java.net.http; // For Progress Quest online communication

    // JavaFX modules required for the UI
    requires javafx.controls;
    requires javafx.fxml;
    requires javafx.graphics; // Core JavaFX module, often pulled transitively but explicit is clearer

    // External library modules
    requires com.fasterxml.jackson.databind;    // For JSON serialization/deserialization
    requires com.fasterxml.jackson.datatype.jsr310; // For Java 8 Date/Time API support in Jackson
    requires org.slf4j;                         // SLF4J API for logging
    requires ch.qos.logback.classic;            // Logback implementation for SLF4J

    // Open packages for reflection:
    // - javafx.fxml needs to access controllers and their fields/methods annotated with @FXML.
    // - com.fasterxml.jackson.databind needs to access fields/methods of model classes for serialization.
    opens com.JProgressQuest to javafx.fxml;
    opens com.JProgressQuest.controller to javafx.fxml;
    opens com.JProgressQuest.model to com.fasterxml.jackson.databind, javafx.fxml;
    opens com.JProgressQuest.service to javafx.fxml;
    opens com.JProgressQuest.util to javafx.fxml;
}