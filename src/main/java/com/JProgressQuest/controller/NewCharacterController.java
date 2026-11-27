package com.JProgressQuest.controller;

import com.JProgressQuest.model.Constants;
import com.JProgressQuest.model.Game;
import com.JProgressQuest.service.GameService;
import com.JProgressQuest.service.GameSessionManager;
import com.JProgressQuest.service.NameGenerator;
import com.JProgressQuest.service.OnlineService;
import com.JProgressQuest.util.StringUtils;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.RadioButton;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleGroup;
import javafx.stage.Stage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.Map;

/**
 * Contrôleur pour la fenêtre de création de nouveau personnage.
 * Permet au joueur de choisir un nom, une race, une classe et de "lancer les dés" pour les stats.
 */
public class NewCharacterController {

    private static final Logger logger = LoggerFactory.getLogger(NewCharacterController.class);

    @FXML private TextField nameField;
    @FXML private ComboBox<String> raceComboBox;
    @FXML private ComboBox<String> classComboBox;
    @FXML private Label strValue;
    @FXML private Label conValue;
    @FXML private Label dexValue;
    @FXML private Label intValue;
    @FXML private Label wisValue;
    @FXML private Label chaValue;
    @FXML private Button createButton;
    @FXML private RadioButton singlePlayerRadio;
    @FXML private RadioButton multiplayerRadio;
    @FXML private ToggleGroup gameTypeGroup;
    @FXML private javafx.scene.layout.HBox realmBox;
    @FXML private ComboBox<String> realmComboBox;

    private GameService gameService;
    private GameSessionManager sessionManager;
    private OnlineService onlineService = new OnlineService();
    private NameGenerator nameGenerator; // Pour la génération de noms aléatoires dans l'UI
    private Stage dialogStage;
    private Game newGame; // Pour stocker l'objet Game créé

    // Map pour faciliter la mise à jour des labels de stats
    private final Map<String, Label> statLabels = new HashMap<>();

    /**
     * Définit l'instance de GameService. Typiquement injecté par le chargeur FXML ou manuellement.
     * Initialise également les ComboBoxes et effectue un premier tirage de stats et de nom.
     * @param gameService L'instance de GameService.
     */
    public void setGameService(GameService gameService) {
        this.gameService = gameService;
        // NameGenerator doit utiliser la même instance de RandomService pour une cohérence aléatoire
        this.nameGenerator = new NameGenerator(gameService.getRandomService());
        initializeComboBoxes();
        onRollStats(); // Tirage initial pour l'affichage
        nameField.setText(nameGenerator.generateName()); // Nom aléatoire initial
    }

    public void setOnlineService(OnlineService onlineService) {
        if (onlineService != null) {
            this.onlineService = onlineService;
        }
    }

    public void setSessionManager(GameSessionManager sessionManager) {
        this.sessionManager = sessionManager;
    }

    /**
     * Définit la scène de dialogue pour ce contrôleur, lui permettant de se fermer.
     * @param dialogStage La Stage représentant cette fenêtre de dialogue.
     */
    public void setDialogStage(Stage dialogStage) {
        this.dialogStage = dialogStage;
    }

    /**
     * Retourne l'objet Game nouvellement créé, ou null si la création a été annulée.
     * @return L'objet Game créé.
     */
    public Game getNewGame() {
        return newGame;
    }

    /**
     * Initialise le contrôleur. Appelé automatiquement après le chargement du FXML.
     */
    @FXML
    public void initialize() {
        // Mappe les Labels FXML aux noms de stats pour une mise à jour facile
        statLabels.put("STR", strValue);
        statLabels.put("CON", conValue);
        statLabels.put("DEX", dexValue);
        statLabels.put("INT", intValue);
        statLabels.put("WIS", wisValue);
        statLabels.put("CHA", chaValue);

        // Configuration du mode multijoueur
        if (realmComboBox != null) {
            realmComboBox.getItems().addAll(Constants.REALMS);
            realmComboBox.getSelectionModel().select(Constants.DEFAULT_REALM);
        }

        if (multiplayerRadio != null && realmBox != null) {
            realmBox.visibleProperty().bind(multiplayerRadio.selectedProperty());
            realmBox.managedProperty().bind(multiplayerRadio.selectedProperty());
        }

        // Le bouton de création est désactivé si le champ de nom est vide.
        createButton.disableProperty().bind(nameField.textProperty().isEmpty());
    }

    /**
     * Remplit les ComboBoxes de Race et de Classe avec les options disponibles de GameService.
     * Sélectionne une valeur initiale aléatoire pour chacun.
     */
    private void initializeComboBoxes() {
        if (gameService != null) {
            raceComboBox.getItems().addAll(gameService.getAvailableRaces());
            classComboBox.getItems().addAll(gameService.getAvailableClasses());

            raceComboBox.getSelectionModel().select(gameService.getRandomRace());
            classComboBox.getSelectionModel().select(gameService.getRandomClass());
        } else {
            logger.error("GameService non défini pour NewCharacterController. Impossible d'initialiser les ComboBoxes.");
        }
    }

    /**
     * Tire de nouvelles valeurs pour toutes les stats primaires et met à jour les labels d'interface utilisateur correspondants.
     */
    @FXML
    private void onRollStats() {
        logger.debug("Tirage de nouvelles stats pour l'affichage...");
        for (String stat : Constants.PRIME_STATS) {
            int value = gameService.rollStat();
            statLabels.get(stat).setText(String.valueOf(value));
        }
    }

    /**
     * Génère un nom de personnage aléatoire et le définit dans le champ de nom.
     */
    @FXML
    private void onRandomName() {
        nameField.setText(nameGenerator.generateName());
    }

    /**
     * Sélectionne une race aléatoire parmi les options disponibles et la définit dans la ComboBox de race.
     */
    @FXML
    private void onRandomRace() {
        raceComboBox.getSelectionModel().select(gameService.getRandomRace());
    }

    /**
     * Sélectionne une classe aléatoire parmi les options disponibles et la définit dans la ComboBox de classe.
     */
    @FXML
    private void onRandomClass() {
        classComboBox.getSelectionModel().select(gameService.getRandomClass());
    }

    /**
     * Gère le processus de création de personnage. Valide l'entrée et appelle GameService
     * pour créer le nouveau personnage. Ferme le dialogue après une création réussie.
     */
    @FXML
    private void onCreateCharacter() {
        String name = nameField.getText();
        String race = raceComboBox.getSelectionModel().getSelectedItem();
        String characterClass = classComboBox.getSelectionModel().getSelectedItem();

        // Validation d'entrée basique
        if (!StringUtils.isValidCharacterName(name) || race == null || race.isEmpty() || characterClass == null || characterClass.isEmpty()) {
            logger.warn("Échec de la création du personnage : Nom invalide ou race/classe non sélectionnée.");
            Alert alert = new Alert(Alert.AlertType.WARNING);
            alert.setTitle("Création impossible");
            alert.setHeaderText(null);
            alert.setContentText("Veuillez saisir un nom valide et sélectionner une race et une classe.");
            alert.showAndWait();
            return;
        }

        final String finalName = name.trim();
        if (sessionManager != null && sessionManager.hasSession(finalName)) {
            Alert alert = new Alert(Alert.AlertType.WARNING);
            alert.setTitle("Personnage déjà actif");
            alert.setHeaderText(null);
            alert.setContentText("Un personnage nommé '" + finalName + "' est déjà ouvert et actif. Veuillez choisir un autre nom.");
            alert.showAndWait();
            return;
        }

        // Si le mode multijoueur est sélectionné, on contacte le serveur en ligne
        if (multiplayerRadio != null && multiplayerRadio.isSelected()) {
            createButton.setDisable(true);
            createButton.setText("Connexion...");
            String realm = (realmComboBox != null && realmComboBox.getValue() != null)
                    ? realmComboBox.getValue()
                    : Constants.DEFAULT_REALM;

            onlineService.createCharacter(finalName, realm).thenAccept(result -> Platform.runLater(() -> {
                if (result.success()) {
                    newGame = gameService.createNewCharacter(finalName, race, characterClass);
                    newGame.setOnlineInfo(result.onlineInfo());
                    logger.info("Personnage multijoueur créé : {} [{}] (Race: {}, Classe: {})", finalName, realm, race, characterClass);
                    if (dialogStage != null) {
                        dialogStage.close();
                    }
                } else {
                    createButton.setDisable(false);
                    createButton.setText("Créer");
                    Alert alert = new Alert(Alert.AlertType.ERROR);
                    alert.setTitle("Erreur de création en ligne");
                    alert.setHeaderText("Impossible d'enregistrer le personnage sur le serveur");
                    alert.setContentText(result.errorMessage());
                    alert.showAndWait();
                }
            }));
            return;
        }

        // Mode solo classique
        newGame = gameService.createNewCharacter(finalName, race, characterClass);
        logger.info("Personnage créé : {} (Race: {}, Classe: {})", finalName, race, characterClass);

        if (dialogStage != null) {
            dialogStage.close();
        }
    }

    /**
     * Gère l'annulation de la création de personnage. Ferme le dialogue sans créer de personnage.
     */
    @FXML
    private void onCancel() {
        logger.debug("Création de personnage annulée.");
        newGame = null; // Indique explicitement qu'aucun personnage n'a été créé
        if (dialogStage != null) {
            dialogStage.close();
        }
    }
}
