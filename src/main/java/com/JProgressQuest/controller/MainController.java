package com.JProgressQuest.controller;

import com.JProgressQuest.model.Constants;
import com.JProgressQuest.model.Game;
import com.JProgressQuest.service.GameService;
import com.JProgressQuest.service.GameSessionManager;
import com.JProgressQuest.service.OnlineService;
import com.JProgressQuest.service.StorageService;
import com.JProgressQuest.util.StringUtils;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.beans.property.*;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.fxml.Initializable;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.GridPane;
import javafx.stage.Stage;
import javafx.stage.Modality;
import javafx.stage.FileChooser;
import javafx.util.Duration;
import javafx.util.Pair;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.IOException;
import java.net.URL;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Optional;
import java.util.Map;
import java.util.Objects;
import java.util.ResourceBundle;
import java.util.concurrent.CompletableFuture;

/**
 * Contrôleur principal pour l'interface de jeu.
 * Utilise les fonctionnalités modernes de JavaFX et les bindings pour une interface réactive.
 */
public class MainController implements Initializable {
    
    private static final Logger logger = LoggerFactory.getLogger(MainController.class);
    
    // Services injectés
    private final GameService gameService;
    private final StorageService storageService;
    
    // Stage principal
    private Stage stage;
    
    // === FXML Injections - Character Sheet ===
    @FXML private Label characterName;
    @FXML private Label characterRace;
    @FXML private Label characterClass;
    @FXML private Label characterLevel;
    
    @FXML private Label strStat;
    @FXML private Label conStat;
    @FXML private Label dexStat;
    @FXML private Label intStat;
    @FXML private Label wisStat;
    @FXML private Label chaStat;
    @FXML private Label hpMaxStat;
    @FXML private Label mpMaxStat;
    
    // === FXML Injections - Progress Bars ===
    @FXML private ProgressBar experienceBar;
    @FXML private Label experienceLabel;
    
    @FXML private ProgressBar encumbranceBar;
    @FXML private Label encumbranceLabel;
    
    @FXML private ProgressBar plotBar;
    @FXML private Label plotLabel;
    
    @FXML private ProgressBar questBar;
    @FXML private Label questLabel;
    
    @FXML private ProgressBar taskBar;
    @FXML private Label taskLabel;
    
    // === FXML Injections - Equipment ===
    @FXML private TableView<EquipmentEntry> equipmentTable;
    @FXML private TableColumn<EquipmentEntry, String> equipmentSlotColumn;
    @FXML private TableColumn<EquipmentEntry, String> equipmentItemColumn;
            
    // === FXML Injections - Inventory ===
    @FXML private TableView<InventoryEntry> inventoryTable;
    @FXML private TableColumn<InventoryEntry, String> inventoryItemColumn;
    @FXML private TableColumn<InventoryEntry, String> inventoryQuantityColumn;
    
    // === FXML Injections - Spells ===
    @FXML private TableView<SpellEntry> spellTable;
    @FXML private TableColumn<SpellEntry, String> spellNameColumn;
    @FXML private TableColumn<SpellEntry, String> spellLevelColumn;
    
    // === FXML Injections - Quests and Plots ===
    @FXML private ListView<String> questList;
    @FXML private ListView<String> plotList;
    
    // === FXML Injections - Controls ===
    @FXML private Button playPauseButton;
    @FXML private Button saveButton;
    @FXML private Button loadButton;
    @FXML private Button newGameButton;
    @FXML private Button rosterButton;
    @FXML private Button settingsButton;
    @FXML private MenuButton onlineMenuButton;
    @FXML private Separator onlineSeparator;
    @FXML private Label onlineStatusBadge;
    
    // === FXML Injections - Status ===
    @FXML private Label currentTaskLabel;
    @FXML private Label gameStatusLabel;
    
    // Properties JavaFX pour les bindings réactifs
    private final BooleanProperty gameRunning = new SimpleBooleanProperty(false);
    private final StringProperty currentTask = new SimpleStringProperty("En attente...");
    private final StringProperty gameStatus = new SimpleStringProperty("Prêt");
    
    // Collections observables pour les TableView et ListView
    private final ObservableList<EquipmentEntry> equipmentList = FXCollections.observableArrayList();
    private final ObservableList<InventoryEntry> inventoryList = FXCollections.observableArrayList();
    private final ObservableList<SpellEntry> spellList = FXCollections.observableArrayList();
    private final ObservableList<String> questsList = FXCollections.observableArrayList();
    private final ObservableList<String> plotsList = FXCollections.observableArrayList();
    
    // Timeline pour la mise à jour de l'interface
    private Timeline uiUpdateTimeline;
    
    // Jeu actuel et session multi-onglets
    private Game currentGame;
    private final OnlineService onlineService;
    private GameSessionManager.GameSession session;
    private GameSessionManager sessionManager;
    private WorkspaceController workspaceController;
    
    /**
     * Constructeur avec injection de dépendances
     */
    public MainController(GameService gameService, StorageService storageService) {
        this(gameService, storageService, new OnlineService());
    }

    public MainController(GameService gameService, StorageService storageService, OnlineService onlineService) {
        this.gameService = Objects.requireNonNull(gameService);
        this.storageService = Objects.requireNonNull(storageService);
        this.onlineService = Objects.requireNonNull(onlineService);
        
        // Configuration du listener d'événements de jeu
        this.gameService.setEventListener(this::handleGameEvent);
    }

    public MainController(GameSessionManager.GameSession session,
                          GameSessionManager sessionManager,
                          WorkspaceController workspaceController) {
        this(
            Objects.requireNonNull(session).getGameService(),
            Objects.requireNonNull(sessionManager).getStorageService(),
            sessionManager.getOnlineService()
        );
        this.session = session;
        this.sessionManager = sessionManager;
        this.workspaceController = workspaceController;
    }

    public GameSessionManager.GameSession getSession() {
        return session;
    }
    
    /**
     * Initialisation du contrôleur (appelée après injection FXML)
     */
    @Override
    public void initialize(URL location, ResourceBundle resources) {
        logger.info("Initialisation du contrôleur principal");
        
        // Configuration des tables et listes
        setupTables();
        
        // Configuration des bindings
        setupBindings();
        
        // Configuration des contrôles
        setupControls();
        
        // Démarrage du timer de mise à jour de l'interface
        startUIUpdateTimer();
    }
    
    /**
     * Configuration des TableView et ListView
     */
    private void setupTables() {
        // Configuration de la table d'équipement
        equipmentSlotColumn.setCellValueFactory(new PropertyValueFactory<>("slot"));
        equipmentItemColumn.setCellValueFactory(new PropertyValueFactory<>("item"));
        equipmentTable.setItems(equipmentList);
        // Augmenter la hauteur de la table d'équipement
        equipmentTable.setPrefHeight(300);
        
        // Configuration de la table d'inventaire  
        inventoryItemColumn.setCellValueFactory(new PropertyValueFactory<>("name"));
        inventoryQuantityColumn.setCellValueFactory(new PropertyValueFactory<>("quantity"));
        inventoryTable.setItems(inventoryList);
        // Réduire la hauteur de la table d'inventaire
        inventoryTable.setPrefHeight(150);

        // Configuration de la table de sorts
        spellNameColumn.setCellValueFactory(new PropertyValueFactory<>("name"));
        spellLevelColumn.setCellValueFactory(new PropertyValueFactory<>("level"));
        spellTable.setItems(spellList);
        
        // Configuration des listes
        questList.setItems(questsList);
        plotList.setItems(plotsList);
        
        // Style des tables pour un meilleur rendu
        equipmentTable.setRowFactory(tv -> {
            TableRow<EquipmentEntry> row = new TableRow<>();
            row.itemProperty().addListener((obs, oldItem, newItem) -> {
                if (newItem != null && !newItem.getItem().isEmpty()) {
                    row.getStyleClass().add("equipped-row");
                } else {
                    row.getStyleClass().remove("equipped-row");
                }
            });
            return row;
        });
    }
    
    /**
     * Configuration des bindings pour une interface réactive
     */
    private void setupBindings() {
        // Binding des labels de statut
        currentTaskLabel.textProperty().bind(currentTask);
        gameStatusLabel.textProperty().bind(gameStatus);
        
        // Binding du bouton play/pause
        playPauseButton.textProperty().bind(
            Bindings.when(gameRunning)
                .then("Pause")
                .otherwise("Play")
        );
        
        // Désactivation des contrôles pendant le chargement
        BooleanProperty loading = new SimpleBooleanProperty(false);
        saveButton.disableProperty().bind(loading);
        loadButton.disableProperty().bind(loading);
        newGameButton.disableProperty().bind(loading);
        rosterButton.disableProperty().bind(loading);
        
        logger.debug("Bindings configurés");
    }
    
    /**
     * Configuration des contrôles
     */
    private void setupControls() {
        // Tooltips pour une meilleure UX
        playPauseButton.setTooltip(new Tooltip("Démarre ou met en pause le jeu (P)"));
        saveButton.setTooltip(new Tooltip("Sauvegarde la partie en cours (Ctrl+S)"));
        loadButton.setTooltip(new Tooltip("Charge une partie sauvegardée (Ctrl+O)"));
        newGameButton.setTooltip(new Tooltip("Crée un nouveau personnage (Ctrl+N)"));
        
        // Configuration des barres de progression avec des couleurs
        setupProgressBars();
    }
    
    /**
     * Configuration des barres de progression
     */
    private void setupProgressBars() {
        // Styles CSS pour les barres de progression
        experienceBar.getStyleClass().add("experience-bar");
        encumbranceBar.getStyleClass().add("encumbrance-bar");
        plotBar.getStyleClass().add("plot-bar");
        questBar.getStyleClass().add("quest-bar");
        taskBar.getStyleClass().add("task-bar");
        
        // Initialisation des tooltips (sans binding car mis à jour manuellement)
        experienceBar.setTooltip(new Tooltip());
        encumbranceBar.setTooltip(new Tooltip());
        plotBar.setTooltip(new Tooltip());
        questBar.setTooltip(new Tooltip());
        taskBar.setTooltip(new Tooltip());
    }
    
    /**
     * Démarre le timer de mise à jour de l'interface
     */
    private void startUIUpdateTimer() {
        uiUpdateTimeline = new Timeline(new KeyFrame(Duration.millis(100), e -> updateUI()));
        uiUpdateTimeline.setCycleCount(Timeline.INDEFINITE);
        uiUpdateTimeline.play();
        
        logger.debug("Timer de mise à jour de l'interface démarré");
    }
    
    /**
     * Met à jour l'interface utilisateur de façon thread-safe avec un instantané du jeu.
     */
    private void updateUI() {
        if (currentGame == null) return;

        // Synchronise l'état Play/Pause avec le GameService dédié à ce personnage
        gameRunning.set(gameService.isGameRunning());

        String name;
        String race;
        String charClass;
        String level;
        boolean online;
        String realm;
        Map<String, Integer> statsSnapshot;
        ProgressBarSnapshot expSnap;
        ProgressBarSnapshot encSnap;
        ProgressBarSnapshot plotSnap;
        ProgressBarSnapshot questSnap;
        ProgressBarSnapshot taskSnap;
        String taskText;
        Map<String, String> equipSnapshot;
        List<Game.InventoryItem> invSnapshot;
        List<Game.SpellEntry> spellSnapshot;
        List<String> questsSnapshot;
        List<String> plotsSnapshot;

        synchronized (currentGame) {
            name = String.valueOf(currentGame.getTrait("Name"));
            race = String.valueOf(currentGame.getTrait("Race"));
            charClass = String.valueOf(currentGame.getTrait("Class"));
            level = String.valueOf(currentGame.getTrait("Level"));
            online = currentGame.isOnline();
            realm = (online && currentGame.getOnlineInfo() != null) ? currentGame.getOnlineInfo().getRealm() : null;

            statsSnapshot = new HashMap<>(currentGame.getStats());
            expSnap = ProgressBarSnapshot.from(currentGame.getExpBar());
            encSnap = ProgressBarSnapshot.from(currentGame.getEncumbranceBar());
            plotSnap = ProgressBarSnapshot.from(currentGame.getPlotBar());
            questSnap = ProgressBarSnapshot.from(currentGame.getQuestBar());
            taskSnap = ProgressBarSnapshot.from(currentGame.getTaskBar());
            taskText = currentGame.getCurrentTask();

            equipSnapshot = new HashMap<>(currentGame.getEquipment());
            invSnapshot = new ArrayList<>(currentGame.getInventory());
            spellSnapshot = new ArrayList<>(currentGame.getSpells());
            questsSnapshot = new ArrayList<>(currentGame.getQuests());
            plotsSnapshot = new ArrayList<>(currentGame.getPlots());
        }

        characterName.setText(name);
        characterRace.setText(race);
        characterClass.setText(charClass);
        characterLevel.setText(level);

        if (onlineStatusBadge != null) {
            if (online && realm != null) {
                onlineStatusBadge.setText("[" + realm + "]");
                onlineStatusBadge.setVisible(true);
            } else {
                onlineStatusBadge.setVisible(false);
            }
        }
        if (onlineMenuButton != null) {
            onlineMenuButton.setVisible(online);
            onlineMenuButton.setManaged(online);
        }
        if (onlineSeparator != null) {
            onlineSeparator.setVisible(online);
            onlineSeparator.setManaged(online);
        }

        strStat.setText(String.valueOf(statsSnapshot.getOrDefault("STR", 0)));
        conStat.setText(String.valueOf(statsSnapshot.getOrDefault("CON", 0)));
        dexStat.setText(String.valueOf(statsSnapshot.getOrDefault("DEX", 0)));
        intStat.setText(String.valueOf(statsSnapshot.getOrDefault("INT", 0)));
        wisStat.setText(String.valueOf(statsSnapshot.getOrDefault("WIS", 0)));
        chaStat.setText(String.valueOf(statsSnapshot.getOrDefault("CHA", 0)));
        hpMaxStat.setText(String.valueOf(statsSnapshot.getOrDefault("HP Max", 0)));
        mpMaxStat.setText(String.valueOf(statsSnapshot.getOrDefault("MP Max", 0)));

        updateProgressBar(experienceBar, experienceLabel, expSnap, "XP needed for next level");
        updateProgressBar(encumbranceBar, encumbranceLabel, encSnap, "cubits");
        updateProgressBar(plotBar, plotLabel, plotSnap, "remaining");
        updateProgressBar(questBar, questLabel, questSnap, "% complete");
        updateProgressBar(taskBar, taskLabel, taskSnap, "% complete");
        currentTask.set(taskText);

        equipmentList.setAll(equipSnapshot.entrySet().stream()
            .map(e -> new EquipmentEntry(e.getKey(), e.getValue()))
            .toList());
        inventoryList.setAll(invSnapshot.stream()
            .map(item -> new InventoryEntry(item.name(), item.quantity()))
            .toList());
        spellList.setAll(spellSnapshot.stream()
            .map(spell -> new SpellEntry(spell.name(), spell.level()))
            .toList());
        questsList.setAll(questsSnapshot);
        plotsList.setAll(plotsSnapshot);
    }

    private record ProgressBarSnapshot(int position, int max, int percent, int remaining) {
        static ProgressBarSnapshot from(Game.ProgressBarState state) {
            if (state == null) return new ProgressBarSnapshot(0, 1, 0, 1);
            return new ProgressBarSnapshot(state.getPosition(), state.getMax(), state.getPercent(), state.getRemaining());
        }
    }

    /**
     * Lie ce contrôleur à une session de jeu dédiée.
     */
    public void bindSession(GameSessionManager.GameSession session) {
        this.session = session;
        this.currentGame = session.getGame();
        this.gameRunning.set(session.isRunning());
        updateUI();
        if (session.isRunning()) {
            String threadInfo = gameService.getThreadName() != null ? " (" + gameService.getThreadName() + ")" : "";
            gameStatus.set("En cours" + threadInfo);
        } else {
            gameStatus.set("Prêt pour : " + currentGame.getTrait("Name"));
        }

        if (currentGame.isOnline() && currentGame.getElapsedTime() == 0) {
            onlineService.brag(currentGame, "s", false);
        }
    }

    /**
     * Définit le jeu en cours et met à jour l'interface.
     */
    public void setCurrentGame(Game game) {
        this.currentGame = game;
        updateUI();
        gameStatus.set("Prêt pour : " + game.getTrait("Name"));

        if (stage != null && workspaceController == null) {
            stage.setTitle("JProgressQuest - " + game.getDisplaySaveName());
        }

        // Si le personnage est en ligne et commence son aventure (elapsed == 0), envoi du trigger 's'
        if (game.isOnline() && game.getElapsedTime() == 0) {
            onlineService.brag(game, "s", false);
        }
    }
    
    /**
     * Utilitaire pour mettre à jour une barre de progression
     */
    private void updateProgressBar(ProgressBar bar, Label label,
                                 ProgressBarSnapshot state, String unit) {
        if (bar == null || label == null || state == null) {
            return;
        }

        if (state.max() > 0) {
            double progress = (double) state.position() / state.max();
            bar.setProgress(progress);
            
            // Création du template pour l'affichage
            Map<String, Object> templateData = Map.of(
                "position", state.position(),
                "max", state.max(),
                "percent", state.percent(),
                "remaining", state.remaining(),
                "time", StringUtils.formatTime(state.remaining() / 1000)
            );

            String labelText = StringUtils.applyTemplate(
                "$position/$max ($percent%)", templateData);
            label.setText(labelText);

            if (bar.getTooltip() != null) {
                String tooltipText = StringUtils.applyTemplate(
                    "$remaining " + unit + " ($time remaining)", templateData);
                bar.getTooltip().setText(tooltipText);
            }
        }
    }
    
    // === Event Handlers ===
    
    /**
     * Gère le clic sur le bouton Play/Pause
     */
    @FXML
    private void handlePlayPauseAction() {
        if (currentGame == null) {
            showInfoAlert("Aucun jeu", "Veuillez charger ou créer un nouveau jeu.");
            return;
        }
        
        if (session != null) {
            boolean nowRunning = session.togglePlayPause();
            gameRunning.set(nowRunning);
            String threadInfo = gameService.getThreadName() != null ? " (" + gameService.getThreadName() + ")" : "";
            gameStatus.set(nowRunning ? "En cours" + threadInfo : "En pause");
            logger.info("Jeu {} : {}", currentGame.getTrait("Name"), nowRunning ? "démarré" : "mis en pause");
            return;
        }

        if (gameService.isGameRunning()) {
            gameService.stopGame();
            gameRunning.set(false);
            gameStatus.set("En pause");
            logger.info("Jeu mis en pause");
        } else {
            gameService.startGame(currentGame);
            gameRunning.set(true);
            gameStatus.set("En cours");
            logger.info("Jeu démarré");
        }
    }
    
    /**
     * Gère la sauvegarde
     */
    @FXML
    private void handleSaveAction() {
        if (currentGame == null) {
            showInfoAlert("Aucun jeu", "Aucun jeu à sauvegarder.");
            return;
        }
        
        // Sauvegarde asynchrone pour ne pas bloquer l'UI
        Task<Void> saveTask = new Task<Void>() {
            @Override
            protected Void call() throws Exception {
                updateMessage("Sauvegarde en cours...");
                storageService.saveGame(currentGame);
                return null;
            }
            
            @Override
            protected void succeeded() {
                Platform.runLater(() -> {
                    gameStatus.set("Jeu sauvegardé");
                    showInfoAlert("Sauvegarde", "Jeu sauvegardé avec succès.");
                });
            }
            
            @Override
            protected void failed() {
                Platform.runLater(() -> {
                    Throwable exception = getException();
                    logger.error("Erreur de sauvegarde", exception);
                    showErrorAlert("Erreur de sauvegarde", 
                                 "Impossible de sauvegarder le jeu.", exception);
                });
            }
        };
        
        // Binding du statut avec le progrès de la tâche
        gameStatus.bind(saveTask.messageProperty());
        saveTask.setOnSucceeded(e -> gameStatus.unbind());
        saveTask.setOnFailed(e -> gameStatus.unbind());
        
        // Exécution en arrière-plan
        Thread saveThread = new Thread(saveTask);
        saveThread.setDaemon(true);
        saveThread.start();
    }
    
    /**
     * Gère le chargement d'un jeu (ouvre dans un nouvel onglet parallèle sans stopper la partie actuelle)
     */
    @FXML
    private void handleLoadAction() {
        showGameSelectionDialog().ifPresent(name -> {
            if (workspaceController != null) {
                workspaceController.openCharacter(name, true, true);
            } else {
                loadGame(name);
            }
        });
    }
    
    /**
     * Gère la création d'un nouveau jeu alors que d'autres jeux tournent déjà en parallèle
     */
    @FXML
    private void handleNewGameAction() {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/new-character-view.fxml"));
            Stage dialogStage = new Stage();
            dialogStage.setTitle("Nouveau Personnage");
            dialogStage.initModality(Modality.WINDOW_MODAL);
            dialogStage.initOwner(stage);
            
            Scene scene = new Scene(loader.load());
            dialogStage.setScene(scene);

            NewCharacterController controller = loader.getController();
            GameService creationService = (sessionManager != null)
                ? sessionManager.getCharacterCreationService()
                : gameService;
            controller.setGameService(creationService);
            controller.setOnlineService(onlineService);
            controller.setSessionManager(sessionManager);
            controller.setDialogStage(dialogStage);

            dialogStage.showAndWait();

            Game newGame = controller.getNewGame();
            if (newGame != null) {
                if (workspaceController != null) {
                    workspaceController.createAndOpenCharacter(newGame, true);
                    logger.info("Nouveau jeu démarré en parallèle avec : {}", newGame.getTrait("Name"));
                } else {
                    if (gameService.isGameRunning()) {
                        gameService.stopGame();
                        gameRunning.set(false);
                    }
                    storageService.saveGame(newGame);
                    setCurrentGame(newGame);
                    logger.info("Nouveau jeu démarré avec : {}", newGame.getTrait("Name"));
                }
            }
        } catch (IOException e) {
            logger.error("Erreur lors de l'ouverture de la création de personnage", e);
            showErrorAlert("Erreur", "Impossible d'ouvrir l'écran de création de personnage.", e);
        }
    }

    /**
     * Gère l'importation d'un fichier .pqw externe
     */
    @FXML
    private void handleImportPqwAction() {
        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle("Importer un personnage Progress Quest (.pqw)");
        fileChooser.getExtensionFilters().add(
            new FileChooser.ExtensionFilter("Fichiers Progress Quest", "*.pqw")
        );

        File selectedFile = fileChooser.showOpenDialog(stage);
        if (selectedFile != null) {
            try {
                Game imported = storageService.importPqwFile(selectedFile.toPath());
                if (workspaceController != null) {
                    workspaceController.createAndOpenCharacter(imported, true);
                } else {
                    setCurrentGame(imported);
                }
                showInfoAlert("Importation réussie", 
                    "Le personnage '" + imported.getTrait("Name") + "' a été importé et ajouté au roster.");
            } catch (Exception e) {
                logger.error("Erreur lors de l'importation du fichier .pqw", e);
                showErrorAlert("Erreur d'importation", "Impossible de lire ou de convertir le fichier .pqw.", e);
            }
        }
    }

    /**
     * Gère l'affichage des paramètres
     */
    @FXML
    private void handleSettingsAction() {
        // Crée un dialogue personnalisé pour les paramètres
        try {
            Dialog<Pair<String, GameService.GameSpeed>> dialog = new Dialog<>();
            dialog.setTitle("Paramètres");
            dialog.setHeaderText("Réglez les paramètres de l'application.");

            // Ajout des boutons
            ButtonType applyButtonType = new ButtonType("Appliquer", ButtonBar.ButtonData.OK_DONE);
            dialog.getDialogPane().getButtonTypes().addAll(applyButtonType, ButtonType.CANCEL);

            // Création de la grille pour les contrôles
            GridPane grid = new GridPane();
            grid.setHgap(10);
            grid.setVgap(10);
            grid.setPadding(new Insets(20, 150, 10, 10));

            // Contrôle du niveau de log
            ch.qos.logback.classic.LoggerContext loggerContext = (ch.qos.logback.classic.LoggerContext) org.slf4j.LoggerFactory.getILoggerFactory();
            ch.qos.logback.classic.Logger appLogger = loggerContext.getLogger("com.JProgressQuest");
            ch.qos.logback.classic.Level currentLevel = appLogger.getEffectiveLevel();
            String defaultLogChoice = (currentLevel != null) ? currentLevel.toString() : "WARN";
            ChoiceBox<String> logLevelBox = new ChoiceBox<>(FXCollections.observableArrayList("TRACE", "DEBUG", "INFO", "WARN", "ERROR"));
            logLevelBox.setValue(defaultLogChoice);

            // Contrôle de la vitesse du jeu
            ChoiceBox<GameService.GameSpeed> gameSpeedBox = new ChoiceBox<>(FXCollections.observableArrayList(GameService.GameSpeed.values()));
            gameSpeedBox.setValue(gameService.getGameSpeed());
            CheckBox applyAllBox = new CheckBox("Appliquer la vitesse à tous les personnages");
            applyAllBox.setSelected(false);

            grid.add(new Label("Niveau de Log:"), 0, 0);
            grid.add(logLevelBox, 1, 0);
            grid.add(new Label("Vitesse du jeu:"), 0, 1);
            grid.add(gameSpeedBox, 1, 1);
            if (sessionManager != null) {
                grid.add(applyAllBox, 0, 2, 2, 1);
            }

            dialog.getDialogPane().setContent(grid);

            // Conversion du résultat en une paire de valeurs
            dialog.setResultConverter(dialogButton -> {
                if (dialogButton == applyButtonType) {
                    return new Pair<>(logLevelBox.getValue(), gameSpeedBox.getValue());
                }
                return null;
            });

            Optional<Pair<String, GameService.GameSpeed>> result = dialog.showAndWait();

            result.ifPresent(settings -> {
                // Appliquer le niveau de log
                ch.qos.logback.classic.Level newLevel = ch.qos.logback.classic.Level.toLevel(settings.getKey());
                if (appLogger.getLevel() != newLevel) {
                    appLogger.setLevel(newLevel);
                    logger.info("Niveau de log modifié vers: {}", newLevel);
                }

                // Appliquer la vitesse du jeu
                if (sessionManager != null && applyAllBox.isSelected()) {
                    sessionManager.setGameSpeedForAll(settings.getValue());
                } else {
                    gameService.setGameSpeed(settings.getValue());
                }
            });
        } catch (ClassCastException e) {
            logger.warn("Impossible de changer le niveau de log : Logback n'est pas l'implémentation sous-jacente.");
            showInfoAlert("Paramètres", "Impossible de changer la configuration de log (Logback requis).");
        }
    }
    
    /**
     * Gère le retour au roster (bascule d'onglet sans stopper les jeux en cours)
     */
    @FXML
    private void handleBackToRosterAction() {
        if (workspaceController != null) {
            workspaceController.showRosterTab();
            return;
        }

        // Arrêt propre du jeu actuel si utilisé hors WorkspaceController
        if (gameService.isGameRunning()) {
            gameService.stopGame();
            gameRunning.set(false);
        }

        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/roster-view.fxml"));
            loader.setControllerFactory(type -> {
                if (type == RosterController.class) return new RosterController(gameService, storageService, onlineService);
                return null;
            });
            
            Scene scene = new Scene(loader.load());
            RosterController controller = loader.getController();
            controller.setStage(stage);
            
            URL css = getClass().getResource("/css/application.css");
            if (css != null) scene.getStylesheets().add(css.toExternalForm());
            
            stage.setScene(scene);
            logger.info("Retour au menu principal (Roster)");
        } catch (IOException e) {
            logger.error("Erreur lors du retour au roster", e);
            showErrorAlert("Erreur", "Impossible de revenir au menu principal.", e);
        }
    }
    
    // === Méthodes utilitaires ===
    
    /**
     * Charge un jeu sélectionné
     */
    private void loadGame(String characterName) {
        // Chargement asynchrone
        CompletableFuture
            .supplyAsync(() -> {
                try {
                    return storageService.loadGame(characterName);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            })
            .thenAcceptAsync(game -> Platform.runLater(() -> {
                currentGame = game;
                gameStatus.set("Jeu chargé: " + characterName);
                updateUI();
                logger.info("Jeu chargé: {}", characterName);
            }))
            .exceptionally(throwable -> {
                Platform.runLater(() -> {
                    logger.error("Erreur de chargement", throwable);
                    showErrorAlert("Erreur de chargement", 
                                 "Impossible de charger le jeu: " + characterName, 
                                 (Exception) throwable.getCause());
                });
                return null;
            });
    }
    
    /**
     * Démarre un nouveau jeu avec les paramètres donnés
     */
    private void startNewGame(CharacterCreationData data) {
        currentGame = gameService.createNewCharacter(data.name(), data.race(), data.characterClass());
        gameStatus.set("Nouveau jeu créé: " + data.name());
        updateUI();
        logger.info("Nouveau jeu créé: {}", data.name());
    }
    
    /**
     * Gère les événements de jeu
     */
    private void handleGameEvent(Constants.GameEvent event) {
        Platform.runLater(() -> {
            switch (event) {
                case Constants.GameEvent.LevelUp levelUp -> {
                    gameStatus.set("Niveau " + levelUp.newLevel() + " atteint!");
                    if (currentGame != null && currentGame.isOnline()) {
                        onlineService.brag(currentGame, "l", false);
                    }
                }
                case Constants.GameEvent.ActComplete actComplete -> {
                    gameStatus.set("Acte " + actComplete.newAct() + " terminé!");
                    if (currentGame != null && currentGame.isOnline()) {
                        onlineService.brag(currentGame, "a", false);
                    }
                }
                case Constants.GameEvent.QuestComplete questComplete -> {
                    gameStatus.set("Quête terminée: " + questComplete.questName());
                }
                case Constants.GameEvent.ItemFound itemFound -> {
                    gameStatus.set("Objet trouvé: " + itemFound.itemName());
                }
                case Constants.GameEvent.EquipmentBought equipmentBought -> {
                    gameStatus.set(String.format("Achat: %s (%d or) sur %s", equipmentBought.itemName(), equipmentBought.cost(), equipmentBought.slot()));
                }
            }
        });
    }
    
    /**
     * Affiche un dialogue de sélection de jeu
     */
    private java.util.Optional<String> showGameSelectionDialog() {
        try {
            var games = storageService.listGames();
            
            if (games.isEmpty()) {
                showInfoAlert("Aucun jeu", "Aucun jeu sauvegardé trouvé.");
                return java.util.Optional.empty();
            }
            
            ChoiceDialog<StorageService.GameSummary> dialog = new ChoiceDialog<>(games.get(0), games);
            dialog.setTitle("Charger un jeu");
            dialog.setHeaderText("Sélectionnez un jeu à charger:");
            dialog.setContentText("Jeu:");
            
            // Configuration de l'affichage des éléments
            dialog.getDialogPane().lookup(".combo-box").setStyle("-fx-pref-width: 300px;");
            
            return dialog.showAndWait().map(StorageService.GameSummary::name);
            
        } catch (Exception e) {
            logger.error("Erreur lors de la récupération des jeux", e);
            showErrorAlert("Erreur", "Impossible de récupérer la liste des jeux.", e);
            return java.util.Optional.empty();
        }
    }
    
    /**
     * Affiche un dialogue de création de personnage
     */
    private java.util.Optional<CharacterCreationData> showCharacterCreationDialog() {
        // TODO: Implémenter un dialogue complet de création de personnage
        // Pour l'instant, utilise des dialogues simples
        
        TextInputDialog nameDialog = new TextInputDialog("Héros");
        nameDialog.setTitle("Nouveau personnage");
        nameDialog.setHeaderText("Création d'un nouveau personnage");
        nameDialog.setContentText("Nom du personnage:");
        
        return nameDialog.showAndWait().map(name -> 
            new CharacterCreationData(name, "Human", "Fighter") // Valeurs par défaut
        );
    }
    
    /**
     * Affiche une alerte d'information
     */
    private void showInfoAlert(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }
    
    /**
     * Affiche une alerte d'erreur
     */
    private void showErrorAlert(String title, String message, Throwable exception) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle(title);
        alert.setHeaderText(message);
        
        if (exception != null) {
            alert.setContentText(exception.getMessage());
            
            // Détails de l'exception
            TextArea textArea = new TextArea(getStackTrace(exception));
            textArea.setEditable(false);
            textArea.setWrapText(true);
            textArea.setMaxWidth(Double.MAX_VALUE);
            textArea.setMaxHeight(Double.MAX_VALUE);
            
            alert.getDialogPane().setExpandableContent(new ScrollPane(textArea));
        }
        
        alert.showAndWait();
    }
    
    private String getStackTrace(Throwable e) {
        var sw = new java.io.StringWriter();
        var pw = new java.io.PrintWriter(sw);
        e.printStackTrace(pw);
        return sw.toString();
    }
    
    // === Records pour les données d'affichage ===
    
    /**
     * Record pour les entrées d'équipement dans la TableView
     */
    public record EquipmentEntry(String slot, String item) {
        public String getSlot() { return slot; }
        public String getItem() { return item; }
    }
    
    /**
     * Record pour les entrées d'inventaire dans la TableView
     */
    public record InventoryEntry(String name, Integer quantity) {
        public String getName() { return name; }
        public Integer getQuantity() { return quantity; }
    }
    
    /**
     * Record pour les entrées de sorts dans la TableView
     */
    public record SpellEntry(String name, String level) {
        public String getName() { return name; }
        public String getLevel() { return level; }
    }
    
    /**
     * Record pour les données de création de personnage
     */
    public record CharacterCreationData(String name, String race, String characterClass) {}
    
    // === Setters pour l'injection ===
    
    public void setStage(Stage stage) {
        this.stage = stage;
    }
    
    /**
     * Configuration des raccourcis clavier
     */
    public void setupKeyboardShortcuts() {
        if (stage != null && stage.getScene() != null) {
            stage.getScene().setOnKeyPressed(this::handleKeyEvent);
        }
    }

    /**
     * Traite un événement clavier destiné à ce contrôleur de jeu.
     */
    public void handleKeyEvent(KeyEvent event) {
        if (event == null) return;
        if (stage != null && stage.getScene() != null && stage.getScene().getFocusOwner() instanceof TextInputControl && !event.isControlDown()) {
            return;
        }
        switch (event.getCode()) {
            case P -> {
                if (!event.isControlDown()) {
                    handlePlayPauseAction();
                    event.consume();
                }
            }
            case S -> {
                if (event.isControlDown()) {
                    handleSaveAction();
                    event.consume();
                }
            }
            case O -> {
                if (event.isControlDown()) {
                    handleLoadAction();
                    event.consume();
                }
            }
            case N -> {
                if (event.isControlDown()) {
                    handleNewGameAction();
                    event.consume();
                }
            }
            case D -> {
                if (!event.isControlDown()) {
                    showDnaPopup();
                    event.consume();
                }
            }
            case B -> {
                if (currentGame != null && currentGame.isOnline()) {
                    handleBragAction();
                    event.consume();
                }
            }
            case M -> {
                if (currentGame != null && currentGame.isOnline()) {
                    handleMottoAction();
                    event.consume();
                }
            }
            case G -> {
                if (currentGame != null && currentGame.isOnline()) {
                    handleGuildAction();
                    event.consume();
                }
            }
        }
    }

    /**
     * Action pour envoyer un rapport de vantardise (Brag) et ouvrir la fiche web.
     */
    @FXML
    public void handleBragAction() {
        if (currentGame == null || !currentGame.isOnline()) return;
        onlineService.brag(currentGame, "b", true).thenAccept(result -> Platform.runLater(() -> {
            if (result.reportMessage() != null) {
                showInfoAlert("Message du serveur", result.reportMessage());
            } else if (!result.success() && result.errorMessage() != null) {
                showErrorAlert("Erreur en ligne", result.errorMessage(), null);
            }
        }));
    }

    /**
     * Action pour définir ou modifier la devise (Motto) du héros.
     */
    @FXML
    public void handleMottoAction() {
        if (currentGame == null || !currentGame.isOnline()) return;
        TextInputDialog dialog = new TextInputDialog(currentGame.getMotto() != null ? currentGame.getMotto() : "");
        dialog.setTitle("Devise / Motto");
        dialog.setHeaderText("Déclarez votre devise pour le Hall of Fame !");
        dialog.setContentText("Votre devise :");

        Optional<String> result = dialog.showAndWait();
        result.ifPresent(motto -> {
            currentGame.setMotto(motto);
            try {
                storageService.saveGame(currentGame);
            } catch (IOException e) {
                logger.error("Erreur lors de la sauvegarde de la devise", e);
            }
            onlineService.brag(currentGame, "m", true);
        });
    }

    /**
     * Action pour rejoindre ou changer de guilde.
     */
    @FXML
    public void handleGuildAction() {
        if (currentGame == null || !currentGame.isOnline()) return;
        TextInputDialog dialog = new TextInputDialog(currentGame.getGuild() != null ? currentGame.getGuild() : "");
        dialog.setTitle("Choisir une Guilde");
        dialog.setHeaderText("Choisissez une guilde.\n\nAssurez-vous de bien comprendre les règles avant d'en rejoindre une (http://progressquest.com/guilds.php)");
        dialog.setContentText("Nom de la guilde :");

        Optional<String> result = dialog.showAndWait();
        result.ifPresent(guild -> {
            onlineService.guildify(currentGame, guild).thenAccept(res -> Platform.runLater(() -> {
                if (res.message() != null && !res.message().isEmpty()) {
                    showInfoAlert("Information de guilde", res.message());
                } else if (!res.success() && res.errorMessage() != null) {
                    showErrorAlert("Erreur de guilde", res.errorMessage(), null);
                }
            }));
        });
    }

    /**
     * Ouvre la fiche en ligne du personnage sur le site web.
     */
    @FXML
    public void handleViewOnlinePage() {
        if (currentGame == null || !currentGame.isOnline()) return;
        onlineService.openCharacterPage(currentGame);
    }
    
    /**
     * Affiche une popup avec la séquence ADN (triplets) du personnage.
     */
    private void showDnaPopup() {
        if (currentGame == null) return;

        String dnaRaw = java.util.Arrays.toString(currentGame.getDnaSequence());
        String dnaString = StringUtils.toDna(dnaRaw);

        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle("Séquence Génétique");
        alert.setHeaderText("Génome de " + currentGame.getTrait("Name"));
        alert.setContentText("Voici la structure ADN unique de votre héros :\n\n" + dnaString);
        
        alert.showAndWait();
    }

    /**
     * Arrête uniquement le timer de rafraîchissement UI de cet onglet.
     */
    public void stopUIUpdates() {
        if (uiUpdateTimeline != null) {
            uiUpdateTimeline.stop();
        }
    }

    /**
     * Nettoyage des ressources lors de la fermeture
     */
    public void cleanup() {
        stopUIUpdates();
        if (workspaceController == null && gameService.isGameRunning()) {
            gameService.stopGame();
        }
    }
}
