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
    public void clear() { resetWork(); pending.clear(); queue.clear(); index=stall=0; started=false; }
    public String describe() {
        if(pending.isEmpty()) return "Нет нового плана";
        if(pending.contains("hut") || pending.contains("riverside")) return "Дом 5×5 • 71 доска, рубка деревьев • "+pending;
        if(pending.contains("bridge")) return "Мост на юг • 6 досок • "+pending;
        return "План • "+pending;
    }
    public String propose(List<String> actions) {
        if(actions.isEmpty() || actions.size()>6 || !VERBS.containsAll(actions)) return "Не знаю такого плана.";
        pending.clear(); pending.addAll(actions);
        return describe()+" • расчистка "+(clearPath?"вкл.":"выкл.")+" [U] • подтверди в ПКМ → Поручения";
    }
    public String confirm(ServerPlayer p) {
        if(pending.isEmpty()) return "Нет нового плана.";
        resetWork(); queue.clear(); queue.addAll(pending); pending.clear();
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
        if(t.contains("дерев") || t.contains("дуб") || t.contains("бревн") || t.contains("дров") || t.contains("берёз") || t.contains("берез")) return "wood";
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
        resetWork(); started=false; stall=index=0;
        if(!error.isEmpty()) { lastProblem=error; queue.clear(); return error; }
        skills.xp+=5;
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
            .filter(pos -> !pos.equals(a.blockPosition().below()))
            .filter(pos -> !(block instanceof CropBlock crop) || crop.isMaxAge(w.getBlockState(pos)))
            .map(BlockPos::immutable).min(Comparator.comparingDouble(origin::distSqr)).orElse(null);
    }
    public String step(ServerPlayer p,StalkerEntity a) {
        var w=p.level();
        if(queue.isEmpty()) return "Нет задания.";
        if(!w.dimension().identifier().toString().equals(dimension) || ++stall>100) return finish("Путь недоступен. Я остановился.");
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
        if(key.equals("wood")) return tree(p,a,false);
        Block block=switch(key) {
            case "stone" -> Blocks.STONE; case "iron" -> Blocks.IRON_ORE;
            case "gold" -> Blocks.GOLD_ORE; case "diamond" -> Blocks.DIAMOND_ORE; case "coal" -> Blocks.COAL_ORE;
            case "farm" -> Blocks.WHEAT; default -> null;
        };
        if(block==null) return finish("Неизвестная цель.");
        return gather(p,a,block);
    }

    // Load the block registry only when the server starts physical work.
    private static final class Timber {
        static final Map<Block,Block> WOOD=Map.ofEntries(
            Map.entry(Blocks.OAK_LOG,Blocks.OAK_PLANKS),Map.entry(Blocks.BIRCH_LOG,Blocks.BIRCH_PLANKS),
            Map.entry(Blocks.SPRUCE_LOG,Blocks.SPRUCE_PLANKS),Map.entry(Blocks.JUNGLE_LOG,Blocks.JUNGLE_PLANKS),
            Map.entry(Blocks.DARK_OAK_LOG,Blocks.DARK_OAK_PLANKS),Map.entry(Blocks.ACACIA_LOG,Blocks.ACACIA_PLANKS),
            Map.entry(Blocks.CHERRY_LOG,Blocks.CHERRY_PLANKS),Map.entry(Blocks.PALE_OAK_LOG,Blocks.PALE_OAK_PLANKS),
            Map.entry(Blocks.MANGROVE_LOG,Blocks.MANGROVE_PLANKS));
    }
    public final Skills skills=new Skills();
    public boolean clearPath=true;
    public String activity="";
    public String lastProblem="";
    private final List<Long> trunk=new ArrayList<>();
    private long root;
    private String species="";
    private transient BlockPos breaking,lastFoot;
    private transient int swings,stuck;
    private int cleared;
    private void resetWork() {
        trunk.clear(); activity=""; lastProblem=""; breaking=lastFoot=null; swings=stuck=cleared=0;
    }
    private static boolean replaceable(ServerLevel w,BlockPos pos) {
        var b=w.getBlockState(pos);
        return b.isAir() || b.is(Blocks.SHORT_GRASS) || b.is(Blocks.TALL_GRASS) || b.is(Blocks.FERN)
            || b.is(Blocks.SNOW);
    }
    private boolean findTree(ServerPlayer p,StalkerEntity a) {
        var w=p.level();
        var center=a.blockPosition();
        var roots=BlockPos.betweenClosedStream(center.offset(-16,-4,-16),center.offset(16,4,16))
            .filter(q->w.getChunkSource().hasChunk(q.getX()>>4,q.getZ()>>4) && Timber.WOOD.containsKey(w.getBlockState(q).getBlock()))
            .filter(q->w.getBlockState(q.below()).is(net.minecraft.tags.BlockTags.DIRT))
            .map(BlockPos::immutable).sorted(Comparator.comparingDouble(center::distSqr)).toList();
        for(var base:roots) {
            var log=w.getBlockState(base).getBlock();
            if(!w.getBlockState(base.above()).is(log) || !w.getBlockState(base.above(2)).is(log)) continue;
            var logs=new LinkedHashSet<BlockPos>();
            var todo=new ArrayDeque<BlockPos>();
            todo.add(base); logs.add(base);
            boolean foliage=false, safe=true;
            while(!todo.isEmpty() && safe) {
                var current=todo.removeFirst();
                if(!allowed(p,current) || logs.size()>96) { safe=false; break; }
                for(var q:BlockPos.betweenClosed(current.offset(-1,-1,-1),current.offset(1,1,1))) {
                    if(q.getY()<base.getY() || !w.getChunkSource().hasChunk(q.getX()>>4,q.getZ()>>4)) continue;
                    var b=w.getBlockState(q);
                    if(b.is(net.minecraft.tags.BlockTags.LEAVES) && q.getY()>=base.getY()+3 &&
                        !b.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.PERSISTENT)) foliage=true;
                    if(!b.is(log) || logs.contains(q)) continue;
                    if(Math.abs(q.getX()-base.getX())>4 || Math.abs(q.getZ()-base.getZ())>4 ||
                        b.getValue(RotatedPillarBlock.AXIS)!=net.minecraft.core.Direction.Axis.Y) { safe=false; break; }
                    if(q.getY()==base.getY() && q.distSqr(base)>2) { safe=false; break; }
                    logs.add(q.immutable()); todo.add(q.immutable());
                }
            }
            if(!safe || !foliage) continue;
            species=log.getDescriptionId(); root=base.asLong();
            logs.stream().sorted(Comparator.comparingInt(BlockPos::getY)).forEach(q->trunk.add(q.asLong()));
            return true;
        }
        return false;
    }

    private String tree(ServerPlayer p,StalkerEntity a,boolean building) {
        if(trunk.isEmpty() && !findTree(p,a)) return finish("Нет дерева с листвой в радиусе 16. Подведи к лесу или дай доски.");
        var base=BlockPos.of(root);
        var pos=BlockPos.of(trunk.getFirst());
        var w=p.level();
        if(!allowed(p,pos) || !w.getBlockState(pos).getBlock().getDescriptionId().equals(species))
            return finish("Дерево изменилось. Остановился.");
        activity="Рублю дерево • осталось "+trunk.size();
        // Fell upper sections from the stump only after cutting through the base.
        if(!nearby(a,base) || pos.equals(base)) {
            var obstacle=approach(p,a,base);
            if(obstacle!=null) return obstacle;
        }
        String error=mine(p,a,pos);
        if(error!=null) return error;
        trunk.removeFirst();
        return building || !trunk.isEmpty()?"":finish("");
    }

    private static boolean nearby(StalkerEntity a,BlockPos pos) {
        return a.getEyePosition().distanceTo(net.minecraft.world.phys.Vec3.atCenterOf(pos))<=4.2;
    }
    // null means in reach, empty text means work is still in progress.
    private String approach(ServerPlayer p,StalkerEntity a,BlockPos goal) {
        var w=p.level();
        boolean close=nearby(a,goal);
        if(!close) {
            if(!a.blockPosition().equals(lastFoot)) { lastFoot=a.blockPosition(); stuck=0; }
            a.getNavigation().moveTo(goal.getX()+.5,goal.getY(),goal.getZ()+.5,1.05);
            if(++stuck<6) return "";
        }
        var end=net.minecraft.world.phys.Vec3.atCenterOf(goal);
        var hit=w.clip(new net.minecraft.world.level.ClipContext(a.getEyePosition(),end,
            net.minecraft.world.level.ClipContext.Block.COLLIDER,net.minecraft.world.level.ClipContext.Fluid.NONE,a));
        if(!close && (hit.getType()==net.minecraft.world.phys.HitResult.Type.MISS || hit.getBlockPos().equals(goal))) {
            var feet=a.position().add(0,.35,0);
            hit=w.clip(new net.minecraft.world.level.ClipContext(feet,end,
                net.minecraft.world.level.ClipContext.Block.COLLIDER,net.minecraft.world.level.ClipContext.Fluid.NONE,a));
        }
        if(hit.getType()==net.minecraft.world.phys.HitResult.Type.MISS || hit.getBlockPos().equals(goal)) {
            if(!close) return "";
            a.getNavigation().stop(); return null;
        }
        var pos=hit.getBlockPos();
        if(!nearby(a,pos)) return "";
        var b=w.getBlockState(pos);
        if(!clearPath || cleared>=16 || !(b.is(Blocks.STONE) || b.is(Blocks.DEEPSLATE) || b.is(Blocks.DIRT)
            || b.is(Blocks.GRASS_BLOCK) || b.is(Blocks.GRAVEL) || b.is(Blocks.SAND) || b.is(Blocks.CLAY)
            || b.is(net.minecraft.tags.BlockTags.LEAVES) && !b.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.PERSISTENT)))
            return finish("Проход закрыт • "+pos.toShortString());
        activity="Расчищаю • "+pos.toShortString();
        String error=mine(p,a,pos);
        if(error!=null) return error;
        cleared++; stuck=0;
        return "";
    }

    private String mine(ServerPlayer p,StalkerEntity a,BlockPos pos) {
        var w=p.level();
        if(!allowed(p,pos) || w.getBlockEntity(pos)!=null) return finish("Здесь нельзя копать.");
        var state=w.getBlockState(pos);
        if(state.isAir() || state.getDestroySpeed(w,pos)<0 || !state.getFluidState().isEmpty()) return finish("Блок недоступен.");
        if(pos.equals(a.blockPosition().below()) || w.players().stream().anyMatch(other->pos.equals(other.blockPosition().below())))
            return finish("Не буду копать под ногами.");
        for(var dir:net.minecraft.core.Direction.values())
            if(w.getFluidState(pos.relative(dir)).is(net.minecraft.tags.FluidTags.LAVA)) return finish("Рядом лава!");
        int slot=-1;
        float speed=1;
        for(int i=0;i<36;i++) {
            var tool=a.bag.getItem(i);
            if(tool.isEmpty() || state.requiresCorrectToolForDrops() && !tool.isCorrectToolForDrops(state)) continue;
            float rate=tool.getDestroySpeed(state);
            if(rate>speed || slot<0 && state.requiresCorrectToolForDrops()) { slot=i; speed=rate; }
        }
        if(state.requiresCorrectToolForDrops() && slot<0) return finish("Нужна подходящая кирка в рюкзаке.");
        if(slot>=0 && slot!=27) a.hand(slot);
        var tool=slot>=0?a.getMainHandItem():ItemStack.EMPTY;
        a.getNavigation().stop();
        a.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,net.minecraft.world.phys.Vec3.atCenterOf(pos));
        a.swingForAttack(net.minecraft.world.InteractionHand.MAIN_HAND);
        if(!pos.equals(breaking)) { breaking=pos; swings=0; }
        int count=skills.swings(state.getDestroySpeed(w,pos),speed);
        if(++swings<count) {
            w.destroyBlockProgress(a.getId(),pos,swings*9/count);
            w.playSound(null,pos,state.getSoundType().getHitSound(),net.minecraft.sounds.SoundSource.BLOCKS,.5f,1);
            return "";
        }
        swings=0; breaking=null;
        w.destroyBlockProgress(a.getId(),pos,-1);
        var drops=Block.getDrops(state,w,pos,null,a,tool);
        if(state.is(Blocks.WHEAT)) {
            var seeds=drops.stream().filter(s->s.is(Items.WHEAT_SEEDS)).findFirst();
            if(seeds.isEmpty() || !w.setBlock(pos,Blocks.WHEAT.defaultBlockState(),3)) return finish("Не могу пересадить.");
            seeds.get().shrink(1);
        } else {
            if(!w.destroyBlock(pos,false,a)) return finish("Не могу добыть.");
            tool.hurtAndBreak(1,a,EquipmentSlot.MAINHAND);
        }
        drops.forEach(s -> store(a,w,s));
        stall=0; skills.xp++;
        return null;
    }

    private String gather(ServerPlayer p,StalkerEntity a,Block block) {
        var pos=find(p.level(),a,block,10);
        if(pos==null || !allowed(p,pos)) return finish("Нет доступной цели • "+block);
        activity="Добыча • "+pos.toShortString();
        String result=approach(p,a,pos);
        if(result!=null) return result;
        result=mine(p,a,pos);
        return result==null?finish(""):result;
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
    private static boolean site(ServerPlayer p,StalkerEntity a,BlockPos base,boolean river) {
        var w=p.level();
        for(var pos:BlockPos.betweenClosed(base.offset(-2,0,-2),base.offset(2,3,2))) {
            if(!allowed(p,pos) || !replaceable(w,pos)) return false;
            if(pos.getY()==base.getY() && !w.getBlockState(pos.below()).isSolidRender()) return false;
        }
        if(!w.getEntities(a,new AABB(base.offset(-2,0,-2)).expandTowards(4,3,4),
            e->e instanceof net.minecraft.world.entity.LivingEntity).isEmpty()) return false;
        if(!w.getBlockState(base.north(3).below()).isSolidRender() || !replaceable(w,base.north(3))
            || !replaceable(w,base.north(3).above())) return false;
        return !river || BlockPos.betweenClosedStream(base.offset(-6,-2,-6),base.offset(6,-1,6))
            .anyMatch(v->allowed(p,v) && w.getBlockState(v).is(Blocks.WATER));
    }
    private BlockPos findSite(ServerPlayer p,StalkerEntity a,boolean river) {
        var origin=p.blockPosition();
        for(int r=4;r<=15;r++) for(int t=-r;t<=r;t++) for(int dy:new int[]{0,1,-1,2,-2})
            for(var pos:List.of(origin.offset(t,dy,r),origin.offset(t,dy,-r),origin.offset(r,dy,t),origin.offset(-r,dy,t)))
                if(site(p,a,pos,river)) return pos;
        return null;
    }
    private static int boards(StalkerEntity a) {
        int count=0;
        for(var b:Timber.WOOD.values()) count+=a.bag.countItem(b.asItem());
        return count;
    }
    private String build(ServerPlayer p,StalkerEntity a,String key) {
        var w=p.level();
        boolean bridge=key.equals("bridge"),light=key.equals("light"),hut=!bridge&&!light;
        if(!started) {
            var origin=hut?findSite(p,a,key.equals("riverside")):p.blockPosition().south(light?2:1).below(bridge?1:0);
            if(origin==null) return finish("Нужна ровная площадка 5×5 и выход на север в радиусе 15.");
            x=origin.getX(); y=origin.getY(); z=origin.getZ();
            started=true;
        }
        var base=new BlockPos(x,y,z);
        var plan=blueprint(hut?"hut":key,base);
        if(index<0 || index>=plan.size()) return finish("Повтори план стройки.");
        int need=plan.size()-index;
        if(!trunk.isEmpty()) return tree(p,a,true);
        int stock=boards(a);
        if(!light && stock<need) {
            for(var pair:Timber.WOOD.entrySet()) if(a.bag.countItem(pair.getKey().asItem())>0) {
                if(a.bag.countItem(pair.getKey().asItem())>1 && !a.bag.canAddItem(new ItemStack(pair.getValue(),4)))
                    return finish("Освободи место в рюкзаке.");
                a.bag.removeItemType(pair.getKey().asItem(),1);
                store(a,w,new ItemStack(pair.getValue(),4));
                stall=0; activity="Доски • "+(stock+4)+" / "+need;
                return "";
            }
            if(hut) return tree(p,a,true);
            return finish("Нужно ещё досок • "+(need-stock));
        }
        if(hut && index==0 && !site(p,a,base,key.equals("riverside"))) {
            started=false;
            return "";
        }
        var block=light?Blocks.TORCH:Timber.WOOD.values().stream().filter(b->a.bag.countItem(b.asItem())>0).findFirst().orElseThrow();
        if(light && a.bag.countItem(Items.TORCH)==0) return finish("Дай мне факел.");
        var pos=plan.get(index);
        activity="Стройка • "+index+" / "+plan.size();
        if(!allowed(p,pos) || !replaceable(w,pos)) return finish("Место занято • "+pos.toShortString());
        if(hut) {
            // Build from the interior so a completed wall cannot block the next corner.
            var center=net.minecraft.world.phys.Vec3.atBottomCenterOf(base);
            double distance=a.position().distanceTo(center);
            if(distance>2.25) {
                var result=approach(p,a,base);
                if(result!=null) return result;
                a.getNavigation().moveTo(x+.5,y,z+.5,1.05);
                return "";
            }
            a.getNavigation().stop();
            // Pathfinding can report success a block short of the building footprint.
            if(distance>1.05) {
                a.getMoveControl().setWantedPosition(center.x,center.y,center.z,.8);
                return "";
            }
        } else if(!reach(a,pos)) return "";
        if(!w.getEntities(a,new AABB(pos),e->e instanceof net.minecraft.world.entity.LivingEntity).isEmpty()
            || a.getBoundingBox().intersects(new AABB(pos))) {
            activity="Освободи • "+pos.toShortString();
            if(!hut) a.getNavigation().moveTo(p,1);
            return "";
        }
        if(!block.defaultBlockState().canSurvive(w,pos) || !w.setBlock(pos,block.defaultBlockState(),3))
            return finish("Не могу поставить блок.");
        a.bag.removeItemType(block.asItem(),1);
        a.swingForAttack(net.minecraft.world.InteractionHand.MAIN_HAND);
        stall=0;
        if(++index<plan.size()) return "";
        return finish("");
    }
}
