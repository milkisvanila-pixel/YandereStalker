package com.yanderestalker.chat;
import com.yanderestalker.Jobs;
import java.util.List;
import java.nio.file.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class PlansTest {
    @Test void onlyKnownPlans() {
        var good=PhoneAI.parse("{\"reply\":\"Хорошо\",\"actions\":[\"wood\",\"planks\"]}");
        assertEquals(List.of("wood","planks"),good.actions());
        assertTrue(PhoneAI.parse("{\"reply\":\"ok\",\"actions\":[\"wood\",\"command\"]}").actions().isEmpty());
        assertTrue(PhoneAI.parse("{broken").text().isEmpty());
        assertEquals("hut",Jobs.local("Построй нам дом"));
        var jobs=new Jobs();
        jobs.propose(good.actions());
        assertTrue(jobs.queue.isEmpty());
        jobs.clear();
        assertTrue(jobs.pending.isEmpty());
    }
    @Test void invalidEndpoint(@TempDir Path dir) throws Exception {
        var config=dir.resolve("yandere-ai.properties");
        String base="enabled=true\napiKey=example-only\n";
        Files.writeString(config,base+"baseUrl=http://example.org/v1\n");
        assertTrue(PhoneAI.load(dir).isEmpty());
        assertFalse(Files.exists(dir.resolve("yandere-usage.txt")));
    }
}
