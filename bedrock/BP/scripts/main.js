import { world, system } from "@minecraft/server";
import { ActionFormData, ModalFormData } from "@minecraft/server-ui";

const TYPE = "ys:stalker";
const hint = "Телефон • присядь и смотри прямо вверх 2 секунды.";
const read = k => world.getDynamicProperty("ys:" + k);
const save = (k, v) => world.setDynamicProperty("ys:" + k, v);
const trust = () => Number(read("trust") ?? 0);
const names = ["Маска", "Образ 1", "Образ 2", "Образ 3"];
const actor = () => read("actor") ? world.getEntity(String(read("actor"))) : undefined;
const near = (p, e) => e?.isValid && p.dimension.id === e.dimension.id &&
    Math.hypot(p.location.x-e.location.x, p.location.y-e.location.y, p.location.z-e.location.z) <= 3;
let active, busy = false, hold = 0, lastTalk = -500;

function say(p, line) {
    p.sendMessage("§d" + (trust() < 30 ? "Незнакомец" : "Сталкер") + " §8› §f" + line);
    p.playSound("random.orb", {volume:0.35, pitch:0.8});
}

function sync(e) {
    e.setProperty("ys:look", Number(read("skin") ?? 0));
    e.setProperty("ys:pose", 0);
    e.triggerEvent(read("wait") ? "ys:stay" : "ys:go");
}

function gain(p, n) {
    const old = trust();
    save("trust", Math.min(100, old+n));
    if (old < 30 && trust() >= 30) {
        save("skin", 3);
        actor()?.setProperty("ys:look", 3);
        say(p, "Ладно. Сниму маску. Только не смейся.");
    }
    p.onScreenDisplay.setActionBar("§dДоверие  " + trust() + " / 100");
}

// Only use open spots over a floor. Never move the player or edit blocks.
function spot(p, distance, close) {
    const dir = p.getViewDirection();
    const a = Math.atan2(dir.z, dir.x);
    const origin = p.location;
    for (const offset of close ? [0] : [0, .6, -.6, 1.5, -1.5, 3.14]) {
        for (const dy of close ? [0] : [0, 1, -1, 2, -2]) {
            const pos = {x:origin.x+Math.cos(a+offset)*distance,
                y:Math.floor(origin.y)+dy, z:origin.z+Math.sin(a+offset)*distance};
            try {
                const b = p.dimension.getBlock(pos);
                const floor = b?.below();
                if (b?.isAir && b.above()?.isAir && floor && !floor.isAir && !floor.isLiquid &&
                    !/cactus|fire|magma|campfire|powder_snow/.test(floor.typeId)) return pos;
            } catch { /* outside world limits */ }
        }
    }
}

function call(p) {
    const pos = spot(p, 2.4, false) ?? spot(p, 1.7, false);
    if (!pos) return p.sendMessage("Нужна ровная площадка. Выйди на открытое место и выбери «Позвать».");
    let e = actor();
    if (!e) {
        e = p.dimension.spawnEntity(TYPE, pos);
        save("actor", e.id);
    }
    const tame = e.getComponent("minecraft:tameable");
    if (tame && !tame.isTamed) tame.tame(p);
    e.triggerEvent("ys:bond");
    e.teleport(pos, {dimension:p.dimension, facingLocation:p.location});
    save("wait", false);
    sync(e);
}

function finish() {
    const s = active;
    active = undefined;
    if (!s?.e.isValid) return;
    sync(s.e);
    if (s.e.dimension.id === s.dim)
        s.e.tryTeleport(s.back, {checkForBlocks:true, facingLocation:s.face});
}

function gesture(p, id) {
    const e = actor();
    if (!near(p,e)) return say(p,"Подойди ко мне на три блока или ближе.");
    if (trust() < [0,45,70,30,40][id]) return say(p,"Давай ещё немного пообщаемся.");
    const pos = spot(p, id===2 ? 1.05 : 1.25, true);
    if (!pos || Math.abs(p.getViewDirection().y) > .72)
        return p.sendMessage("Посмотри прямо перед собой на ровной площадке.");
    const back = e.location;
    if (!e.tryTeleport(pos,{checkForBlocks:true, facingLocation:p.location}))
        return p.sendMessage("Здесь тесно. Попробуй на открытом месте.");
    e.triggerEvent("ys:stay");
    e.setProperty("ys:pose", id);
    active = {p,e,back,dim:e.dimension.id,face:p.location,end:system.currentTick+60};
    p.onScreenDisplay.setActionBar("§dОтойди или коснись спутника, чтобы остановиться");
    system.runTimeout(()=>{
        if (active?.e !== e || !e.isValid || !p.isValid || !near(p,e)) return;
        p.playSound("random.orb",{pitch:1.6});
        for (const side of [-.42,.42]) {
            const {x,y,z}=e.location;
            e.dimension.spawnParticle("minecraft:heart_particle",{x:x+side,y:y+1.94,z});
        }
    },20);
}

function reply(p, text) {
    const s = text.toLowerCase();
    if (/оставь|подожди|стой/.test(s)) {
        save("wait",true);
        actor()?.triggerEvent("ys:stay");
        return "Хорошо, я подожду здесь.";
    }
    if (/ты где|где ты/.test(s)) {
        const e=actor();
        return e ? "Я в "+e.dimension.id+" • "+[e.location.x,e.location.y,e.location.z].map(Math.floor).join(", ") : "Далеко. Нажми «Позвать» в телефоне.";
    }
    if (/страш|боюсь/.test(s)) return "Я рядом. Если хочешь, вместе дождёмся рассвета.";
    if (/люблю|скуча/.test(s)) return trust()>=70 ? "Я тоже. Иди ко мне." : "Ты правда так думаешь?..";
    if (/привет|здрав/.test(s)) return trust()<30 ? "Ты меня видишь?" : "Привет. Как прошёл день?";
    if (/как дела|как ты/.test(s)) return "Уже лучше. Мне нравится, когда ты пишешь.";
    if (/спасибо/.test(s)) return "Можешь всегда на меня рассчитывать.";
    return trust()<30 ? "Я слушаю. Продолжай." : "Хочешь прогуляться вместе?";
}

async function menu(p) {
    if (!p.isValid || busy || (read("owner") && p.id!==read("owner"))) return;
    if (active) { finish(); return; }
    busy=true;
    try {
        if (!read("owner")) {
            const r = await new ActionFormData().title("§dYandere Stalker")
                .body("В этом мире кто-то есть.\n\n"+hint+"\n\nДля одного игрока. Выбор сохраняется в мире.")
                .button("Знакомство • в маске").button("Сразу вместе • доверие 100").show(p);
            if (r.canceled || !p.isValid) return;
            const quick = r.selection===1;
            save("owner",p.id);
            save("trust",quick?100:0);
            save("skin",quick?3:0);
            call(p);
            say(p,quick?"Я скучал. Напишешь мне?":"Я вижу тебя.");
            if (!quick) { p.playSound("ambient.cave"); return; }
        }
        while (p.isValid) {
            const f = new ActionFormData().title("§dВместе   §f♡ "+trust())
                .body((read("last") || "Напиши мне…")+"\n\n"+hint)
                .button("Сообщения").button("Близость").button("Внешность")
                .button("Позвать к себе").button(read("wait")?"Иди за мной":"Подожди здесь")
                .button("Подарить мак или хлеб из руки");
            const r = await f.show(p);
            if (r.canceled || !p.isValid) return;
            if (r.selection===0) {
                const m = await new ModalFormData().title("Личные сообщения")
                    .textField("Ответы по ключевым словам • без интернета","Привет, как ты?").show(p);
                if (m.canceled || !p.isValid) continue;
                const text=String(m.formValues?.[0]??"").replace(/§.|[\r\n]/g,"").trim().slice(0,100);
                if (!text) continue;
                const answer=reply(p,text);
                save("last","§7Я › "+text+"\n§dОн › §f"+answer);
                if (system.currentTick-lastTalk>=100) { gain(p,10); lastTalk=system.currentTick; }
                say(p,answer);
            } else if (r.selection===1) {
                const a=new ActionFormData().title("Близость • "+trust()).body("Встань рядом и смотри на меня от первого лица.");
                for (const name of ["Обнять • 45","Поцеловать • 70","За руку • 30","Погладить • 40"]) a.button(name);
                const v=await a.show(p);
                if (v.canceled || !p.isValid) continue;
                gesture(p,Number(v.selection)+1);
                return;
            } else if (r.selection===2) {
                const a=new ActionFormData().title("Внешность").body("Маска снимается при доверии 30.");
                names.forEach((name,i)=>a.button(name,"textures/entity/ys/"+(i?"human"+(i-1):"shadow")));
                const v=await a.show(p);
                if (v.canceled || !p.isValid) continue;
                if (trust()<30) { say(p,"Мне пока спокойнее в маске."); continue; }
                save("skin",v.selection);
                actor()?.setProperty("ys:look",Number(v.selection));
                return;
            } else if (r.selection===3) { call(p); return; }
            else if (r.selection===4) {
                const wait=!read("wait");
                save("wait",wait);
                actor()?.triggerEvent(wait?"ys:stay":"ys:go");
                say(p,wait?"Буду ждать здесь.":"Идём!");
                return;
            } else {
                const bag=p.getComponent("minecraft:inventory")?.container;
                const slot=p.selectedSlotIndex;
                const item=bag?.getItem(slot);
                if (!near(p,actor()) || !item || !["minecraft:poppy","minecraft:bread","minecraft:red_flower"].includes(item.typeId)
                    || item.nameTag || item.getLore().length) return say(p,"Подойди с обычным маком или хлебом в руке.");
                if (item.amount>1) { item.amount--; bag.setItem(slot,item); }
                else bag.setItem(slot,undefined);
                gain(p,20);
                say(p,"Это мне? Спасибо!");
                return;
            }
        }
    } catch (error) {
        console.warn("YS menu: "+error);
        if (p.isValid) p.sendMessage(hint);
    } finally { busy=false; }
}

world.afterEvents.playerSpawn.subscribe(({player, initialSpawn})=>{
    if (!initialSpawn) return;
    system.runTimeout(()=>{
        if (!player.isValid) return;
        player.sendMessage(hint);
        if (!read("owner")) menu(player);
    },60);
});
world.beforeEvents.playerInteractWithEntity.subscribe(ev=>{
    if (ev.target.typeId!==TYPE) return;
    ev.cancel=true;
    const p=ev.player;
    system.run(()=>menu(p));
});
world.afterEvents.entityLoad.subscribe(({entity})=>{
    if (entity.typeId!==TYPE) return;
    system.run(()=>{
        if (!entity.isValid) return;
        if (entity.id!==read("actor")) entity.remove();
        else if (!active) sync(entity);
    });
});
system.runInterval(()=>{
    if (active && (!active.p.isValid || !near(active.p,active.e) || system.currentTick>=active.end)) finish();
    const p=world.getAllPlayers().find(x=>!read("owner") || read("owner")===x.id);
    if (!p || !p.isSneaking || p.getViewDirection().y<.88) { hold=0; return; }
    if (++hold===10) menu(p);
},4);
