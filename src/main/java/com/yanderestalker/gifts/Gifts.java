package com.yanderestalker.gifts;

import com.yanderestalker.entity.StalkerEntity;
import com.yanderestalker.data.Memory;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Items;
import java.util.function.BiPredicate;

public final class Gifts {
    public static void scan(StalkerEntity actor, Memory.State state, BiPredicate<ServerPlayer,Integer> accept, java.util.function.BiConsumer<ServerPlayer,Boolean> received) {
        for (var drop : actor.level().getEntitiesOfClass(ItemEntity.class,actor.getBoundingBox().inflate(3))) {
            if (drop.getAge() > 60 || !(drop.getOwner() instanceof ServerPlayer p)
                || p.distanceTo(actor) > 8 || !actor.hasLineOfSight(drop)) continue;
            var stack = drop.getItem();
            if (!stack.getComponentsPatch().isEmpty()) continue;
            boolean bread = stack.getItem() == Items.BREAD;
            boolean iron = stack.getItem() == Items.IRON_INGOT;
            boolean stone = stack.getItem()==Items.COBBLESTONE;
            if (!bread && !iron && !stone && stack.getItem() != Items.POPPY) continue;
            if (!accept.test(p, iron ? 5 : bread ? 3 : 1)) continue;
            if (stone) state.stone++;
            if (bread) state.bread++;
            if (iron) state.iron++;
            if (bread || iron) received.accept(p,bread);
            if (stack.getCount() == 1) drop.discard();
            else drop.setItem(stack.copyWithCount(stack.getCount()-1));
        }
    }
}
