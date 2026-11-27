package com.JProgressQuest.controller;

import com.JProgressQuest.model.Game;
import com.JProgressQuest.service.GameService;
import com.JProgressQuest.service.GameSessionManager;
import com.JProgressQuest.service.OnlineService;
import com.JProgressQuest.service.StorageService;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.fxml.Initializable;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.stage.FileChooser;
import javafx.stage.Modality;
import javafx.stage.Stage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.IOException;
import java.net.URL;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.ResourceBundle;

/**
 * Contrôleur pour l'écran de gestion des personnages (Roster).
 * Permet de charger un ou plusieurs personnages en parallèle, d'en créer ou d'en importer.
 */
public class RosterController implements Initializable {

    private static final Logger logger = LoggerFactory.getLogger(RosterController.class);

    private final GameService gameService;
    private final StorageService storageService;
    private final OnlineService onlineService;
    private final GameSessionManager sessionManager;
    private final WorkspaceController workspaceController;
    private Stage stage;

    @FXML private ListView<StorageService.GameSummary> characterListView;
    @FXML private Button playButton;
    @FXML private Button deleteButton;
    @FXML private Button viewOnlineButton;

    public RosterController(GameService gameService, StorageService storageService) {
        this(gameService, storageService, new OnlineService(), null, null);
    }

    public RosterController(GameService gameService, StorageService storageService, OnlineService onlineService) {
        this(gameService, storageService, onlineService, null, null);
    }

    public RosterController(GameSessionManager sessionManager, WorkspaceController workspaceController) {
        this(
            Objects.requireNonNull(sessionManager).getCharacterCreationService(),
            sessionManager.getStorageService(),
            sessionManager.getOnlineService(),
            sessionManager,
            workspaceController
        );
    }

    private RosterController(GameService gameService, StorageService storageService,
                             OnlineService onlineService, GameSessionManager sessionManager,
                             WorkspaceController workspaceController) {
        this.gameService = Objects.requireNonNull(gameService);
        this.storageService = Objects.requireNonNull(storageService);
        this.onlineService = Objects.requireNonNull(onlineService);
        this.sessionManager = sessionManager;
        this.workspaceController = workspaceController;
    }

    public void setStage(Stage stage) {
        this.stage = stage;
    }

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        setupListView();
        loadCharacters();

        // Activation conditionnelle des boutons selon la sélection
        playButton.disableProperty().bind(characterListView.getSelectionModel().selectedItemProperty().isNull());
        deleteButton.disableProperty().bind(characterListView.getSelectionModel().selectedItemProperty().isNull());
        if (viewOnlineButton != null) {
            viewOnlineButton.disableProperty().bind(
                javafx.beans.binding.Bindings.createBooleanBinding(
                    () -> {
                        StorageService.GameSummary sel = characterListView.getSelectionModel().getSelectedItem();
                        return sel == null || !sel.online();
                    },
                    characterListView.getSelectionModel().selectedItemProperty()
                )
            );
        }
    }

    private void setupListView() {
        characterListView.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);

        characterListView.setCellFactory(lv -> {
            ListCell<StorageService.GameSummary> cell = new ListCell<>() {
                @Override
                protected void updateItem(StorageService.GameSummary item, boolean empty) {
                    super.updateItem(item, empty);
                    if (empty || item == null) {
                        setText(null);
                        setStyle("");
                    } else {
                        Optional<GameSessionManager.GameSession> activeOpt =
                            sessionManager != null ? sessionManager.getSession(item.name()) : Optional.empty();

                        String displayText;
                        if (activeOpt.isPresent()) {
                            GameSessionManager.GameSession active = activeOpt.get();
                            Game activeGame = active.getGame();
                            int liveLevel;
                            synchronized (activeGame) {
                                Object lvlObj = activeGame.getTrait("Level");
                                liveLevel = (lvlObj instanceof Integer) ? (Integer) lvlObj : item.level();
                            }
                            String statusPrefix = active.isRunning() ? "▶ [En cours] " : "⏸ [En pause] ";
                            String base = String.format("%s (Level %d %s %s)",
                                item.name(), liveLevel, item.race(), item.characterClass());
                            if (item.online() && item.realm() != null && !item.realm().isEmpty()) {
                                base += " [" + item.realm() + "]";
                            }
                            displayText = statusPrefix + base + " - " + item.getFormattedLastSaved();
                        } else {
                            displayText = item.getDisplayName() + " - " + item.getFormattedLastSaved();
                        }

                        if (item.motto() != null && !item.motto().isEmpty()) {
                            displayText += " (\"" + item.motto() + "\")";
                        }
                        setText(displayText);

                        if (activeOpt.isPresent()) {
                            if (activeOpt.get().isRunning()) {
                                setStyle("-fx-text-fill: #2ecc71; -fx-font-weight: bold;");
                            } else {
                                setStyle("-fx-text-fill: #f39c12; -fx-font-weight: bold;");
                            }
                        } else if (item.online()) {
                            setStyle("-fx-text-fill: #5dade2; -fx-font-weight: bold;");
                        } else {
                            setStyle("");
                        }
                    }
                }
            };

            cell.setOnMouseClicked(event -> {
                if (event.getClickCount() == 2 && !cell.isEmpty()) {
                    StorageService.GameSummary clicked = cell.getItem();
                    if (clicked != null && workspaceController != null) {
                        workspaceController.openCharacter(clicked.name(), true, true);
                    }
                }
            });

            return cell;
        });
    }

    private void loadCharacters() {
        try {
            ObservableList<StorageService.GameSummary> games = FXCollections.observableArrayList(storageService.listGames());
            characterListView.setItems(games);
        } catch (IOException e) {
            logger.error("Erreur lors du chargement du roster", e);
        }
    }

    public void refreshRoster() {
        loadCharacters();
    }

    public void refreshListCells() {
        if (characterListView != null) {
            characterListView.refresh();
        }
    }

    @FXML
    private void handlePlay() {
        List<StorageService.GameSummary> selectedItems = List.copyOf(characterListView.getSelectionModel().getSelectedItems());
        if (selectedItems.isEmpty()) {
            return;
        }

        if (workspaceController != null) {
            List<String> names = selectedItems.stream()
                .map(StorageService.GameSummary::name)
                .toList();
            workspaceController.openCharacters(names, true);
            return;
        }

        // Fallback mode mono-fenêtre si utilisé hors WorkspaceController
        StorageService.GameSummary selected = selectedItems.get(0);
        try {
            Game game = storageService.loadGame(selected.name());
            switchToMainView(game);
        } catch (IOException e) {
            logger.error("Erreur de chargement", e);
        }
    }

    @FXML
    private void handleNewGame() {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/new-character-view.fxml"));
            Stage dialogStage = new Stage();
            dialogStage.setTitle("Nouveau Personnage");
            dialogStage.initModality(Modality.WINDOW_MODAL);
            dialogStage.initOwner(stage);

            Scene scene = new Scene(loader.load());
            dialogStage.setScene(scene);

            NewCharacterController controller = loader.getController();
            controller.setGameService(gameService);
            controller.setOnlineService(onlineService);
            controller.setSessionManager(sessionManager);
            controller.setDialogStage(dialogStage);

            dialogStage.showAndWait();

            Game newGame = controller.getNewGame();
            if (newGame != null) {
                if (workspaceController != null) {
                    workspaceController.createAndOpenCharacter(newGame, true);
                } else {
                    storageService.saveGame(newGame);
                    switchToMainView(newGame);
                }
            }
        } catch (IOException e) {
            logger.error("Erreur lors de l'ouverture de la création de personnage", e);
            showAlert("Erreur", "Impossible d'ouvrir l'écran de création de personnage.");
        }
    }

    @FXML
    private void handleViewOnline() {
        StorageService.GameSummary selected = characterListView.getSelectionModel().getSelectedItem();
        if (selected != null && selected.online()) {
            onlineService.openCharacterPage(selected.name(), selected.realm(), null);
        }
    }

    @FXML
    private void handleImport() {
        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle("Importer une sauvegarde JSON");
        fileChooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("JSON", "*.json"));
        File file = fileChooser.showOpenDialog(stage);

        if (file != null) {
            try {
                Game imported = storageService.importGame(file.toPath());
                storageService.saveGame(imported);
                loadCharacters();
                showAlert("Importation", "Personnage importé avec succès : " + imported.getTrait("Name"));
            } catch (IOException e) {
                logger.error("Erreur d'importation", e);
            }
        }
    }

    @FXML
    private void handleImportPqw() {
        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle("Importer un personnage Progress Quest (.pqw)");
        fileChooser.getExtensionFilters().add(
            new FileChooser.ExtensionFilter("Fichiers Progress Quest", "*.pqw")
        );
        File file = fileChooser.showOpenDialog(stage);
        if (file != null) {
            try {
                Game imported = storageService.importPqwFile(file.toPath());
                loadCharacters();
                showAlert("Importation", "Personnage .pqw importé avec succès : " + imported.getTrait("Name"));
            } catch (IOException e) {
                logger.error("Erreur d'importation .pqw", e);
                showAlert("Erreur d'importation", "Impossible d'importer le fichier .pqw.");
            }
        }
    }

    @FXML
    private void handleDelete() {
        StorageService.GameSummary selected = characterListView.getSelectionModel().getSelectedItem();
        if (selected != null) {
            boolean isOpen = sessionManager != null && sessionManager.hasSession(selected.name());
            String message = isOpen
                ? "Le personnage " + selected.name() + " est actuellement ouvert. Arrêter sa session et le supprimer ?"
                : "Supprimer " + selected.name() + " ?";
            Alert alert = new Alert(Alert.AlertType.CONFIRMATION, message, ButtonType.YES, ButtonType.NO);
            alert.showAndWait().ifPresent(response -> {
                if (response == ButtonType.YES) {
                    try {
                        if (isOpen && workspaceController != null) {
                            workspaceController.closeSessionTabIfOpen(selected.name());
                        }
                        storageService.deleteGame(selected.name());
                        loadCharacters();
                    } catch (IOException e) {
                        logger.error("Erreur de suppression", e);
                    }
                }
            });
        }
    }

    private void switchToMainView(Game game) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/main-view.fxml"));
            loader.setControllerFactory(type -> {
                if (type == MainController.class) return new MainController(gameService, storageService, onlineService);
                return null;
            });

            Scene scene = new Scene(loader.load());
            MainController controller = loader.getController();
            controller.setStage(stage);
            controller.setCurrentGame(game);
            
            // After setting the scene, activate keyboard shortcuts
            URL css = getClass().getResource("/css/application.css");
            if (css != null) scene.getStylesheets().add(css.toExternalForm());

            stage.setScene(scene);
            controller.setupKeyboardShortcuts(); // Call this after scene is set
        } catch (IOException e) {
            logger.error("Erreur de transition vers le jeu", e);
        }
    }

    private void showAlert(String title, String content) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(content);
        alert.showAndWait();
    }
}
