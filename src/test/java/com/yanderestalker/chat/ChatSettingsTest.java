package com.yanderestalker.chat;

import java.nio.file.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class ChatSettingsTest {
    @Test void onlyInitiateWhenIdleAndOptedIn(@TempDir Path dir) throws Exception {
        var settings=ChatSettings.load(dir);
        settings.enabled=true;
        var bot=settings.save(dir,"example-only").orElseThrow();
        assertFalse(bot.canInitiate(360,1500,true,0));
        settings.initiative=true;
        bot=settings.save(dir,"").orElseThrow();
        assertTrue(bot.canInitiate(360,1500,true,0));
        assertFalse(bot.canInitiate(360,1500,false,0));
        assertFalse(bot.canInitiate(360,1500,true,1));
        assertFalse(bot.canInitiate(360,300,true,0));
        assertFalse(bot.canInitiate(180,1500,true,0));
    }
    @Test void addressedOnly() {
        assertEquals("как дела?",ChatSettings.addressed("Сталкер, как дела?","Марк"));
        assertEquals("привет",ChatSettings.addressed("@мАрК: привет","Марк"));
        assertEquals("привет",ChatSettings.addressed("A.B привет","A.B"));
        assertEquals("",ChatSettings.addressed("AxB привет","A.B"));
        assertEquals("",ChatSettings.addressed("Там был сталкер, привет","Марк"));
        assertEquals("",ChatSettings.addressed("Сталкеры, привет","Марк"));
        assertEquals("",ChatSettings.addressed("Привет всем","Марк"));
    }
    @Test void preserveLimitsAndRequireFreshKeyOnProviderChange(@TempDir Path dir) throws Exception {
        Path file=dir.resolve("yandere-ai.properties");
        Files.writeString(file,"dailyTokenLimit=7777\n");
        var settings=ChatSettings.load(dir);
        assertFalse(settings.enabled || settings.chat || settings.initiative || settings.context);
        settings.enabled=settings.chat=settings.initiative=true;
        assertThrows(IllegalArgumentException.class,()->settings.save(dir,""));
        assertTrue(settings.save(dir,"example-only").orElseThrow().initiative);
        var loaded=ChatSettings.load(dir);
        assertTrue(loaded.hasKey && loaded.chat && loaded.enabled);
        assertTrue(loaded.save(dir,"").isPresent());
        String original=Files.readString(file);
        assertTrue(original.contains("dailyTokenLimit=7777"));
        loaded.url="https://example.org/v1";
        assertThrows(IllegalArgumentException.class,()->loaded.save(dir,""));
        assertEquals(original,Files.readString(file));
        loaded.enabled=false;
        loaded.url=settings.url;
        assertTrue(loaded.save(dir,"").isEmpty());
        assertTrue(PhoneAI.load(dir).isEmpty());
    }
}
