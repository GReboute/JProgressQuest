package com.JProgressQuest.service;

import com.JProgressQuest.model.Game;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Gestionnaire central des sessions de jeu actives en parallèle.
 * Chaque personnage ouvert dispose de son propre GameService et de son propre thread dédié.
 */
public class GameSessionManager {

    private static final Logger logger = LoggerFactory.getLogger(GameSessionManager.class);

    public interface SessionListener {
        default void onSessionOpened(GameSession session) {}
        default void onSessionClosed(GameSession session) {}
        default void onSessionStateChanged(GameSession session) {}
    }

    /**
     * Représente une session indépendante pour un personnage.
     */
    public static class GameSession {
        private final String characterName;
        private final Game game;
        private final GameService gameService;
        private final StorageService storageService;
        private final GameSessionManager manager;

        GameSession(String characterName, Game game, GameService gameService,
                    StorageService storageService, GameSessionManager manager) {
            this.characterName = characterName;
            this.game = game;
            this.gameService = gameService;
            this.storageService = storageService;
            this.manager = manager;
        }

        public String getCharacterName() { return characterName; }
        public Game getGame() { return game; }
        public GameService getGameService() { return gameService; }

        public boolean isRunning() {
            return gameService.isGameRunning();
        }

        public synchronized void start() {
            if (!gameService.isGameRunning()) {
                gameService.startGame(game);
                manager.notifyStateChanged(this);
            }
        }

        public synchronized void pause() {
            if (gameService.isGameRunning()) {
                gameService.stopGame();
                manager.notifyStateChanged(this);
            }
        }

        public synchronized boolean togglePlayPause() {
            if (isRunning()) {
                pause();
                return false;
            } else {
                start();
                return true;
            }
        }

        public void save() throws IOException {
            storageService.saveGame(game);
        }

        public void shutdown() {
            gameService.shutdown();
            manager.notifyStateChanged(this);
        }
    }

    private final StorageService storageService;
    private final OnlineService onlineService;
    private final GameService characterCreationService;

    private final Object sessionsLock = new Object();
    private final Map<String, GameSession> activeSessions = new LinkedHashMap<>();
    private final List<SessionListener> listeners = new CopyOnWriteArrayList<>();

    private volatile GameService.GameSpeed defaultGameSpeed = GameService.GameSpeed.NORMAL;

    public GameSessionManager(StorageService storageService, OnlineService onlineService) {
        this.storageService = Objects.requireNonNull(storageService);
        this.onlineService = Objects.requireNonNull(onlineService);
        RandomService uiRandom = new RandomService();
        this.characterCreationService = new GameService(uiRandom, new NameGenerator(uiRandom), storageService);
    }

    public GameService getCharacterCreationService() {
        return characterCreationService;
    }

    public StorageService getStorageService() {
        return storageService;
    }

    public OnlineService getOnlineService() {
        return onlineService;
    }

    public void addSessionListener(SessionListener listener) {
        if (listener != null) {
            listeners.add(listener);
        }
    }

    public void removeSessionListener(SessionListener listener) {
        listeners.remove(listener);
    }

    /**
     * Ouvre une session pour un jeu (ou retourne la session déjà active pour ce personnage).
     */
    public GameSession openOrGetSession(Game game, boolean autoStart) {
        Objects.requireNonNull(game, "Le jeu ne peut pas être null");
        String name = extractCharacterName(game);

        GameSession existing;
        GameSession created = null;
        synchronized (sessionsLock) {
            existing = findSessionByNameLocked(name);
            if (existing == null) {
                RandomService charRandom = game.getRandomService();
                GameService sessionGameService = new GameService(
                    charRandom,
                    new NameGenerator(charRandom),
                    storageService
                );
                sessionGameService.setGameSpeed(defaultGameSpeed);
                created = new GameSession(name, game, sessionGameService, storageService, this);
                activeSessions.put(name, created);
            }
        }

        if (existing != null) {
            if (autoStart && !existing.isRunning()) {
                existing.start();
            }
            return existing;
        }

        logger.info("Nouvelle session ouverte pour {}", name);
        notifyOpened(created);
        if (autoStart) {
            created.start();
        }
        return created;
    }

    /**
     * Charge un personnage depuis le stockage et lance sa session dans son propre thread.
     */
    public GameSession loadAndOpenSession(String characterName, boolean autoStart) throws IOException {
        Objects.requireNonNull(characterName, "Le nom du personnage ne peut pas être null");
        Optional<GameSession> existing = getSession(characterName);
        if (existing.isPresent()) {
            GameSession session = existing.get();
            if (autoStart && !session.isRunning()) {
                session.start();
            }
            return session;
        }
        Game loaded = storageService.loadGame(characterName);
        return openOrGetSession(loaded, autoStart);
    }

    /**
     * Enregistre et ouvre un personnage nouvellement créé sans interrompre les autres jeux actifs.
     */
    public GameSession createAndOpenSession(Game newGame, boolean autoStart) throws IOException {
        Objects.requireNonNull(newGame, "Le nouveau jeu ne peut pas être null");
        storageService.saveGame(newGame);
        return openOrGetSession(newGame, autoStart);
    }

    public boolean hasSession(String characterName) {
        return getSession(characterName).isPresent();
    }

    public Optional<GameSession> getSession(String characterName) {
        if (characterName == null) return Optional.empty();
        synchronized (sessionsLock) {
            return Optional.ofNullable(findSessionByNameLocked(characterName));
        }
    }

    public List<GameSession> getActiveSessions() {
        synchronized (sessionsLock) {
            return new ArrayList<>(activeSessions.values());
        }
    }

    public int getActiveSessionCount() {
        synchronized (sessionsLock) {
            return activeSessions.size();
        }
    }

    public int getRunningSessionCount() {
        synchronized (sessionsLock) {
            return (int) activeSessions.values().stream()
                .filter(GameSession::isRunning)
                .count();
        }
    }

    /**
     * Ferme proprement une session (arrête son thread et sauvegarde).
     */
    public void closeSession(String characterName) {
        GameSession removed;
        synchronized (sessionsLock) {
            GameSession match = findSessionByNameLocked(characterName);
            removed = match != null ? activeSessions.remove(match.getCharacterName()) : null;
        }
        if (removed != null) {
            logger.info("Fermeture de la session pour {}", removed.getCharacterName());
            removed.shutdown();
            notifyClosed(removed);
        }
    }

    public void setGameSpeedForAll(GameService.GameSpeed speed) {
        Objects.requireNonNull(speed);
        this.defaultGameSpeed = speed;
        for (GameSession session : getActiveSessions()) {
            session.getGameService().setGameSpeed(speed);
        }
    }

    public GameService.GameSpeed getDefaultGameSpeed() {
        return defaultGameSpeed;
    }

    /**
     * Arrête et sauvegarde toutes les sessions actives.
     */
    public void shutdownAll() {
        List<GameSession> toClose;
        synchronized (sessionsLock) {
            toClose = new ArrayList<>(activeSessions.values());
            activeSessions.clear();
        }
        for (GameSession session : toClose) {
            try {
                logger.info("Arrêt de la session {}", session.getCharacterName());
                session.shutdown();
                notifyClosed(session);
            } catch (Exception e) {
                logger.error("Erreur lors de l'arrêt de la session {}", session.getCharacterName(), e);
            }
        }
    }

    private GameSession findSessionByNameLocked(String characterName) {
        GameSession exact = activeSessions.get(characterName);
        if (exact != null) return exact;
        for (Map.Entry<String, GameSession> entry : activeSessions.entrySet()) {
            if (entry.getKey().equalsIgnoreCase(characterName)) {
                return entry.getValue();
            }
        }
        return null;
    }

    private String extractCharacterName(Game game) {
        Object nameObj = game.getTrait("Name");
        String name = nameObj != null ? nameObj.toString().trim() : "";
        if (name.isEmpty()) {
            throw new IllegalArgumentException("Le personnage doit avoir un nom");
        }
        return name;
    }

    private void notifyOpened(GameSession session) {
        for (SessionListener listener : listeners) {
            try {
                listener.onSessionOpened(session);
            } catch (Exception e) {
                logger.warn("Erreur dans SessionListener.onSessionOpened", e);
            }
        }
    }

    private void notifyClosed(GameSession session) {
        for (SessionListener listener : listeners) {
            try {
                listener.onSessionClosed(session);
            } catch (Exception e) {
                logger.warn("Erreur dans SessionListener.onSessionClosed", e);
            }
        }
    }

    private void notifyStateChanged(GameSession session) {
        for (SessionListener listener : listeners) {
            try {
                listener.onSessionStateChanged(session);
            } catch (Exception e) {
                logger.warn("Erreur dans SessionListener.onSessionStateChanged", e);
            }
        }
    }
}
