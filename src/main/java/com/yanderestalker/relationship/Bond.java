package com.yanderestalker.relationship;

public final class Bond {
    public enum Mood { CALM, CARING, JEALOUS, OFFENDED, OBSESSED, AGGRESSIVE }
    public int attachment = 35, trust = 25, jealousy, aggression;
    public int ignored, refusals;
    public void adjust(int a, int t, int j, int g) {
        attachment = Math.clamp(attachment+a,0,100);
        trust = Math.clamp(trust+t,0,100);
        jealousy = Math.clamp(jealousy+j,0,100);
        aggression = Math.clamp(aggression+g,0,100);
    }
    public void reassure(int strength) {
        ignored = 0;
        adjust(strength, strength+1, -strength, -strength);
    }
    public Mood mood() {
        if (aggression>=75) return Mood.AGGRESSIVE;
        if (refusals>=3 || attachment>=90 && trust<45) return Mood.OBSESSED;
        if (jealousy>=45) return Mood.JEALOUS;
        if (trust<15 || refusals>0 || ignored>=180) return Mood.OFFENDED;
        if (trust>=45 && attachment>=50) return Mood.CARING;
        return Mood.CALM;
    }
    public boolean canHug() {
        return mood()==Mood.CARING && aggression<30 && jealousy<35;
    }
}
