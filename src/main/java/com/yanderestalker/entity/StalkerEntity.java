package com.yanderestalker.entity;

import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.level.Level;
import net.minecraft.network.syncher.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.*;
import net.minecraft.world.inventory.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

public final class StalkerEntity extends PathfinderMob {
    private static final EntityDataAccessor<Integer> GESTURE = SynchedEntityData.defineId(StalkerEntity.class,EntityDataSerializers.INT);
    private static final EquipmentSlot[] GEAR={EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET,EquipmentSlot.OFFHAND};
    public int hunger=20;
    public final SimpleContainer bag=new SimpleContainer(45) {
        @Override public boolean stillValid(Player player) {
            return isAlive() && player.level()==level() && player.distanceTo(StalkerEntity.this)<8;
        }
    };
    public void open(ServerPlayer p) {
        p.openMenu(new SimpleMenuProvider((id,inv,user) ->
            new ChestMenu(MenuType.GENERIC_9x5,id,inv,bag,5),
            Component.literal("♥ "+(int)getHealth()+"  •  Еда "+hunger+"/20")));
    }
    public void hand(int slot) {
        var held=bag.getItem(27); bag.setItem(27,bag.getItem(slot)); bag.setItem(slot,held); equip();
    }
    public void equip() {
        for(int i=0;i<5;i++){
            var stack=bag.getItem(36+i);
            var slot=GEAR[i];
            if (i<4 && !stack.isEmpty() && getEquipmentSlotForItem(stack)!=slot) stack=ItemStack.EMPTY;
            if(getItemBySlot(slot)!=stack) setItemSlot(slot,stack);
        }
        if(getMainHandItem()!=bag.getItem(27)) setItemSlot(EquipmentSlot.MAINHAND,bag.getItem(27));
    }
    @Override protected void addAdditionalSaveData(ValueOutput out) {
        super.addAdditionalSaveData(out);
        ContainerHelper.saveAllItems(out.child("Backpack"),bag.getItems());
        out.putInt("Hunger",hunger);
    }
    @Override protected void readAdditionalSaveData(ValueInput in) {
        super.readAdditionalSaveData(in);
        ContainerHelper.loadAllItems(in.childOrEmpty("Backpack"),bag.getItems());
        hunger=in.getIntOr("Hunger",20);
        equip();
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(GESTURE,0);
    }
    private int gestureStart;
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if(GESTURE.equals(key)) gestureStart=tickCount;
    }
    public float gestureTicks(float delta) { return tickCount-gestureStart+delta; }
    public void gesture(int value) { entityData.set(GESTURE,value); }
    public int gesture() { return entityData.get(GESTURE); }
    public void hugging(boolean active) { gesture(active?1:0); }
    public boolean hugging() { return gesture()==1; }
    public StalkerEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        for(var slot:EquipmentSlot.values()) if(slot!=EquipmentSlot.BODY && slot!=EquipmentSlot.SADDLE) setDropChance(slot,0f);
        getNavigation().setCanFloat(true);
        getNavigation().setCanOpenDoors(true);
    }
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(1,new OpenDoorGoal(this,true));
    }
    @Override public boolean canUsePortal(boolean allowPassengers) { return false; }
}
