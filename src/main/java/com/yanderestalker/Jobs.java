package com.yanderestalker;

import com.yanderestalker.entity.StalkerEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.AABB;
import java.util.*;

/** Only these verbs cross the boundary from a proposed plan into the simulation. */
public final class Jobs {
    public static final List<String> VERBS=List.of("wood","stone","coal","iron","gold","diamond","farm","planks","sticks","torch","bread","hut","riverside","bridge","light","cook","smelt","plant");
    public final List<String> pending=new ArrayList<>(), queue=new ArrayList<>();
    private int index,stall,x,y,z;
    private String dimension="";
    private boolean started;
    public void clear() { pending.clear(); queue.clear(); index=stall=0; started=false; }
    public String describe() {
        if(pending.isEmpty()) return "Нет нового плана";
        if(pending.contains("hut") || pending.contains("riverside")) return "Дом 5×5 • 71 доска, рубка дубов • "+pending;
        if(pending.contains("bridge")) return "Мост на юг • 6 досок • "+pending;
        return "План • "+pending;
    }
    public String propose(List<String> actions) {
        if(actions.isEmpty() || actions.size()>6 || !VERBS.containsAll(actions)) return "Не знаю такого плана.";
        pending.clear(); pending.addAll(actions);
        return describe()+" • подтверди в ПКМ → Поручения";
    }
    public String confirm(ServerPlayer p) {
        if(pending.isEmpty()) return "Нет нового плана.";
        queue.clear(); queue.addAll(pending); pending.clear();
        index=stall=0; started=false;
        dimension=p.level().dimension().identifier().toString();
        return "Начинаю • "+queue;
    }
    public static String local(String input) {
        String t=input.toLowerCase(Locale.ROOT);
        if(t.contains("ферм") || t.contains("посад")) return "plant";
        if(t.contains("дом") && (t.contains("рек") || t.contains("воды"))) return "riverside";
        if(t.contains("мост")) return "bridge";
        if(t.contains("постро") || t.contains("домик")) return "hut";
        if(t.contains("дерев") || t.contains("дуб")) return "wood";
        if(t.contains("факел")) return "light";
        if(t.contains("урож") || t.contains("пшениц")) return "farm";
        if(t.contains("готовь")) return "cook";
        if(t.contains("переплав")) return "smelt";
        if(t.contains("камн") || t.contains("камень")) return "stone";
        if(t.contains("алмаз")) return "diamond";
        if(t.contains("желез")) return "iron";
        if(t.contains("угол") || t.contains("угл")) return "coal";
        if(t.contains("доск")) return "planks";
        return "";
    }
    private static boolean allowed(ServerPlayer p,BlockPos pos) {
        var world=p.level();
        return world.getChunkSource().hasChunk(pos.getX() >> 4,pos.getZ() >> 4) && world.getWorldBorder().isWithinBounds(pos) && world.mayInteract(p,pos)
            && p.mayBuild() && world.getGameRules().get(GameRules.MOB_GRIEFING);
    }
    private boolean reach(StalkerEntity a,BlockPos pos) {
        if(a.position().distanceTo(net.minecraft.world.phys.Vec3.atCenterOf(pos))<4.2) {
            a.getNavigation().stop(); return true;
        }
        a.getNavigation().moveTo(pos.getX()+.5,pos.getY(),pos.getZ()+.5,1.05);
        return false;
    }
    private String finish(String error) {
        started=false; stall=index=0;
        if(!error.isEmpty()) { queue.clear(); return error; }
        queue.removeFirst();
        return queue.isEmpty()?"Готово. Я закончил.":"";
    }
    private static void store(StalkerEntity a,ServerLevel world,ItemStack stack) {
        var left=a.bag.addItem(stack);
        if(!left.isEmpty()) a.spawnAtLocation(world,left);
    }
    private String craft(StalkerEntity a,ServerLevel w,Item in,int n,Item out,int amount) {
        if(a.bag.countItem(in)<n) return finish("Нужно "+n+" × "+in);
        if(out==Items.TORCH && a.bag.countItem(Items.STICK)<1) return finish("Нужна палка.");
        if(out==Items.BREAD && find(w,a,Blocks.CRAFTING_TABLE,4)==null) return finish("Нужен верстак рядом.");
        a.bag.removeItemType(in,n);
        if(out==Items.TORCH) a.bag.removeItemType(Items.STICK,1);
        store(a,w,new ItemStack(out,amount));
        return finish("");
    }
    private static BlockPos find(ServerLevel w,StalkerEntity a,Block block,int r) {
        var origin=a.blockPosition();
        return BlockPos.betweenClosedStream(origin.offset(-r,-2,-r),origin.offset(r,4,r))
            .filter(q -> w.getChunkSource().hasChunk(q.getX() >> 4,q.getZ() >> 4)).filter(pos -> w.getBlockState(pos).is(block))
            .filter(pos -> !(block instanceof CropBlock crop) || crop.isMaxAge(w.getBlockState(pos)))
            .map(BlockPos::immutable).min(Comparator.comparingDouble(origin::distSqr)).orElse(null);
    }
    public String step(ServerPlayer p,StalkerEntity a) {
        var w=p.level();
        if(queue.isEmpty()) return "Нет задания.";
        if(!w.dimension().identifier().toString().equals(dimension) || ++stall>50) return finish("Путь недоступен. Я остановился.");
        String key=queue.getFirst();
        switch(key) {
            case "hut","riverside","bridge","light": return build(p,a,key);
            case "plant": {
                if(a.bag.countItem(Items.WHEAT_SEEDS)==0) return finish("Нужны семена пшеницы.");
                var base=a.blockPosition();
                var soil=BlockPos.betweenClosedStream(base.offset(-6,-1,-6),base.offset(6,-1,6))
                    .filter(q -> allowed(p,q) && allowed(p,q.above()) && w.isEmptyBlock(q.above()))
                    .filter(q -> {var b=w.getBlockState(q);return b.is(Blocks.FARMLAND) || b.is(Blocks.DIRT) || b.is(Blocks.GRASS_BLOCK);})
                    .map(BlockPos::immutable).min(Comparator.comparingDouble(base::distSqr)).orElse(null);
                if(soil==null) return finish("Не нашёл грядку.");
                if(!reach(a,soil)) return "";
                if(!w.getBlockState(soil).is(Blocks.FARMLAND)) {
                    int hoe=-1;
                    for(int i=0;i<36;i++) if(a.bag.getItem(i).is(net.minecraft.tags.ItemTags.HOES)) hoe=i;
                    if(hoe<0) return finish("Нужна мотыга.");
                    a.hand(hoe);
                    if(!w.setBlock(soil,Blocks.FARMLAND.defaultBlockState(),3)) return finish("Не получилось вспахать.");
                    a.getMainHandItem().hurtAndBreak(1,a,EquipmentSlot.MAINHAND);
                }
                if(!Blocks.WHEAT.defaultBlockState().canSurvive(w,soil.above()) ||
                    !w.setBlock(soil.above(),Blocks.WHEAT.defaultBlockState(),3)) return finish("Нужно больше света.");
                a.bag.removeItemType(Items.WHEAT_SEEDS,1);
                return finish("");
            }
            case "planks": return craft(a,w,Items.OAK_LOG,1,Items.OAK_PLANKS,4);
            case "sticks": return craft(a,w,Items.OAK_PLANKS,2,Items.STICK,4);
            case "torch": return craft(a,w,Items.COAL,1,Items.TORCH,4);
            case "bread": return craft(a,w,Items.WHEAT,3,Items.BREAD,1);
            case "cook","smelt": {
                var pos=find(w,a,Blocks.FURNACE,8);
                if(pos==null || !allowed(p,pos)) return finish("Поставь обычную печь рядом.");
                if(!reach(a,pos)) return "";
                Item in=key.equals("cook")?Items.BEEF:Items.RAW_IRON;
                if(!(w.getBlockEntity(pos) instanceof net.minecraft.world.Container furnace)
                    || !furnace.isEmpty() || a.bag.countItem(in)<1 || a.bag.countItem(Items.COAL)<1)
                    return finish("Нужны пустая печь, уголь и "+in);
                furnace.setItem(0,a.bag.removeItemType(in,Math.min(8,a.bag.countItem(in))));
                furnace.setItem(1,a.bag.removeItemType(Items.COAL,1));
                furnace.setChanged();
                return finish("");
            }
        }
        Block block=switch(key) {
            case "wood" -> Blocks.OAK_LOG; case "stone" -> Blocks.STONE; case "iron" -> Blocks.IRON_ORE;
            case "gold" -> Blocks.GOLD_ORE; case "diamond" -> Blocks.DIAMOND_ORE; case "coal" -> Blocks.COAL_ORE;
            case "farm" -> Blocks.WHEAT; default -> null;
        };
        if(block==null) return finish("Неизвестная цель.");
        return gather(p,a,block,false);
    }

    private String gather(ServerPlayer p,StalkerEntity a,Block block,boolean building) {
        var w=p.level();
        var pos=find(w,a,block,10);
        if(pos==null || !allowed(p,pos)) return finish("Нет доступной цели • "+block);
        if(!reach(a,pos)) return "";
        var state=w.getBlockState(pos);
        var hit=w.clip(new net.minecraft.world.level.ClipContext(a.getEyePosition(),net.minecraft.world.phys.Vec3.atCenterOf(pos),
            net.minecraft.world.level.ClipContext.Block.COLLIDER,net.minecraft.world.level.ClipContext.Fluid.NONE,a));
        if(hit.getType()!=net.minecraft.world.phys.HitResult.Type.MISS && !hit.getBlockPos().equals(pos)) return finish("Между мной и целью стена.");
        if(building && BlockPos.betweenClosedStream(pos.offset(-2,0,-2),pos.offset(2,6,2))
            .noneMatch(q -> w.getBlockState(q).is(Blocks.OAK_LEAVES))) return finish("Не вижу дуб с листвой. Дай мне доски.");
        if(pos.equals(a.blockPosition().below()) || pos.equals(p.blockPosition().below())) return finish("Не буду копать под ногами.");
        for(var dir:net.minecraft.core.Direction.values())
            if(w.getFluidState(pos.relative(dir)).is(net.minecraft.tags.FluidTags.LAVA)) return finish("Рядом лава!");
        int slot=-1;
        for(int i=0;i<36;i++) {
            var tool=a.bag.getItem(i);
            if(tool.isCorrectToolForDrops(state) && (slot<0 || tool.getDestroySpeed(state)>a.bag.getItem(slot).getDestroySpeed(state))) slot=i;
        }
        if(state.requiresCorrectToolForDrops() && slot<0) return finish("Нужна подходящая кирка.");
        if(slot>=0) a.hand(slot);
        var tool=slot>=0?a.getMainHandItem():ItemStack.EMPTY;
        var drops=Block.getDrops(state,w,pos,null,a,tool);
        if(block==Blocks.WHEAT) {
            var seeds=drops.stream().filter(s->s.is(Items.WHEAT_SEEDS)).findFirst();
            if(seeds.isEmpty() || !w.setBlock(pos,block.defaultBlockState(),3)) return finish("Не могу пересадить.");
            seeds.get().shrink(1);
        } else {
            if(!w.destroyBlock(pos,false,a)) return finish("Не могу добыть.");
            tool.hurtAndBreak(1,a,EquipmentSlot.MAINHAND);
        }
        drops.forEach(s -> store(a,w,s));
        a.swingForAttack(net.minecraft.world.InteractionHand.MAIN_HAND);
        if(building) { stall=0; return ""; }
        return finish("");
    }

    private static List<BlockPos> blueprint(String key,BlockPos base) {
        var plan=new ArrayList<BlockPos>();
        if(key.equals("hut")) {
            for(int h=0;h<4;h++) for(int i=-2;i<=2;i++) for(int j=-2;j<=2;j++) {
                if(h<3 && Math.abs(i)<2 && Math.abs(j)<2 || j==-2 && i==0 && h<2) continue;
                plan.add(base.offset(i,h,j));
            }
        } else for(int i=0;i<(key.equals("bridge")?6:1);i++) plan.add(base.south(i));
        return plan;
    }
    private String build(ServerPlayer p,StalkerEntity a,String key) {
        var w=p.level();
        boolean bridge=key.equals("bridge"),light=key.equals("light");
        boolean river=key.equals("riverside");
        if(river) key="hut";
        if(!started) {
            var origin=p.blockPosition().south(light?2:bridge?1:5).below(bridge?1:0);
            if(key.equals("hut")) {
                BlockPos site=null;
                for(int[] offset:new int[][]{{0,5},{5,0},{-5,0},{0,-5},{6,6},{-6,-6},{-6,6},{6,-6}}) {
                    var q=p.blockPosition().offset(offset[0],0,offset[1]);
                    if(river && BlockPos.betweenClosedStream(q.offset(-5,-1,-5),q.offset(5,-1,5))
                        .noneMatch(v -> allowed(p,v) && w.getBlockState(v).is(Blocks.WATER))) continue;
                    if(BlockPos.betweenClosedStream(q.offset(-2,0,-2),q.offset(2,3,2))
                        .allMatch(v -> allowed(p,v) && w.isEmptyBlock(v) && (v.getY()!=q.getY() || w.getBlockState(v.below()).isSolidRender()))) {
                        site=q; break;
                    }
                }
                if(site==null) return finish(river?"Не вижу ровного берега 5×5.":"Нужна площадка 5×5.");
                origin=site;
            }
            x=origin.getX(); y=origin.getY(); z=origin.getZ();
            for(var pos:blueprint(key,origin)) {
                if(!allowed(p,pos) || !w.isEmptyBlock(pos) || !bridge && pos.getY()==y && !w.getBlockState(pos.below()).isSolidRender())
                    return finish("Нужна свободная площадка к югу от тебя.");
            }
            started=true;
        }
        var plan=blueprint(key,new BlockPos(x,y,z));
        var pos=plan.get(index);
        var block=light?Blocks.TORCH:Blocks.OAK_PLANKS;
        int need=plan.size()-index;
        if(!light && a.bag.countItem(Items.OAK_PLANKS)<need && a.bag.countItem(Items.OAK_LOG)>0) {
            a.bag.removeItemType(Items.OAK_LOG,1); store(a,w,new ItemStack(Items.OAK_PLANKS,4)); return "";
        }
        if(key.equals("hut") && a.bag.countItem(Items.OAK_PLANKS)<need) return gather(p,a,Blocks.OAK_LOG,true);
        if(a.bag.countItem(block.asItem())<need) return finish("Нужно ещё "+(need-a.bag.countItem(block.asItem()))+" × "+block.asItem());
        if(!allowed(p,pos) || !w.isEmptyBlock(pos)) return finish("Место занято. Не буду ломать.");
        if(!reach(a,pos)) return "";
        if(!w.noCollision(new AABB(pos))) { a.getNavigation().moveTo(p,1); return ""; }
        if(!block.defaultBlockState().canSurvive(w,pos) || !w.setBlock(pos,block.defaultBlockState(),3)) return finish("Не могу поставить блок.");
        a.bag.removeItemType(block.asItem(),1);
        a.swingForAttack(net.minecraft.world.InteractionHand.MAIN_HAND);
        stall=0;
        return ++index==plan.size()?finish(""):"";
    }
}
