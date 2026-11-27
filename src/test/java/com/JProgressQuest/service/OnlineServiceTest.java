package com.JProgressQuest.service;

import com.JProgressQuest.model.Constants;
import com.JProgressQuest.model.Game;
import com.JProgressQuest.model.Game.OnlineInfo;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.*;

public class OnlineServiceTest {

    @Test
    public void testLfsrAlgorithm() {
        // Vecteur de test vérifié contre le serveur Progress Quest réel
        String sub = "cmd=b&t=s&n=TestHero123&r=Human&c=Fighter&l=1&x=0&i=Sharp+Rock&z=&k=STR+15&a=Prologue&h=Alpaquil&rev=6";
        int passkey = 1519768211;

        int lfsrResult = OnlineService.lfsr(sub, passkey);
        assertEquals(-449803641, lfsrResult);

        String validator = OnlineService.computeValidator("http://progressquest.com/alpaquil.php?" + sub, passkey);
        assertEquals("-449803641", validator);
    }

    @Test
    public void testBuildBragUrlBase() {
        OnlineService service = new OnlineService();
        Game game = new Game("HeroOnline");
        game.setTrait("Race", "Elf");
        game.setTrait("Class", "Mage");
        game.setTrait("Level", 3);
        game.getExpBar().setPosition(150);
        game.setOnlineInfo(new OnlineInfo("Alpaquil", "http://progressquest.com/alpaquil.php?", 987654321));

        String urlBase = service.buildBragUrlBase(game, "l");
        assertTrue(urlBase.contains("cmd=b&t=l"));
        assertTrue(urlBase.contains("&n=HeroOnline"));
        assertTrue(urlBase.contains("&r=Elf"));
        assertTrue(urlBase.contains("&c=Mage"));
        assertTrue(urlBase.contains("&l=3"));
        assertTrue(urlBase.contains("&x=150"));
        assertTrue(urlBase.contains("&h=Alpaquil"));
        assertTrue(urlBase.contains(Constants.REV_STRING));
    }

    @Test
    public void testGameSerializationWithOnlineInfo() throws IOException {
        ObjectMapper mapper = new ObjectMapper();

        Game game = new Game("SirOnline");
        game.setOnlineInfo(new OnlineInfo("Alpaquil", "http://progressquest.com/alpaquil.php?", 12345678));
        game.setMotto("To infinity and beyond");
        game.setGuild("Knights of the Round");

        assertTrue(game.isOnline());
        assertEquals("SirOnline [Alpaquil]", game.getDisplaySaveName());

        String json = mapper.writeValueAsString(game);
        assertTrue(json.contains("\"online\""));
        assertTrue(json.contains("\"Alpaquil\""));
        assertTrue(json.contains("\"motto\""));
        assertTrue(json.contains("\"guild\""));

        Game deserialized = mapper.readValue(json, Game.class);
        assertNotNull(deserialized.getOnlineInfo());
        assertTrue(deserialized.isOnline());
        assertEquals("Alpaquil", deserialized.getOnlineInfo().getRealm());
        assertEquals("http://progressquest.com/alpaquil.php?", deserialized.getOnlineInfo().getHost());
        assertEquals(12345678, deserialized.getOnlineInfo().getPasskey());
        assertEquals("To infinity and beyond", deserialized.getMotto());
        assertEquals("Knights of the Round", deserialized.getGuild());
        assertEquals("SirOnline [Alpaquil]", deserialized.getDisplaySaveName());
    }

    @Test
    public void testGameSummaryBackwardCompatibility() throws IOException {
        ObjectMapper mapper = new ObjectMapper();

        // Ancien JSON à 8 champs sans les champs online
        String oldJson = """
            {
              "name": "OldHero",
              "race": "Dwarf",
              "characterClass": "Warrior",
              "level": 5,
              "act": 1,
              "lastSaved": 1600000000000,
              "bestEquipment": "Axe +1",
              "bestSpell": "Fireball"
            }
            """;

        StorageService.GameSummary summary = mapper.readValue(oldJson, StorageService.GameSummary.class);
        assertNotNull(summary);
        assertEquals("OldHero", summary.name());
        assertFalse(summary.online());
        assertEquals("", summary.realm());
        assertFalse(summary.getDisplayName().contains("["));

        // Nouveau JSON avec champs online
        String newJson = """
            {
              "name": "NewOnlineHero",
              "race": "Elf",
              "characterClass": "Ranger",
              "level": 10,
              "act": 2,
              "lastSaved": 1600000000000,
              "bestEquipment": "Bow +5",
              "bestSpell": "Heal",
              "online": true,
              "realm": "Alpaquil",
              "motto": "My motto"
            }
            """;

        StorageService.GameSummary onlineSummary = mapper.readValue(newJson, StorageService.GameSummary.class);
        assertNotNull(onlineSummary);
        assertTrue(onlineSummary.online());
        assertEquals("Alpaquil", onlineSummary.realm());
        assertEquals("My motto", onlineSummary.motto());
        assertTrue(onlineSummary.getDisplayName().contains("[Alpaquil]"));
    }
}
