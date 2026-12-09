package faygolover.rpmedicine;

import faygolover.rpmedicine.capability.MedicalCapability;
import faygolover.rpmedicine.capability.MedicalData;
import faygolover.rpmedicine.command.MedCommand;
import faygolover.rpmedicine.config.ServerConfig;
import faygolover.rpmedicine.core.MedicalSettings;
import faygolover.rpmedicine.core.MedicalState;
import faygolover.rpmedicine.data.DamageRules;
import faygolover.rpmedicine.data.ItemRules;
import faygolover.rpmedicine.data.MobRules;
import faygolover.rpmedicine.hospital.BedPose;
import faygolover.rpmedicine.hospital.HospitalBlocks;
import faygolover.rpmedicine.hospital.HospitalService;
import faygolover.rpmedicine.integration.Integrations;
import faygolover.rpmedicine.network.EntityDownedPacket;
import faygolover.rpmedicine.network.Network;
import faygolover.rpmedicine.server.ActionManager;
import faygolover.rpmedicine.server.CarryService;
import faygolover.rpmedicine.server.ChatHandler;
import faygolover.rpmedicine.server.CorpseService;
import faygolover.rpmedicine.server.DamageHandler;
import faygolover.rpmedicine.server.ExamService;
import faygolover.rpmedicine.server.InteractionHandler;
import faygolover.rpmedicine.server.PainService;
import faygolover.rpmedicine.server.Medical;
import faygolover.rpmedicine.server.MobInjuries;
import faygolover.rpmedicine.server.PatientTicker;
import faygolover.rpmedicine.server.Profiler;
import faygolover.rpmedicine.server.SelfSync;
import faygolover.rpmedicine.server.StubService;
import faygolover.rpmedicine.server.TreatmentService;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.network.PacketDistributor;
import faygolover.rpcore.api.data.PlayerStore;
import faygolover.rpcore.api.event.FoodEatenEvent;
import faygolover.rpcore.api.event.RpCharacterWipeEvent;
import faygolover.rpcore.api.event.RpPostureWakeEvent;
import faygolover.rpcore.api.event.RpSleepCountEvent;
import faygolover.rpcore.api.event.RpTimeSkipEvent;
import faygolover.rpcore.api.event.RpTimeSkipOfflineEvent;
import faygolover.rpmedicine.core.Limbs;
import faygolover.rpmedicine.data.DrugRules;
import faygolover.rpmedicine.data.SubstanceRules;
import faygolover.rpmedicine.data.UseTimes;
import faygolover.rpmedicine.entity.MedCartEntity;
import faygolover.rpmedicine.hospital.IvStandService;
import faygolover.rpmedicine.integration.CoreBody;
import faygolover.rpmedicine.integration.CoreNutrition;
import faygolover.rpmedicine.integration.EmoteCompat;
import faygolover.rpmedicine.integration.voice.VoiceState;
import faygolover.rpmedicine.medcard.MedcardService;
import faygolover.rpmedicine.medcard.MedcardStore;
import faygolover.rpmedicine.network.HospitalBlocksPacket;
import faygolover.rpmedicine.core.Limbs;
import faygolover.rpmedicine.network.LimbsVisualPacket;
import faygolover.rpmedicine.server.OldCorpses;
import faygolover.rpmedicine.server.BloodService;
import faygolover.rpmedicine.server.CharacterWipeService;
import faygolover.rpmedicine.server.DownedService;
import faygolover.rpmedicine.server.FallService;
import faygolover.rpmedicine.server.Feedback;
import faygolover.rpmedicine.server.GuideBook;
import faygolover.rpmedicine.server.MedicineXp;
import faygolover.rpmedicine.server.RpClock;
import faygolover.rpmedicine.server.RpTimeService;
import faygolover.rpmedicine.server.SubstanceService;
import faygolover.rpmedicine.server.SurvivalService;
import faygolover.rpmedicine.server.VanillaEffects;
import faygolover.rpmedicine.server.VialService;
import faygolover.rpmedicine.stats.History;
import faygolover.rpmedicine.stats.StatsLog;
import net.minecraftforge.event.OnDatapackSyncEvent;

/** Подписка на события игровой шины Forge. Всё явно, без аннотаций — видно в одном месте. */
public final class ModSetup {
    private ModSetup() {}

    public static void commonSetup() {
        Integrations.init();
    }

    public static void registerForgeListeners(IEventBus bus) {
        // Урон и смерть
        bus.addListener(DamageHandler::onAttack);
        bus.addListener(EventPriority.LOWEST, DamageHandler::onHurt);
        bus.addListener(DamageHandler::onHeal);
        bus.addListener(EventPriority.HIGH, DamageHandler::onDeath);
        bus.addListener(EventPriority.LOWEST, ModSetup::onDeathCleanup);
        // Последними: выпавшее уже окончательное (Curios добавил своё, чужие моды убрали своё).
        bus.addListener(EventPriority.LOWEST, CorpseService::onDrops);
        bus.addListener(OldCorpses::onMissing);
        // Тики
        bus.addListener(ModSetup::onPlayerTick);
        bus.addListener(ModSetup::onLivingTick);
        bus.addListener(ModSetup::onServerTick);
        // Вход, выход, смерть, слежение
        bus.addListener(ModSetup::onLogin);
        bus.addListener(ModSetup::onLogout);
        bus.addListener(ModSetup::onStartTracking);
        bus.addListener(CarryService::onMount);
        bus.addListener(MedCartEntity::onMount);
        // Взаимодействия
        bus.addListener(EventPriority.HIGHEST, InteractionHandler::onEntityInteract);
        bus.addListener(EventPriority.HIGHEST, InteractionHandler::onEntityInteractSpecific);
        bus.addListener(EventPriority.HIGH, InteractionHandler::onRightClickItem);
        // Первым: иначе чужие моды (снежки с блока снега и т.п.) успевают отработать, пока кладём тело.
        bus.addListener(EventPriority.HIGHEST, InteractionHandler::onRightClickBlock);
        bus.addListener(InteractionHandler::onLeftClickBlock);
        bus.addListener(InteractionHandler::onBreakSpeed);
        bus.addListener(InteractionHandler::onAttack);
        bus.addListener(InteractionHandler::onToss);
        bus.addListener(InteractionHandler::onPickup);
        bus.addListener(InteractionHandler::onUseStart);
        bus.addListener(InteractionHandler::onUseTick);
        // Стон при нагрузке на больную руку (docs/19_pain.md): после правил рук, отменённое не считается.
        bus.addListener(EventPriority.LOW, PainService::onAttack);
        bus.addListener(EventPriority.LOW, PainService::onBreak);
        bus.addListener(EventPriority.LOW, PainService::onUseStart);
        // Вещества от чужих модов (третий этап, п. 9).
        bus.addListener(SubstanceService::onConsume);
        bus.addListener(SubstanceService::onRightClick);
        bus.addListener(SubstanceService::onEffectAdded);
        bus.addListener(InteractionHandler::onJump);
        // Бытовые падения: свеситься с уступа, ловля (docs/16_falls.md). До RP Perks — те видят укороченную высоту.
        bus.addListener(FallService::onJump);
        bus.addListener(EventPriority.HIGH, FallService::onFall);
        bus.addListener(BloodService::onContainerClose);
        bus.addListener(EventPriority.NORMAL, false, FoodEatenEvent.class,
                CoreNutrition::onEaten);
        bus.addListener(VanillaEffects::onUseFinish);
        bus.addListener(EventPriority.NORMAL, false, RpCharacterWipeEvent.class,
                CharacterWipeService::onWipe);
        // Время RP (/rptime RP Core): прокрутка ран и голода, у вышедших — их тел.
        bus.addListener(EventPriority.NORMAL, false, RpTimeSkipEvent.class,
                RpTimeService::onSkip);
        bus.addListener(EventPriority.NORMAL, false, RpTimeSkipOfflineEvent.class,
                RpTimeService::onSkipOffline);
        // Ускорение ночи RP Time: койка — спит, без сознания — держит ночь, клиническая смерть — не считается.
        bus.addListener(EventPriority.NORMAL, false, RpSleepCountEvent.class,
                RpTimeService::onSleepCount);
        // Сон сидя или лёжа (RP Core /sleep): иногда «отлежал».
        bus.addListener(EventPriority.NORMAL, false, RpPostureWakeEvent.class,
                RpTimeService::onPostureWake);
        // Чат
        bus.addListener(EventPriority.HIGH, ChatHandler::onChat);
        bus.addListener(EventPriority.HIGH, ChatHandler::onCommand);
        // Датапак, команды, сервер
        bus.addListener(ModSetup::onReloadListeners);
        bus.addListener(ModSetup::onDatapackSync);
        // Госпиталь: размер лежащего на койке (обе стороны)
        bus.addListener(BedPose::onSize);
        bus.addListener(ModSetup::onCommands);
        bus.addListener(ModSetup::onServerStarted);
        bus.addListener(ModSetup::onServerStopped);
    }

    private static void onPlayerTick(TickEvent.PlayerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !(e.player instanceof ServerPlayer sp)) return;
        PatientTicker.tickPlayer(sp);
        CarryService.tickCarrier(sp);
        FallService.tick(sp);
        // Тащат, везут, лежит на койке или столе — эмоции Emotecraft снимаются (Ж6).
        if (sp.tickCount % 5 == 0 && Medical.placedByOthers(sp)) EmoteCompat.stop(sp);
        MedicalData d = Medical.data(sp);
        if (d != null) HospitalService.tickPlayer(sp, d);
        GuideBook.tick(sp);
    }

    private static void onLivingTick(LivingEvent.LivingTickEvent e) {
        if (!(e.getEntity() instanceof Player) && !e.getEntity().level().isClientSide) MobInjuries.tick(e.getEntity());
    }

    private static void onServerTick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        long t0 = System.nanoTime();
        ActionManager.tick();
        TreatmentService.tickHolds(e.getServer());
        ExamService.tick(e.getServer());
        Integrations.endServerTick();
        RpClock.tick(e.getServer());
        CorpseService.tick();
        faygolover.rpmedicine.server.HitboxDebugService.tick(e.getServer());
        Profiler.recordOther(System.nanoTime() - t0);
        Profiler.serverTick();
    }

    private static void onLogin(PlayerEvent.PlayerLoggedInEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer sp)) return;
        StubService.onLogin(sp);
        BloodService.onLogin(sp);
        MedcardService.onLogin(sp);
        SurvivalService.onLogin(sp);
        RpClock.onLogin(sp);
        Medical.migrateSkill(sp);
        GuideBook.onLogin(sp);
        History.load(sp.server, sp.getUUID());
        SelfSync.forceSync(sp);
        MedicalState m = Medical.state(sp);
        if (m != null && (m.isDown() || HospitalService.isOnBed(sp))) DownedService.broadcastPose(sp);
    }

    private static void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer sp)) return;
        // До заглушки: встать с кресла (иначе ваниль унесёт его вместе с игроком) и отпустить ручки.
        MedCartEntity.onLogout(sp);
        StubService.onLogout(sp);
        ExamService.onLogout(sp);
        History.saveAndForget(sp.server, sp.getUUID());
        VoiceState.remove(sp.getUUID());
        MedcardStore.forgetOffline(sp.server, sp.getUUID());
        // Таблицы по игрокам, которые иначе росли бы до перезапуска сервера (ревью 11.10, п. 7).
        MedicineXp.forget(sp);
        FallService.forget(sp);
        SubstanceService.forget(sp);
        IvStandService.forget(sp);
        TreatmentService.forget(sp);
        VialService.forget(sp);
        Feedback.forget(sp);
        CoreBody.forget(sp);
        faygolover.rpmedicine.server.HitboxDebugService.forget(sp);
    }

    /**
     * Что переносится при возрождении (зовёт RP Core через {@code MedicalCapability.STORE}). Возврат из Края — всё;
     * смерть — здоровье чистое, а что сохранить, решает конфиг (п. 5.6 ТЗ).
     */
    public static void copyOnClone(MedicalData oldD, MedicalData newD, PlayerStore.CloneContext ctx) {
        Player oldP = ctx.oldPlayer();
        // Настройки клиента приходят только при их смене, сам клиент их заново не пришлёт.
        newD.leaveBody = oldD.leaveBody;
        newD.noMinigames = oldD.noMinigames;
        if (!ctx.wasDeath()) {
            newD.state.copyFrom(oldD.state);
        } else {
            MedicalSettings s = MedicalSettings.get();
            MedicalState o = oldD.state;
            MedicalState n = newD.state;
            n.weightKg = o.weightKg;
            n.heightCm = o.heightCm;
            n.bloodType = o.bloodType;
            n.reset(s);
            // Живучесть, выставленная ГМом, смертью не снимается (запрос 26.11).
            n.toughness = o.toughness;
            // Зависимость, толерантность, след и отметка перка переживают смерть, как вес (слои 06.11): смерть не лечит.
            System.arraycopy(o.tolerance, 0, n.tolerance, 0, n.tolerance.length);
            System.arraycopy(o.sinceDose, 0, n.sinceDose, 0, n.sinceDose.length);
            n.dependence = o.dependence;
            n.substancePerk = o.substancePerk;
            n.substanceTrace = o.substanceTrace;
            // Шрамы и следы травм смерть не снимает (П11).
            n.scarredApplied = o.scarredApplied;
            for (int i = 0; i < n.parts.length; i++) {
                n.parts[i].trauma = o.parts[i].trauma;
                n.parts[i].scars = o.parts[i].scars;
                n.parts[i].fracturesHealed = o.parts[i].fracturesHealed;
                n.parts[i].dislocations = o.parts[i].dislocations;
            }
            if (ServerConfig.keepAfterDeath("brain")) n.brain = Math.max(1, o.brain);
            if (ServerConfig.keepAfterDeath("blood")) n.bloodVolume = Math.max(n.normalBlood(s) * 0.6, o.bloodVolume);
            if (ServerConfig.keepAfterDeath("post_clinical")) n.postClinicalSeconds = o.postClinicalSeconds;
            for (int i = 0; i < n.parts.length; i++) {
                if (ServerConfig.keepAfterDeath("fractures")) {
                    n.parts[i].fracture = o.parts[i].fracture;
                    n.parts[i].fractureHeal = o.parts[i].fractureHeal;
                }
                if (ServerConfig.keepAfterDeath("wounds")) {
                    for (var w : o.parts[i].wounds) n.parts[i].wounds.add(w.copy());
                }
            }
            Limbs.keepAmputee(o, n, Medical.traits(oldP).amputee);
        }
        newD.markDirty();
    }

    /** После возрождения (зовёт RP Core): снять позу лежачего и отправить состояние заново. */
    public static void afterRespawn(ServerPlayer sp) {
        sp.setForcedPose(null);
        SelfSync.forceSync(sp);
        DownedService.broadcastDowned(sp, false);
    }

    private static void onDeathCleanup(LivingDeathEvent e) {
        if (e.isCanceled() || !(e.getEntity() instanceof ServerPlayer sp)) return;
        ActionManager.cancel(sp, null);
        CarryService.dropCarried(sp);
        CarryService.dropIfCarried(sp);
        CorpseService.onDeath(e);
    }

    /** Новый наблюдатель увидел лежачего игрока — сообщить ему позу. */
    private static void onStartTracking(PlayerEvent.StartTracking e) {
        if (e.getEntity() instanceof ServerPlayer viewer) CarryService.onStartTracking(viewer, e.getTarget());
        // Отсутствующие конечности — новому наблюдателю (третий этап, п. 12).
        if (e.getTarget() instanceof ServerPlayer target && e.getEntity() instanceof ServerPlayer viewer) {
            var m = Medical.state(target);
            int mask = m != null ? PatientTicker.limbMask(m) : 0;
            if (mask != 0) Network.CHANNEL.send(PacketDistributor.PLAYER.with(() -> viewer),
                    new LimbsVisualPacket(target.getId(), mask, m != null ? Limbs.sleeveMask(m) : 0));
        }
        if (e.getTarget() instanceof ServerPlayer target && e.getEntity() instanceof ServerPlayer viewer
                && (Medical.isDown(target) || HospitalService.isOnBed(target) || Medical.data(target) != null && Medical.data(target).crawling)) {
            Network.CHANNEL.send(PacketDistributor.PLAYER.with(() -> viewer),
                    new EntityDownedPacket(target.getId(), Medical.isDown(target), HospitalService.isOnBed(target),
                            DownedService.bedQuarter(target), Medical.data(target).crawling, DownedService.lyingYaw(target)));
        }
    }

    private static void onReloadListeners(AddReloadListenerEvent e) {
        e.addListener(DamageRules.INSTANCE);
        e.addListener(faygolover.rpmedicine.data.AmmoRules.INSTANCE);
        e.addListener(faygolover.rpmedicine.data.ArmorRules.INSTANCE);
        e.addListener(ItemRules.ITEMS);
        e.addListener(UseTimes.LOADER);
        e.addListener(ItemRules.ALIASES);
        e.addListener(MobRules.INSTANCE);
        e.addListener(HospitalBlocks.LOADER);
        e.addListener(DrugRules.LOADER);
        e.addListener(SubstanceRules.LOADER);
    }

    /** Клиенты получают списки функций госпиталя при входе и после /reload. */
    private static void onDatapackSync(OnDatapackSyncEvent e) {
        var packet = new HospitalBlocksPacket(HospitalBlocks.entries(), HospitalBlocks.radii());
        var info = ItemRules.infoPacket();
        if (e.getPlayer() != null) {
            Network.send(e.getPlayer(), packet);
            Network.send(e.getPlayer(), info);
        } else {
            Network.CHANNEL.send(PacketDistributor.ALL.noArg(), packet);
            Network.CHANNEL.send(PacketDistributor.ALL.noArg(), info);
        }
    }

    private static void onCommands(RegisterCommandsEvent e) {
        MedCommand.register(e.getDispatcher());
    }

    private static void onServerStarted(ServerStartedEvent e) {
        ServerConfig.apply();
        Integrations.warnConflicts();
    }

    private static void onServerStopped(ServerStoppedEvent e) {
        RpClock.onServerStopped();
        ActionManager.clear();
        CarryService.clear();
        CorpseService.clear();
        FallService.clear();
        MedCartEntity.clear();
        ExamService.clear();
        faygolover.rpmedicine.server.HitboxDebugService.clear();
        Integrations.serverStopped();
        VoiceState.clear();
        MedcardStore.shutdown();
        History.saveAll(e.getServer());
        StatsLog.flush();
    }
}
