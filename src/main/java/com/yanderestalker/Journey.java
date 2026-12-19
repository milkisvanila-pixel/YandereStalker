package com.yanderestalker;
final class Journey {
    static final String[] STEPS={"Собери дерево","Сделай инструменты","Построй укрытие","Собери еду","Добудь железо",
        "Найди алмаз","Подготовь броню","Построй портал","Посети Нижний мир","Добудь стержни ифритов","Найди жемчуг Эндера",
        "Создай око Эндера","Найди крепость","Открой портал в Край","Победи дракона","Найди город Края","Развивай нашу базу"};

    static void update(net.minecraft.server.level.ServerPlayer player,com.yanderestalker.data.Memory.State state) {
        String[] milestones={"","story/root","story/mine_stone","","husbandry/plant_seed","story/smelt_iron",
            "story/mine_diamond","story/obtain_armor","story/form_obsidian","story/enter_the_nether",
            "nether/obtain_blaze_rod","","","story/follow_ender_eye","story/enter_the_end","end/kill_dragon","end/find_end_city"};
        int best=state.progression;
        for(int i=best+1;i<milestones.length;i++) {
            if(milestones[i].isEmpty()) continue;
            var advancement=player.level().getServer().getAdvancements().get(net.minecraft.resources.Identifier.withDefaultNamespace(milestones[i]));
            if(advancement!=null && player.getAdvancements().getOrStartProgress(advancement).isDone()) best=i;
        }
        if(player.getInventory().countItem(net.minecraft.world.item.Items.ENDER_PEARL)>0) best=Math.max(best,11);
        if(player.getInventory().countItem(net.minecraft.world.item.Items.ENDER_EYE)>0) best=Math.max(best,12);
        if(best>state.progression) {
            state.progression=best;
            state.story.note("Цель • "+STEPS[best]);
            state.story.say(player,"Дальше вместе? "+STEPS[best]+".");
        }
    }
}
