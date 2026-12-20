package com.yanderestalker;

import com.yanderestalker.data.Memory;
import com.yanderestalker.entity.StalkerEntity;
import com.yanderestalker.network.CompanionView;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.*;
import java.util.*;

final class CompanionStatus {
    private static int category(ItemStack s) {
        if(s.is(ItemTags.PICKAXES)) return 0;
        if(s.is(ItemTags.AXES)) return 1;
        if(s.is(ItemTags.SHOVELS)) return 2;
        if(s.is(ItemTags.HOES)) return 3;
        if(s.is(ItemTags.SWORDS)) return 4;
        if(s.is(Items.BOW) || s.is(Items.CROSSBOW)) return 5;
        if(s.is(Items.ARROW)) return 6;
        if(s.is(Items.SHIELD)) return 7;
        return -1;
    }
    // A read-only preview never transmits unrelated backpack contents or custom item data.
    private static ItemStack icon(ItemStack s) {
        if(s.isEmpty()) return ItemStack.EMPTY;
        var copy=new ItemStack(s.getItem(),s.getCount());
        if(copy.isDamageableItem()) copy.setDamageValue(Math.min(s.getDamageValue(),copy.getMaxDamage()-1));
        return copy;
    }
    private static List<ItemStack> equipment(StalkerEntity a) {
        var gear=new ArrayList<>(Collections.nCopies(13,ItemStack.EMPTY));
        if(a==null) return gear;
        int i=0;
        for(var slot:List.of(EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET))
            gear.set(i++,icon(a.getItemBySlot(slot)));
        for(int slot=0;slot<36;slot++) {
            var stack=a.bag.getItem(slot);
            int k=category(stack);
            if(k>=0 && (gear.get(k+4).isEmpty() || slot==27)) gear.set(k+4,icon(stack));
        }
        if(a.getOffhandItem().is(Items.SHIELD)) gear.set(11,icon(a.getOffhandItem()));
        gear.set(12,icon(a.getMainHandItem()));
        return gear;
    }
    private record Detail(String text,Item icon) {}
    private static Detail work(Memory.State s,StalkerEntity a,boolean fighting) {
        if(a==null) return new Detail(s.dead?"Погиб":s.hidden?"Скрылся":"Нет связи",Items.CLOCK);
        if(a.isSleeping()) return new Detail("Спит",Items.STRAW_BED);
        if(a.gesture()>0) return new Detail("Рядом с тобой",Items.POPPY);
        if(fighting) return new Detail("В бою",Items.IRON_SWORD);
        if(!s.task.equals("work") || s.jobs.queue.isEmpty()) return switch(s.task) {
            case "home" -> new Detail("Идёт домой",Items.OAK_DOOR);
            case "wait" -> new Detail("Ждёт на месте",Items.CLOCK);
            case "defend" -> new Detail("Охраняет тебя",Items.SHIELD);
            default -> new Detail("Следует за тобой",Items.COMPASS);
        };
        String job=s.jobs.queue.getFirst();
        if(s.jobs.activity.startsWith("Рублю")) return new Detail(s.jobs.activity.replace("Рублю дерево • осталось","Рубит дерево • ещё"),Items.OAK_LOG);
        if(s.jobs.activity.startsWith("Расчищаю")) return new Detail("Расчищает проход",Items.IRON_PICKAXE);
        if(s.jobs.activity.startsWith("Доски")) return new Detail(s.jobs.activity,Items.OAK_PLANKS);
        return switch(job) {
            case "wood" -> new Detail("Ищет дерево",Items.OAK_LOG);
            case "hut","riverside","bridge" -> new Detail(s.jobs.activity.isBlank()?"Ищет площадку":s.jobs.activity,Items.OAK_PLANKS);
            case "farm","plant" -> new Detail("Работает на грядке",Items.WHEAT);
            case "cook","smelt" -> new Detail("У печи",Items.FURNACE);
            case "torch","light" -> new Detail("Готовит освещение",Items.TORCH);
            case "planks","sticks","bread" -> new Detail("Мастерит",Items.CRAFTING_TABLE);
            default -> new Detail("Добывает ресурсы",Items.IRON_PICKAXE);
        };
    }
    private static Detail need(Memory.State s,StalkerEntity a,List<ItemStack> gear) {
        if(a==null) return new Detail(s.dead?"Возрождение":"Нет данных",Items.CLOCK);
        if(a.getHealth()<12) return new Detail("Лечение",Items.POTION);
        if(a.hunger<16) return new Detail("Еда",Items.BREAD);
        if(!s.jobs.lastProblem.isBlank()) return new Detail(s.jobs.lastProblem,Items.PAPER);
        if(s.bond.fatigue>55) return new Detail("Отдых",Items.STRAW_BED);
        String job=s.jobs.queue.isEmpty()?"":s.jobs.queue.getFirst();
        if((job.equals("wood") || s.jobs.activity.startsWith("Рублю")) && gear.get(5).isEmpty())
            return new Detail("Топор ускорит рубку",Items.IRON_AXE);
        if(Set.of("stone","gold","diamond","coal","iron").contains(job) && gear.get(4).isEmpty())
            return new Detail("Нужна кирка",Items.IRON_PICKAXE);
        if(job.equals("plant") && a.bag.countItem(Items.WHEAT_SEEDS)==0) return new Detail("Семена",Items.WHEAT_SEEDS);
        if(!gear.get(9).isEmpty() && gear.get(10).isEmpty()) return new Detail("Стрелы",Items.ARROW);
        if(!s.jobs.pending.isEmpty()) return new Detail("Подтверди поручение",Items.WRITABLE_BOOK);
        return new Detail("Всё в порядке",Items.POPPY);
    }
    static CompanionView capture(Memory.State s,StalkerEntity a,ServerPlayer p,boolean open,boolean fighting) {
        if(s.selection.favorite()==null) {
            // The solo introduction grants only wardrobe and configuration access.
            return new CompanionView(open,-2,s.pickedSkin?s.name:"Незнакомец","","","","",
                0,0,0,0,0,0,0,0,0,0,false,false,false,-1,Collections.nCopies(15,ItemStack.EMPTY));
        }
        boolean live=a!=null && a.isAlive() && !a.isRemoved() && !s.dead && !s.hidden;
        if(!live) a=null;
        BlockPos pos=live?a.blockPosition():new BlockPos(s.x,s.y,s.z);
        String world=live?a.level().dimension().identifier().getPath():s.dimension.replace("minecraft:","");
        String region=switch(world) {
            case "overworld" -> "Верхний мир";
            case "the_nether" -> "Незер";
            case "the_end" -> "Энд";
            default -> world;
        };
        String location=!live?"Последняя позиция":p.level()==a.level()?Math.round(a.distanceTo(p))+" м":"Далеко";
        String coords=live || s.identity!=null?"X "+pos.getX()+"   Y "+pos.getY()+"   Z "+pos.getZ():"Позиция неизвестна";
        var gear=equipment(a);
        var task=work(s,a,fighting);
        var need=need(s,a,gear);
        gear.add(new ItemStack(task.icon)); gear.add(new ItemStack(need.icon));
        var skill=s.jobs.skills;
        return new CompanionView(open,live?a.getId():-1,s.name,location+" • "+region,coords,task.text,need.text,
            live?(int)Math.ceil(a.getHealth()):0,live?(int)a.getMaxHealth():0,live?a.hunger:0,100-s.bond.fatigue,
            s.bond.trust,skill.xp,skill.points(),skill.power,skill.vitality,skill.mining,s.jobs.clearPath,
            live && p.level()==a.level() && a.distanceTo(p)<=5 && p.hasLineOfSight(a),
            s.story.unlocked || live && p.level()==a.level() && a.distanceTo(p)<=5,category(gear.get(12)),gear);
    }
}
