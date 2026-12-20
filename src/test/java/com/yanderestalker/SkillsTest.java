package com.yanderestalker;

import com.google.gson.Gson;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SkillsTest {
    @Test void upgradesCostPointsAndHaveACap() {
        var skills=new Skills();
        skills.train(99);
        assertEquals(1,skills.points());
        skills.train(1);
        skills.train(2);
        assertEquals(1,skills.power);
        assertEquals(0,skills.vitality);
        skills.xp=70;
        for(int i=0;i<8;i++) skills.train(3);
        assertEquals(5,skills.mining);
        assertEquals(2,skills.points());
        assertTrue(skills.swings(2,1)<new Skills().swings(2,1));
        assertEquals(2,skills.swings(2,12));
    }
    @Test void oldWorldAndRoundTrip() {
        var gson=new Gson();
        var jobs=gson.fromJson("{\"pending\":[\"hut\"]}",Jobs.class);
        assertTrue(jobs.clearPath);
        assertEquals(1,jobs.skills.points());
        jobs.skills.train(2);
        jobs.clearPath=false;
        jobs.clear();
        var copy=gson.fromJson(gson.toJson(jobs),Jobs.class);
        assertFalse(copy.clearPath);
        assertEquals(1,copy.skills.vitality);
        assertEquals(0,copy.skills.points());
        assertEquals("wood",Jobs.local("Наруби дров"));
        assertEquals("wood",Jobs.local("Сруби берёзу"));
    }
}
