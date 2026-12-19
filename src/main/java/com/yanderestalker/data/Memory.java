package com.yanderestalker.data;

import com.google.gson.Gson;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.yanderestalker.selection.Selection;
import com.yanderestalker.relationship.*;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.saveddata.*;
import net.minecraft.nbt.CompoundTag;
import java.util.*;

public final class Memory extends SavedData {
    public static final class State {
        public Selection selection = new Selection();
        public int bread, iron, stone, skin;
        public Story story = new Story();
        public Bond bond = new Bond();
        public UUID identity;
        public com.yanderestalker.Jobs jobs=new com.yanderestalker.Jobs();
        public boolean hidden, dead, pickedSkin;
        public String dimension="", name="Яндере", task="follow", homeDimension="";
        public int x,y,z,hx,hy,hz,stage,progression, horror=1;
        public String pixels="";
        public boolean slim;
        public String ownerName="";
    }

    private static final Gson GSON = new Gson();
    private static final Codec<State> STATE=Codec.STRING.xmap(s -> GSON.fromJson(s,State.class),GSON::toJson);
    // One world-level snapshot instead of a second entity record in every visited chunk.
    private static final Codec<Memory> SAVE=RecordCodecBuilder.create(i -> i.group(
        STATE.fieldOf("story").forGetter(m -> m.state),
        CompoundTag.CODEC.optionalFieldOf("actor").forGetter(m -> Optional.ofNullable(m.actor))
    ).apply(i,(s,a) -> new Memory(s,a.orElse(null))));
    public static final SavedDataType<Memory> TYPE = new SavedDataType<>(
        Identifier.fromNamespaceAndPath("yandere_stalker","memory"), Memory::new,
        Codec.withAlternative(SAVE,STATE,s -> new Memory(s,null)),null);
    public State state;
    public CompoundTag actor;
    private Memory() { this(new State(),null); }
    private Memory(State state,CompoundTag actor) { this.state=state; this.actor=actor; }
}
