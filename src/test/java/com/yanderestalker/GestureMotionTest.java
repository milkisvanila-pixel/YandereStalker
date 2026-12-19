package com.yanderestalker;

import static com.yanderestalker.entity.GestureMotion.*;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class GestureMotionTest {
    @Test void approachAndReleaseBeforeServerClearsPose() {
        assertEquals(0,envelope(0));
        assertEquals(1,envelope(40));
        assertEquals(0,envelope(90));
        assertEquals(0,contact(20));
        assertEquals(1,contact(42));
        assertEquals(0,contact(65));
        for(int i=1;i<=100;i++) {
            assertTrue(Math.abs(envelope(i)-envelope(i-1))<.08);
            assertTrue(Math.abs(distance(2,i)-distance(2,i-1))<.05);
            assertTrue(distance(2,i)>=.76);
        }
    }
    @Test void kissIsCloserThanHugOrHoldingHands() {
        assertTrue(distance(2,42)<distance(1,42));
        assertTrue(distance(1,42)<distance(3,42));
    }
}
