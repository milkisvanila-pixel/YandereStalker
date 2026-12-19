package com.yanderestalker.entity;

/** Local animation curves in game ticks. Leave a margin before the server clears the pose. */
public final class GestureMotion {
    private GestureMotion() {}
    public static float smooth(float x) {
        float t=Math.clamp(x,0f,1f);
        return t*t*(3-2*t);
    }
    public static float envelope(float tick) {
        return smooth(tick/22)*smooth((86-tick)/22);
    }
    public static float contact(float tick) {
        return smooth((tick-20)/16)*smooth((65-tick)/16);
    }
    public static double distance(int gesture,float tick) {
        return switch(gesture) {
            case 1 -> .94;
            case 2 -> 1.24-.48*contact(tick);
            case 3 -> 1.35;
            case 4 -> 1.08;
            default -> 0;
        };
    }
}
