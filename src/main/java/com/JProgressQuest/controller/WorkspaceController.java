package com.JProgressQuest.controller;

import com.JProgressQuest.model.Game;
import com.JProgressQuest.service.GameSessionManager;
import com.JProgressQuest.service.GameSessionManager.GameSession;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.fxml.Initializable;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyEvent;
import javafx.stage.Stage;
import javafx.util.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.URL;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.ResourceBundle;

/**
 * Contrôleur principal multi-onglets permettant de charger, créer et exécuter
 * plusieurs personnages simultanément dans des threads séparés.
 */
public class WorkspaceController implements Initializable, GameSessionManager.SessionListener {

    private static final Logger logger = LoggerFactory.getLogger(WorkspaceController.class);

    private final GameSessionManager sessionManager;
    private Stage stage;

    @FXML private TabPane tabPane;
    @FXML private Label sessionsSummaryLabel;
    @FXML private Button startAllButton;
    @FXML private Button pauseAllButton;

    private Tab rosterTab;
    private RosterController rosterController;

    private final Map<String, Tab> sessionTabs = new HashMap<>();
    private final Map<Tab, MainController> tabControllers = new HashMap<>();

    private Timeline headerRefreshTimeline;

    public WorkspaceController(GameSessionManager sessionManager) {
        this.sessionManager = Objects.requireNonNull(sessionManager);
    }

    public void setStage(Stage stage) {
        this.stage = stage;
        if (rosterController != null) {
            rosterController.setStage(stage);
        }
        for (MainController controller : tabControllers.values()) {
            controller.setStage(stage);
        }
        setupKeyboardRouting();
    }

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        sessionManager.addSessionListener(this);
        loadRosterTab();
        setupTabSelectionListener();
        startHeaderRefreshTimer();
        updateWorkspaceSummary();
    }

    private void loadRosterTab() {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/roster-view.fxml"));
            loader.setControllerFactory(type -> {
                if (type == RosterController.class) {
                    return new RosterController(sessionManager, this);
                }
                return null;
            });

            Parent rosterRoot = loader.load();
            rosterController = loader.getController();
            if (stage != null) {
                rosterController.setStage(stage);
            }

            rosterTab = new Tab("Roster", rosterRoot);
            rosterTab.setClosable(false);
            tabPane.getTabs().add(rosterTab);
            tabPane.getSelectionModel().select(rosterTab);
        } catch (IOException e) {
            logger.error("Impossible de charger l'onglet Roster", e);
            throw new RuntimeException("Erreur de chargement du Roster", e);
        }
    }

    private void setupTabSelectionListener() {
        tabPane.getSelectionModel().selectedItemProperty().addListener((obs, oldTab, newTab) -> {
            if (newTab == rosterTab && rosterController != null) {
                rosterController.refreshRoster();
            }
            updateStageTitle();
        });
    }

    private void startHeaderRefreshTimer() {
        headerRefreshTimeline = new Timeline(new KeyFrame(Duration.millis(250), e -> {
            for (GameSession session : sessionManager.getActiveSessions()) {
                updateTabPresentation(session);
            }
            updateWorkspaceSummary();
            if (tabPane.getSelectionModel().getSelectedItem() == rosterTab && rosterController != null) {
                rosterController.refreshListCells();
            }
        }));
        headerRefreshTimeline.setCycleCount(Timeline.INDEFINITE);
        headerRefreshTimeline.play();
    }

    public void setupKeyboardRouting() {
        if (stage != null && stage.getScene() != null) {
            Scene scene = stage.getScene();
            scene.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
                Tab selected = tabPane.getSelectionModel().getSelectedItem();
                if (selected != null && selected != rosterTab) {
                    MainController controller = tabControllers.get(selected);
                    if (controller != null) {
                        controller.handleKeyEvent(event);
                    }
                }
            });
        }
    }

    /**
     * Bascule vers l'onglet Roster sans arrêter aucun jeu en cours.
     */
    public void showRosterTab() {
        if (rosterTab != null) {
            tabPane.getSelectionModel().select(rosterTab);
            if (rosterController != null) {
                rosterController.refreshRoster();
            }
        }
    }

    /**
     * Charge un personnage et l'ouvre dans son propre onglet avec son propre thread.
     */
    public void openCharacter(String characterName, boolean autoStart, boolean focusTab) {
        try {
            GameSession session = sessionManager.loadAndOpenSession(characterName, autoStart);
            openOrFocusSessionTab(session, focusTab);
        } catch (IOException e) {
            logger.error("Erreur lors du chargement de {}", characterName, e);
            showError("Erreur de chargement", "Impossible de charger le personnage '" + characterName + "'.", e);
        }
    }

    /**
     * Charge plusieurs personnages les uns après les autres et les lance en parallèle.
     */
    public void openCharacters(List<String> characterNames, boolean autoStart) {
        if (characterNames == null || characterNames.isEmpty()) {
            return;
        }
        GameSession lastOpened = null;
        for (String name : characterNames) {
            try {
                GameSession session = sessionManager.loadAndOpenSession(name, autoStart);
                openOrFocusSessionTab(session, false);
                lastOpened = session;
            } catch (IOException e) {
                logger.error("Erreur lors du chargement de {}", name, e);
                showError("Erreur de chargement", "Impossible de charger le personnage '" + name + "'.", e);
            }
        }
        if (lastOpened != null) {
            focusSessionTab(lastOpened.getCharacterName());
        }
    }

    /**
     * Enregistre et ouvre un personnage nouvellement créé sans stopper les autres jeux en cours.
     */
    public void createAndOpenCharacter(Game newGame, boolean autoStart) {
        if (newGame == null) {
            return;
        }
        try {
            GameSession session = sessionManager.createAndOpenSession(newGame, autoStart);
            openOrFocusSessionTab(session, true);
            if (rosterController != null) {
                rosterController.refreshRoster();
            }
        } catch (IOException e) {
            logger.error("Erreur lors de la sauvegarde du nouveau personnage", e);
            showError("Erreur de sauvegarde", "Impossible de sauvegarder le nouveau personnage.", e);
        }
    }

    public void focusSessionTab(String characterName) {
        Tab tab = findTabByName(characterName);
        if (tab != null) {
            tabPane.getSelectionModel().select(tab);
        }
    }

    private void openOrFocusSessionTab(GameSession session, boolean focusTab) {
        Tab existingTab = findTabByName(session.getCharacterName());
        if (existingTab != null) {
            updateTabPresentation(session);
            if (focusTab) {
                tabPane.getSelectionModel().select(existingTab);
            }
            return;
        }

        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/main-view.fxml"));
            loader.setControllerFactory(type -> {
                if (type == MainController.class) {
                    return new MainController(session, sessionManager, this);
                }
                return null;
            });

            Parent content = loader.load();
            MainController controller = loader.getController();
            controller.setStage(stage);
            controller.bindSession(session);

            Tab tab = new Tab();
            tab.setContent(content);
            tab.setClosable(true);

            tab.setOnCloseRequest(event -> {
                controller.stopUIUpdates();
                tabControllers.remove(tab);
                sessionTabs.remove(session.getCharacterName().toLowerCase());
                sessionManager.closeSession(session.getCharacterName());
                if (rosterController != null) {
                    rosterController.refreshRoster();
                }
                updateWorkspaceSummary();
                updateStageTitle();
            });

            sessionTabs.put(session.getCharacterName().toLowerCase(), tab);
            tabControllers.put(tab, controller);
            tabPane.getTabs().add(tab);

            updateTabPresentation(session);
            if (focusTab) {
                tabPane.getSelectionModel().select(tab);
            }
            updateWorkspaceSummary();
            updateStageTitle();
        } catch (IOException e) {
            logger.error("Erreur lors de l'ouverture de l'onglet pour {}", session.getCharacterName(), e);
            showError("Erreur d'interface", "Impossible d'ouvrir l'onglet du personnage.", e);
        }
    }

    private void updateTabPresentation(GameSession session) {
        Tab tab = findTabByName(session.getCharacterName());
        if (tab == null) {
            return;
        }

        Game game = session.getGame();
        int level;
        String currentTask;
        synchronized (game) {
            Object lvlObj = game.getTrait("Level");
            level = (lvlObj instanceof Integer) ? (Integer) lvlObj : 1;
            currentTask = game.getCurrentTask();
        }

        boolean running = session.isRunning();
        String prefix = running ? "▶ " : "⏸ ";
        String title = prefix + game.getDisplaySaveName() + " (Niv. " + level + ")";
        if (!Objects.equals(tab.getText(), title)) {
            tab.setText(title);
        }

        String threadName = session.getGameService().getThreadName();
        String tooltipText = (running ? "En cours" : "En pause")
                + (threadName != null ? " [" + threadName + "]" : "")
                + (currentTask != null && !currentTask.isEmpty() ? "\n" + currentTask : "");
        Tooltip tooltip = tab.getTooltip();
        if (tooltip == null) {
            tooltip = new Tooltip(tooltipText);
            tab.setTooltip(tooltip);
        } else if (!Objects.equals(tooltip.getText(), tooltipText)) {
            tooltip.setText(tooltipText);
        }
    }

    private void updateWorkspaceSummary() {
        int active = sessionManager.getActiveSessionCount();
        int running = sessionManager.getRunningSessionCount();
        if (sessionsSummaryLabel != null) {
            sessionsSummaryLabel.setText(String.format(
                "Personnages ouverts : %d | Threads actifs : %d", active, running
            ));
        }
        if (startAllButton != null) {
            startAllButton.setDisable(active == 0 || running == active);
        }
        if (pauseAllButton != null) {
            pauseAllButton.setDisable(running == 0);
        }
    }

    private void updateStageTitle() {
        if (stage == null) {
            return;
        }
        Tab selected = tabPane.getSelectionModel().getSelectedItem();
        if (selected != null && selected != rosterTab) {
            MainController controller = tabControllers.get(selected);
            if (controller != null && controller.getSession() != null) {
                stage.setTitle("JProgressQuest - " + controller.getSession().getGame().getDisplaySaveName());
                return;
            }
        }
        int active = sessionManager.getActiveSessionCount();
        if (active > 0) {
            stage.setTitle("JProgressQuest - Roster (" + active + " actif(s))");
        } else {
            stage.setTitle("JProgressQuest v1.0.3");
        }
    }

    @FXML
    private void handleStartAll() {
        for (GameSession session : sessionManager.getActiveSessions()) {
            if (!session.isRunning()) {
                session.start();
            }
        }
        updateWorkspaceSummary();
    }

    @FXML
    private void handlePauseAll() {
        for (GameSession session : sessionManager.getActiveSessions()) {
            if (session.isRunning()) {
                session.pause();
            }
        }
        updateWorkspaceSummary();
    }

    public void closeSessionTabIfOpen(String characterName) {
        Tab tab = findTabByName(characterName);
        if (tab != null) {
            MainController controller = tabControllers.remove(tab);
            if (controller != null) {
                controller.stopUIUpdates();
            }
            sessionTabs.remove(characterName.toLowerCase());
            tabPane.getTabs().remove(tab);
        }
        sessionManager.closeSession(characterName);
        updateWorkspaceSummary();
        updateStageTitle();
    }

    public void shutdownAll() {
        if (headerRefreshTimeline != null) {
            headerRefreshTimeline.stop();
        }
        for (MainController controller : tabControllers.values()) {
            controller.stopUIUpdates();
        }
        tabControllers.clear();
        sessionTabs.clear();
        sessionManager.shutdownAll();
    }

    private Tab findTabByName(String characterName) {
        if (characterName == null) return null;
        return sessionTabs.get(characterName.toLowerCase());
    }

    @Override
    public void onSessionOpened(GameSession session) {
        Platform.runLater(() -> {
            updateWorkspaceSummary();
            if (rosterController != null) {
                rosterController.refreshRoster();
            }
        });
    }

    @Override
    public void onSessionClosed(GameSession session) {
        Platform.runLater(() -> {
            updateWorkspaceSummary();
            if (rosterController != null) {
                rosterController.refreshRoster();
            }
        });
    }

    @Override
    public void onSessionStateChanged(GameSession session) {
        Platform.runLater(() -> {
            updateTabPresentation(session);
            updateWorkspaceSummary();
            if (rosterController != null) {
                rosterController.refreshListCells();
            }
        });
    }

    private void showError(String title, String header, Throwable ex) {
        Platform.runLater(() -> {
            Alert alert = new Alert(Alert.AlertType.ERROR);
            alert.setTitle(title);
            alert.setHeaderText(header);
            alert.setContentText(ex != null ? ex.getMessage() : "");
            alert.showAndWait();
        });
    }
}
