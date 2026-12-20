package com.yanderestalker;

public final class Skills {
    public int xp, power, vitality, mining;
    public int points() { return 1+xp/10-power-vitality-mining; }
    public void train(int skill) {
        if(points()<=0) return;
        switch(skill) {
            case 1 -> power=Math.min(5,power+1);
            case 2 -> vitality=Math.min(5,vitality+1);
            case 3 -> mining=Math.min(5,mining+1);
        }
    }
    public int swings(float hardness,float speed) {
        return Math.max(2,(int)Math.ceil(hardness*3.0/Math.max(1,speed)/(1+mining*.25)));
    }
}
