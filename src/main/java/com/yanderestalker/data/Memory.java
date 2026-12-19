package com.yanderestalker.data;

import com.google.gson.Gson;
import com.mojang.serialization.Codec;
import com.yanderestalker.selection.Selection;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.saveddata.*;

public final class Memory extends SavedData {
    public static final class State {
        public Selection selection = new Selection();
        public int bread, iron, stone;
        public int skin;
        public com.yanderestalker.relationship.Story story = new com.yanderestalker.relationship.Story();
        public com.yanderestalker.relationship.Bond bond = new com.yanderestalker.relationship.Bond();
    }

    private static final Gson GSON = new Gson();
    public static final SavedDataType<Memory> TYPE = new SavedDataType<>(
        Identifier.fromNamespaceAndPath("yandere_stalker","memory"), Memory::new,
        Codec.STRING.xmap(json -> new Memory(GSON.fromJson(json, State.class)), m -> GSON.toJson(m.state)), null);
    public final State state;
    private Memory() { this(new State()); }
    private Memory(State state) { this.state = state; }
}
