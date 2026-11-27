package com.JProgressQuest.service;

import com.JProgressQuest.model.Game;
import com.JProgressQuest.service.GameSessionManager.GameSession;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

public class GameSessionManagerTest {

    @TempDir
    Path tempSaveDir;

    private StorageService storageService;
    private GameSessionManager sessionManager;

    @BeforeEach
    void setUp() {
        storageService = new StorageService(tempSaveDir, 2, true, 1000);
        sessionManager = new GameSessionManager(storageService, new OnlineService());
        sessionManager.setGameSpeedForAll(GameService.GameSpeed.FAST_100X);
    }

    @AfterEach
    void tearDown() {
        if (sessionManager != null) {
            sessionManager.shutdownAll();
        }
        if (storageService != null) {
            storageService.close();
        }
    }

    @Test
    void testLoadMultipleCharactersSequentiallyInSeparateThreads() throws Exception {
        GameService creator = sessionManager.getCharacterCreationService();
        Game hero1 = creator.createNewCharacter("Arthur", "Human", "Paladin");
        Game hero2 = creator.createNewCharacter("Merlin", "High Elf", "Hobo Wizard");
        Game hero3 = creator.createNewCharacter("Lancelot", "Half-Orc", "Panda Barbarian");

        storageService.saveGame(hero1);
        storageService.saveGame(hero2);
        storageService.saveGame(hero3);
        storageService.clearCache();

        // Chargement des personnages les uns derrière les autres
        GameSession s1 = sessionManager.loadAndOpenSession("Arthur", true);
        GameSession s2 = sessionManager.loadAndOpenSession("Merlin", true);
        GameSession s3 = sessionManager.loadAndOpenSession("Lancelot", true);

        assertEquals(3, sessionManager.getActiveSessionCount());
        assertEquals(3, sessionManager.getRunningSessionCount());

        // Vérifier que chacun a son propre GameService et son propre thread distinct
        assertNotSame(s1.getGameService(), s2.getGameService());
        assertNotSame(s2.getGameService(), s3.getGameService());

        Set<String> threadNames = new HashSet<>();
        threadNames.add(s1.getGameService().getThreadName());
        threadNames.add(s2.getGameService().getThreadName());
        threadNames.add(s3.getGameService().getThreadName());
        assertEquals(3, threadNames.size());
        assertTrue(threadNames.contains("GameThread-Arthur"));
        assertTrue(threadNames.contains("GameThread-Merlin"));
        assertTrue(threadNames.contains("GameThread-Lancelot"));

        // Laisser les 3 jeux tourner en parallèle
        Thread.sleep(600);

        assertTrue(s1.isRunning());
        assertTrue(s2.isRunning());
        assertTrue(s3.isRunning());

        assertTrue(s1.getGame().getElapsedTime() > 0, "Arthur doit avoir progressé");
        assertTrue(s2.getGame().getElapsedTime() > 0, "Merlin doit avoir progressé");
        assertTrue(s3.getGame().getElapsedTime() > 0, "Lancelot doit avoir progressé");
    }

    @Test
    void testCreateNewCharacterWhileMultipleGamesAlreadyRunning() throws Exception {
        GameService creator = sessionManager.getCharacterCreationService();
        Game hero1 = creator.createNewCharacter("Alpha", "Human", "Fighter");
        Game hero2 = creator.createNewCharacter("Beta", "Elf", "Mage");

        GameSession s1 = sessionManager.createAndOpenSession(hero1, true);
        GameSession s2 = sessionManager.createAndOpenSession(hero2, true);

        Thread.sleep(300);
        long elapsed1Before = s1.getGame().getElapsedTime();
        long elapsed2Before = s2.getGame().getElapsedTime();
        assertTrue(elapsed1Before > 0);
        assertTrue(elapsed2Before > 0);

        // Création d'un 3ème personnage alors que les 2 premiers tournent déjà
        Game hero3 = creator.createNewCharacter("Gamma", "Troll", "Robot Monk");
        GameSession s3 = sessionManager.createAndOpenSession(hero3, true);

        // Les jeux précédents ne doivent pas avoir été stoppés
        assertTrue(s1.isRunning());
        assertTrue(s2.isRunning());
        assertTrue(s3.isRunning());
        assertEquals(3, sessionManager.getActiveSessionCount());

        Thread.sleep(400);

        assertTrue(s1.getGame().getElapsedTime() > elapsed1Before, "Alpha doit continuer à tourner");
        assertTrue(s2.getGame().getElapsedTime() > elapsed2Before, "Beta doit continuer à tourner");
        assertTrue(s3.getGame().getElapsedTime() > 0, "Gamma doit progresser en parallèle");
    }

    @Test
    void testPauseAndCloseOneSessionDoesNotAffectOthers() throws IOException, InterruptedException {
        GameService creator = sessionManager.getCharacterCreationService();
        GameSession s1 = sessionManager.createAndOpenSession(
            creator.createNewCharacter("SoloOne", "Gnome", "Thief"), true);
        GameSession s2 = sessionManager.createAndOpenSession(
            creator.createNewCharacter("SoloTwo", "Ogre", "Bard"), true);

        Thread.sleep(250);
        s1.pause();
        assertFalse(s1.isRunning());
        assertTrue(s2.isRunning());

        long elapsed2AtPause = s2.getGame().getElapsedTime();
        Thread.sleep(300);
        assertTrue(s2.getGame().getElapsedTime() > elapsed2AtPause);

        sessionManager.closeSession("SoloOne");
        assertEquals(1, sessionManager.getActiveSessionCount());
        assertFalse(sessionManager.hasSession("SoloOne"));
        assertTrue(sessionManager.hasSession("SoloTwo"));
        assertTrue(s2.isRunning());
    }

    @Test
    void testLoadingAlreadyOpenCharacterReusesExistingSession() throws IOException {
        GameService creator = sessionManager.getCharacterCreationService();
        Game hero = creator.createNewCharacter("UniqueHero", "Human", "Fighter");
        GameSession first = sessionManager.createAndOpenSession(hero, true);

        GameSession second = sessionManager.loadAndOpenSession("UniqueHero", true);
        assertSame(first, second);
        assertEquals(1, sessionManager.getActiveSessionCount());
    }
}
