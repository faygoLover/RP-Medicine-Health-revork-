package faygolover.rpmedicine.gametest;

import faygolover.rpcore.api.ExaminableBody;
import faygolover.rpcore.api.RpCoreAPI;
import faygolover.rpmedicine.RpMedicine;
import faygolover.rpmedicine.core.BodyPart;
import faygolover.rpmedicine.core.BodyPartState;
import faygolover.rpmedicine.core.Dressing;
import faygolover.rpmedicine.core.Limbs;
import faygolover.rpmedicine.core.MedicalState;
import faygolover.rpmedicine.core.Wound;
import faygolover.rpmedicine.core.WoundType;
import faygolover.rpmedicine.entity.BodyStubEntity;
import faygolover.rpmedicine.entity.CorpseEntity;
import faygolover.rpmedicine.item.ProstheticItem;
import faygolover.rpmedicine.menu.SearchMenu;
import faygolover.rpmedicine.network.PanelActionPacket;
import faygolover.rpmedicine.registry.ModItems;
import faygolover.rpmedicine.server.ActionManager;
import faygolover.rpmedicine.server.ButcherService;
import faygolover.rpmedicine.server.CarryService;
import faygolover.rpmedicine.server.CorpseService;
import faygolover.rpmedicine.server.DownedService;
import faygolover.rpmedicine.server.Medical;
import faygolover.rpmedicine.server.PanelActions;
import faygolover.rpmedicine.server.SearchService;
import faygolover.rpmedicine.server.StubService;
import faygolover.rpmedicine.server.TreatmentService;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

import static faygolover.rpmedicine.gametest.MedicalGameTests.*;

/** Трупы: тело после смерти с ранами и вещами, убитая заглушка, запрет лечения, уборка ведущим, чужие трупы. */
@GameTestHolder(RpMedicine.MODID)
@PrefixGameTestTemplate(false)
public final class CorpseGameTests {
    private CorpseGameTests() {}

    private static List<CorpseEntity> corpses(GameTestHelper h, Vec3 at) {
        return h.getLevel().getEntitiesOfClass(CorpseEntity.class, new AABB(at, at).inflate(2));
    }

    private static int onGround(GameTestHelper h, Vec3 at) {
        return h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(at, at).inflate(3)).size();
    }

    private static void wound(MedicalState m, BodyPart p, double severity) {
        m.part(p).wounds.add(new Wound(WoundType.CUT, severity));
    }

    private static void quit(GameTestHelper h, ServerPlayer p) {
        h.getLevel().getServer().getPlayerList().remove(p);
    }

    /** Умер: одно тело, вещи в тех же ячейках, на земле ничего, раны и кровь как были. Сохранение их держит. */
    @GameTest(template = T, batch = "corpses", timeoutTicks = 60)
    public static void deathLeavesCorpse(GameTestHelper h) {
        noDeath(false);
        ServerPlayer p = player(h, 2.5, 2.5);
        Vec3 at = p.position();
        p.getInventory().setItem(5, new ItemStack(Items.APPLE, 7));
        p.getInventory().setItem(20, new ItemStack(Items.APPLE, 3));
        p.getInventory().setItem(39, new ItemStack(Items.IRON_HELMET));
        p.getInventory().setItem(40, new ItemStack(Items.SHIELD));
        wound(state(p), BodyPart.LEFT_THIGH, 60);
        DownedService.kill(p, DownedService.FINISHED, null);
        h.assertTrue(p.isDeadOrDying(), "игрок умер");
        h.runAfterDelay(3, () -> {
            List<CorpseEntity> list = corpses(h, at);
            h.assertTrue(list.size() == 1, "одно тело, было " + list.size());
            CorpseEntity c = list.get(0);
            h.assertTrue(onGround(h, at) == 0, "на земле лежит вещей: " + onGround(h, at));
            h.assertTrue(p.getInventory().isEmpty(), "у игрока вещей нет");
            items(h, c);
            CorpseEntity again = CorpseEntity.create(h.getLevel());
            again.load(c.saveWithoutId(new CompoundTag()));
            items(h, again);
            h.assertTrue(again.death().equals(c.death()), "запись о смерти после загрузки");
            h.assertTrue(again.state().part(BodyPart.LEFT_THIGH).totalSeverity() == 60, "рана после загрузки");
            h.assertFalse(c.hurt(c.damageSources().generic(), 100), "труп неуязвим");
            c.kill();
            h.assertFalse(c.isRemoved(), "/kill труп не убирает");
            c.discard();
            quit(h, p);
            h.succeed();
        });
    }

    private static void items(GameTestHelper h, CorpseEntity c) {
        h.assertTrue(c.inventory().getItem(5).getCount() == 7 && c.inventory().getItem(20).getCount() == 3, "яблоки в своих ячейках");
        h.assertTrue(c.inventory().getItem(39).is(Items.IRON_HELMET), "шлем надет");
        h.assertTrue(c.inventory().getItem(40).is(Items.SHIELD), "щит во второй руке");
    }

    /** keepInventory: тело есть, вещей в нём нет, у игрока всё осталось. */
    @GameTest(template = T, batch = "corpses_keep", timeoutTicks = 60)
    public static void keepInventoryNoCopies(GameTestHelper h) {
        noDeath(false);
        ServerPlayer p = player(h, 2.5, 2.5);
        Vec3 at = p.position();
        p.getInventory().setItem(5, new ItemStack(Items.APPLE, 7));
        var rule = h.getLevel().getGameRules().getRule(GameRules.RULE_KEEPINVENTORY);
        rule.set(true, h.getLevel().getServer());
        try {
            DownedService.kill(p, DownedService.FINISHED, null);
        } finally {
            rule.set(false, h.getLevel().getServer());
        }
        h.runAfterDelay(3, () -> {
            List<CorpseEntity> list = corpses(h, at);
            h.assertTrue(list.size() == 1, "одно тело, было " + list.size());
            h.assertTrue(list.get(0).inventory().isEmpty(), "вещи не удвоились");
            h.assertTrue(p.getInventory().getItem(5).getCount() == 7, "вещи у игрока");
            list.get(0).discard();
            p.getInventory().clearContent();
            quit(h, p);
            h.succeed();
        });
    }

    /** Убили тело вышедшего: на его месте труп с вещами, владелец входит мёртвым и второго тела не оставляет. */
    @GameTest(template = T, batch = "corpses", timeoutTicks = 80)
    public static void killedStubBecomesCorpse(GameTestHelper h) {
        noDeath(false);
        ServerPlayer p = player(h, 2.5, 2.5);
        Vec3 at = p.position();
        p.getInventory().setItem(5, new ItemStack(Items.APPLE, 7));
        MedicalState m = state(p);
        m.down = MedicalState.Down.FAINT;
        m.painShock = true;
        StubService.onLogout(p);
        List<BodyStubEntity> stubs = h.getLevel().getEntitiesOfClass(BodyStubEntity.class, new AABB(at, at).inflate(2));
        h.assertTrue(stubs.size() == 1, "одна заглушка, было " + stubs.size());
        DownedService.lethal(stubs.get(0), DownedService.FINISHED, null, true);
        h.runAfterDelay(3, () -> {
            h.assertTrue(stubs.get(0).isRemoved(), "заглушки нет");
            h.assertTrue(corpses(h, at).size() == 1, "одно тело, было " + corpses(h, at).size());
            h.assertTrue(corpses(h, at).get(0).inventory().getItem(5).getCount() == 7, "вещи в трупе");
            StubService.onLogin(p);
            h.assertTrue(p.isDeadOrDying(), "владелец вошёл мёртвым");
            h.runAfterDelay(3, () -> {
                h.assertTrue(corpses(h, at).size() == 1, "второго тела нет, было " + corpses(h, at).size());
                h.assertTrue(onGround(h, at) == 0 && p.getInventory().isEmpty(), "вещи не удвоились");
                corpses(h, at).forEach(CorpseEntity::discard);
                quit(h, p);
                h.succeed();
            });
        });
    }

    /** Труп не лечат, но осматривают сканером, волокут и обыскивают; убирает только ведущий, вещи выпадают. */
    @GameTest(template = T, batch = "corpses", timeoutTicks = 400)
    public static void corpseActions(GameTestHelper h) {
        noDeath(false);
        noErrors();
        ServerPlayer p = player(h, 2.5, 2.5);
        ServerPlayer medic = player(h, 3.5, 2.5);
        Vec3 at = p.position();
        p.getInventory().setItem(5, new ItemStack(Items.APPLE, 7));
        wound(state(p), BodyPart.LEFT_THIGH, 60);
        DownedService.kill(p, DownedService.FINISHED, null);
        h.runAfterDelay(3, () -> {
            CorpseEntity c = corpses(h, at).get(0);
            h.assertTrue(CorpseService.isCorpse(c) && Medical.isPatient(c) && Medical.isDown(c), "труп осматривается");
            medic.getInventory().setItem(0, new ItemStack(ModItems.BANDAGE.get()));
            medic.getInventory().selected = 0;
            TreatmentService.startWithItem(medic, c, 0, BodyPart.LEFT_THIGH);
            h.assertFalse(ActionManager.isBusy(medic), "бинтовать труп нельзя");
            medic.getInventory().clearContent();
            h.assertTrue(CarryService.pickUp(medic, c), "труп волокут");
            CarryService.dropCarried(medic);
            c.moveTo(at.x, at.y, at.z);
            PanelActions.handle(medic, new PanelActionPacket(c.getId(), PanelActionPacket.Kind.REMOVE_CORPSE, BodyPart.CHEST, -1));
            h.assertFalse(c.isRemoved(), "не ведущий тело не уберёт");
            SearchService.start(medic, c);
            h.runAfterDelay(220, () -> {
                h.assertTrue(medic.containerMenu instanceof SearchMenu, "обыск открыт");
                medic.closeContainer();
                h.assertTrue(c.state().part(BodyPart.LEFT_THIGH).wounds.get(0).dressing == Dressing.NONE, "рана не тронута");
                h.assertTrue(c.state().part(BodyPart.LEFT_THIGH).totalSeverity() == 60, "раны трупа не заживают");
                CorpseService.removeAround(h.getLevel(), new AABB(at, at).inflate(2));
                h.assertTrue(c.isRemoved(), "ведущий убрал тело");
                int apples = h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(at, at).inflate(3)).stream()
                        .filter(i -> i.getItem().is(Items.APPLE)).mapToInt(i -> i.getItem().getCount()).sum();
                h.assertTrue(apples == 7, "вещи выпали: " + apples);
                h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(at, at).inflate(3)).forEach(ItemEntity::discard);
                quit(h, p);
                remove(h, medic);
                h.succeed();
            });
        });
    }

    private static int dropped(GameTestHelper h, Vec3 at, Item item) {
        return h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(at, at).inflate(4)).stream()
                .filter(i -> i.getItem().is(item)).mapToInt(i -> i.getItem().getCount()).sum();
    }

    /** Разделка: вещи, положенные между стадиями, не пропадают; целый протез падает с износом, сломанный — нет. */
    @GameTest(template = T, batch = "corpses", timeoutTicks = 60)
    public static void butcherKeepsItems(GameTestHelper h) {
        noDeath(false);
        noErrors();
        ServerPlayer p = player(h, 2.5, 2.5);
        ServerPlayer cook = player(h, 3.5, 2.5);
        Vec3 at = p.position();
        MedicalState m = state(p);
        Limbs.removePart(m, BodyPart.LEFT_SHIN);
        m.part(BodyPart.LEFT_SHIN).prosthesis = BodyPartState.Prosthesis.MECHANICAL_LEG;
        m.part(BodyPart.LEFT_SHIN).prosthesisDurability = 40;
        Limbs.removePart(m, BodyPart.RIGHT_FOREARM);
        m.part(BodyPart.RIGHT_FOREARM).prosthesis = BodyPartState.Prosthesis.HOOK;
        m.part(BodyPart.RIGHT_FOREARM).prosthesisDurability = 0;
        DownedService.kill(p, DownedService.FINISHED, null);
        h.runAfterDelay(3, () -> {
            CorpseEntity c = corpses(h, at).get(0);
            ButcherService.finishStage(cook, c, 0, ItemStack.EMPTY);
            h.assertTrue(c.butcherStage() == 1 && c.state().bloodVolume <= 200, "кровь спущена");
            c.inventory().setItem(3, new ItemStack(Items.APPLE, 4));
            ButcherService.finishStage(cook, c, 1, ItemStack.EMPTY);
            h.assertTrue(dropped(h, at, Items.APPLE) == 4, "положенное после первой стадии выпало");
            h.assertTrue(dropped(h, at, ModItems.MECHANICAL_LEG.get()) == 1, "протез снят");
            h.assertTrue(dropped(h, at, ModItems.PROSTHETIC_HOOK.get()) == 0, "сломанный протез не выпал");
            ItemStack leg = h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(at, at).inflate(4)).stream()
                    .map(ItemEntity::getItem).filter(i -> i.is(ModItems.MECHANICAL_LEG.get())).findFirst().orElseThrow();
            h.assertTrue(Math.abs(ProstheticItem.durability(leg) - 40) < 0.01, "износ остался: " + ProstheticItem.durability(leg));
            ButcherService.finishStage(cook, c, 2, ItemStack.EMPTY);
            ButcherService.finishStage(cook, c, 3, ItemStack.EMPTY);
            h.assertTrue(c.isRemoved(), "тело разделано");
            h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(at, at).inflate(4)).forEach(ItemEntity::discard);
            quit(h, p);
            remove(h, cook);
            h.succeed();
        });
    }

    private static CompoundTag item(String id, int count, int slot) {
        CompoundTag t = new CompoundTag();
        t.putString("id", id);
        t.putByte("Count", (byte) count);
        if (slot >= 0) t.putByte("Slot", (byte) slot);
        return t;
    }

    /** Тело удалённого мода Corpse: владелец, место и все вещи те же, снаряжение «для вида» не удваивается. */
    @GameTest(template = T, batch = "corpses", timeoutTicks = 60)
    public static void oldCorpseConverts(GameTestHelper h) {
        noErrors();
        Vec3 at = Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(2, 2, 2)));
        UUID owner = UUID.randomUUID();
        CompoundTag d = new CompoundTag();
        d.putUUID("PlayerUuid", owner);
        d.putString("PlayerName", "OldOne");
        d.putLong("Timestamp", System.currentTimeMillis() - 3_600_000L);
        ListTag main = new ListTag(), armor = new ListTag(), off = new ListTag(), items = new ListTag(), look = new ListTag();
        for (int i = 0; i < 35; i++) main.add(item("minecraft:apple", i + 1, i));
        armor.add(item("minecraft:iron_helmet", 1, 3));
        off.add(item("minecraft:shield", 1, 0));
        items.add(item("minecraft:air", 0, -1));
        items.add(item("minecraft:stick", 5, -1));
        items.add(item("minecraft:bone", 6, -1));
        look.add(item("minecraft:iron_helmet", 1, -1));
        d.put("MainInventory", main);
        d.put("ArmorInventory", armor);
        d.put("OffHandInventory", off);
        d.put("Items", items);
        d.put("Equipment", look);
        CompoundTag tag = new CompoundTag();
        tag.putString("id", "rpmedicine:corpse");
        tag.put("Death", d);
        ListTag pos = new ListTag();
        for (double v : new double[]{at.x, at.y, at.z}) pos.add(DoubleTag.valueOf(v));
        tag.put("Pos", pos);
        CorpseEntity c = (CorpseEntity) EntityType.loadEntityRecursive(tag, h.getLevel(), e -> e);
        h.assertTrue(c != null && c.position().distanceTo(at) < 0.01, "место то же");
        // Второй раз — уже из нашего сохранения.
        CompoundTag saved = new CompoundTag();
        h.assertTrue(c.saveAsPassenger(saved) && !saved.contains("Death"), "сохраняется как наш труп");
        c = (CorpseEntity) EntityType.loadEntityRecursive(saved, h.getLevel(), e -> e);
        h.assertTrue(owner.equals(c.ownerId()) && c.ownerName().equals("OldOne"), "владелец тот же");
        for (int i = 0; i < 35; i++) h.assertTrue(c.inventory().getItem(i).getCount() == i + 1, "ячейка " + i);
        h.assertTrue(c.inventory().getItem(35).is(Items.STICK) && c.inventory().getItem(39).is(Items.IRON_HELMET)
                && c.inventory().getItem(40).is(Items.SHIELD), "лишнее — в свободную ячейку, броня и вторая рука на местах");
        h.assertTrue(c.curios.size() == 1 && c.curios.get(0).stack().getCount() == 6, "не влезло — отдельно, шлем не удвоен");
        h.assertTrue(Medical.isDown(c) && CorpseService.isCorpse(c), "мёртв");
        h.succeed();
    }

    /** Кровь берут и у трупа, пока её хватает на пакет. */
    @GameTest(template = T, batch = "corpses", timeoutTicks = 1400)
    public static void bloodFromCorpse(GameTestHelper h) {
        noDeath(false);
        noErrors();
        ServerPlayer p = player(h, 2.5, 2.5);
        ServerPlayer medic = player(h, 3.5, 2.5);
        Vec3 at = p.position();
        DownedService.kill(p, DownedService.FINISHED, null);
        h.runAfterDelay(3, () -> {
            CorpseEntity c = corpses(h, at).get(0);
            medic.getInventory().selected = 0;
            medic.getInventory().setItem(0, new ItemStack(ModItems.EMPTY_BLOOD_BAG.get()));
            c.state().bloodVolume = 300;
            TreatmentService.startWithItem(medic, c, 0, null);
            h.assertFalse(ActionManager.isBusy(medic), "на пакет не хватает");
            c.state().bloodVolume = 2500;
            TreatmentService.startWithItem(medic, c, 0, null);
            h.assertTrue(ActionManager.isBusy(medic), "забор начался");
            h.runAfterDelay(1150, () -> {
                h.assertTrue(medic.getInventory().countItem(ModItems.BLOOD_BAG.get()) == 1, "пакет полный");
                h.assertTrue(c.state().bloodVolume <= 2051, "крови стало меньше: " + c.state().bloodVolume);
                c.discard();
                quit(h, p);
                remove(h, medic);
                h.succeed();
            });
        });
    }

    /** Чужой труп (RP Boss): снимок через розетку Core, игрок цел, правка тела возвращается в снимок. */
    private static final class ForeignBody extends Zombie implements ExaminableBody {
        private CompoundTag body;
        private int opened;

        ForeignBody(Level level) {
            super(EntityType.ZOMBIE, level);
            setNoAi(true);
        }

        @Override
        public boolean canExamine() {
            return body != null;
        }

        @Override
        public CompoundTag bodySnapshot() {
            return body;
        }

        @Override
        public void setBodySnapshot(CompoundTag snapshot) {
            body = snapshot;
        }

        @Override
        public void openLoot(ServerPlayer by) {
            opened++;
        }
    }

    @GameTest(template = T, batch = "corpses", timeoutTicks = 60)
    public static void foreignCorpse(GameTestHelper h) {
        noErrors();
        ServerPlayer boss = player(h, 2.5, 2.5);
        ServerPlayer medic = player(h, 3.5, 2.5);
        wound(state(boss), BodyPart.CHEST, 70);
        ForeignBody b = new ForeignBody(h.getLevel());
        b.moveTo(boss.getX(), boss.getY(), boss.getZ());
        h.assertFalse(Medical.isPatient(b), "без снимка осматривать нечего");
        b.setBodySnapshot(RpCoreAPI.body().corpseSnapshot(boss, null));
        h.assertTrue(b.body != null, "снимок снят");
        h.assertTrue(state(boss).down == MedicalState.Down.NONE, "сам игрок не изменился");
        h.assertTrue(Medical.isPatient(b) && CorpseService.deathOf(b) != null, "тело осматривается");
        MedicalState m = Medical.state(b);
        h.assertTrue(m != null && m.part(BodyPart.CHEST).totalSeverity() == 70, "раны на месте");
        m.part(BodyPart.CHEST).bullets = 2;
        CompoundTag before = b.body;
        Medical.changed(b);
        h.assertTrue(b.body != before && Medical.state(b).part(BodyPart.CHEST).bullets == 2, "правка вернулась в снимок");
        b.setBodySnapshot(b.body.copy());
        h.assertTrue(Medical.state(b).part(BodyPart.CHEST).bullets == 2, "и читается заново");
        SearchService.start(medic, b);
        h.assertTrue(b.opened == 1, "обыск открывает сам труп");
        remove(h, boss, medic);
        h.succeed();
    }
}
