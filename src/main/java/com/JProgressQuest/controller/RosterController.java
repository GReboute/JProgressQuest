package com.JProgressQuest.controller;

import com.JProgressQuest.model.Game;
import com.JProgressQuest.service.GameService;
import com.JProgressQuest.service.StorageService;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.fxml.Initializable;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.stage.Modality;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.IOException;
import java.net.URL;
import java.util.Objects;
import java.util.ResourceBundle;

/**
 * Contrôleur pour l'écran de gestion des personnages (Roster).
 * Permet de charger, créer ou importer des personnages.
 */
public class RosterController implements Initializable {
    
    private static final Logger logger = LoggerFactory.getLogger(RosterController.class);
    
    private final GameService gameService;
    private final StorageService storageService;
    private final com.JProgressQuest.service.OnlineService onlineService;
    private Stage stage;
    
    @FXML private ListView<StorageService.GameSummary> characterListView;
    @FXML private Button playButton;
    @FXML private Button deleteButton;
    @FXML private Button viewOnlineButton;
    
    public RosterController(GameService gameService, StorageService storageService) {
        this(gameService, storageService, new com.JProgressQuest.service.OnlineService());
    }

    public RosterController(GameService gameService, StorageService storageService, com.JProgressQuest.service.OnlineService onlineService) {
        this.gameService = Objects.requireNonNull(gameService);
        this.storageService = Objects.requireNonNull(storageService);
        this.onlineService = Objects.requireNonNull(onlineService);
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
        characterListView.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(StorageService.GameSummary item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setStyle("");
                } else {
                    String text = item.getDisplayName() + " - " + item.getFormattedLastSaved();
                    if (item.motto() != null && !item.motto().isEmpty()) {
                        text += " (\"" + item.motto() + "\")";
                    }
                    setText(text);
                    if (item.online()) {
                        setStyle("-fx-text-fill: #5dade2; -fx-font-weight: bold;");
                    } else {
                        setStyle("");
                    }
                }
            }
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
    
    @FXML
    private void handlePlay() {
        StorageService.GameSummary selected = characterListView.getSelectionModel().getSelectedItem();
        if (selected != null) {
            try {
                Game game = storageService.loadGame(selected.name());
                switchToMainView(game);
            } catch (IOException e) {
                logger.error("Erreur de chargement", e);
            }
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
            controller.setDialogStage(dialogStage);

            dialogStage.showAndWait();

            Game newGame = controller.getNewGame();
            if (newGame != null) {
                storageService.saveGame(newGame);
                switchToMainView(newGame);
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
                storageService.saveGame(imported); // On l'enregistre localement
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
    }

    @FXML
    private void handleDelete() {
        StorageService.GameSummary selected = characterListView.getSelectionModel().getSelectedItem();
        if (selected != null) {
            Alert alert = new Alert(Alert.AlertType.CONFIRMATION, "Supprimer " + selected.name() + " ?", ButtonType.YES, ButtonType.NO);
            alert.showAndWait().ifPresent(response -> {
                if (response == ButtonType.YES) {
                    try {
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