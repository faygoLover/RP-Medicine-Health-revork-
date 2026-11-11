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
import faygolover.rpmedicine.server.DamageHandler;
import faygolover.rpmedicine.server.ExamService;
import faygolover.rpmedicine.server.InteractionHandler;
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
        // Тики
        bus.addListener(ModSetup::onPlayerTick);
        bus.addListener(ModSetup::onLivingTick);
        bus.addListener(ModSetup::onServerTick);
        // Вход, выход, смерть, слежение
        bus.addListener(ModSetup::onLogin);
        bus.addListener(ModSetup::onLogout);
        bus.addListener(ModSetup::onClone);
        bus.addListener(ModSetup::onRespawn);
        bus.addListener(ModSetup::onStartTracking);
        bus.addListener(CarryService::onMount);
        bus.addListener(faygolover.rpmedicine.entity.MedCartEntity::onMount);
        // Взаимодействия
        bus.addListener(EventPriority.HIGHEST, InteractionHandler::onEntityInteract);
        bus.addListener(EventPriority.HIGHEST, InteractionHandler::onEntityInteractSpecific);
        bus.addListener(EventPriority.HIGH, InteractionHandler::onRightClickItem);
        bus.addListener(InteractionHandler::onRightClickBlock);
        bus.addListener(InteractionHandler::onLeftClickBlock);
        bus.addListener(InteractionHandler::onBreakSpeed);
        bus.addListener(InteractionHandler::onAttack);
        bus.addListener(InteractionHandler::onToss);
        bus.addListener(InteractionHandler::onPickup);
        bus.addListener(InteractionHandler::onUseStart);
        bus.addListener(InteractionHandler::onUseTick);
        // Вещества от чужих модов (третий этап, п. 9).
        bus.addListener(faygolover.rpmedicine.server.SubstanceService::onConsume);
        bus.addListener(faygolover.rpmedicine.server.SubstanceService::onRightClick);
        bus.addListener(faygolover.rpmedicine.server.SubstanceService::onEffectAdded);
        bus.addListener(InteractionHandler::onJump);
        // Бытовые падения: свеситься с уступа, ловля (docs/16_falls.md). До RP Perks — те видят укороченную высоту.
        bus.addListener(faygolover.rpmedicine.server.FallService::onJump);
        bus.addListener(EventPriority.HIGH, faygolover.rpmedicine.server.FallService::onFall);
        bus.addListener(faygolover.rpmedicine.server.BloodService::onContainerClose);
        bus.addListener(net.minecraftforge.eventbus.api.EventPriority.NORMAL, false, faygolover.rpcore.api.event.FoodEatenEvent.class,
                faygolover.rpmedicine.integration.CoreNutrition::onEaten);
        bus.addListener(faygolover.rpmedicine.server.VanillaEffects::onUseFinish);
        bus.addListener(net.minecraftforge.eventbus.api.EventPriority.NORMAL, false, faygolover.rpcore.api.event.RpCharacterWipeEvent.class,
                faygolover.rpmedicine.server.CharacterWipeService::onWipe);
        // Время RP (/rptime RP Core): прокрутка ран и голода, у вышедших — их тел.
        bus.addListener(net.minecraftforge.eventbus.api.EventPriority.NORMAL, false, faygolover.rpcore.api.event.RpTimeSkipEvent.class,
                faygolover.rpmedicine.server.RpTimeService::onSkip);
        bus.addListener(net.minecraftforge.eventbus.api.EventPriority.NORMAL, false, faygolover.rpcore.api.event.RpTimeSkipOfflineEvent.class,
                faygolover.rpmedicine.server.RpTimeService::onSkipOffline);
        // Ускорение ночи RP Time: койка — спит, без сознания — держит ночь, клиническая смерть — не считается.
        bus.addListener(net.minecraftforge.eventbus.api.EventPriority.NORMAL, false, faygolover.rpcore.api.event.RpSleepCountEvent.class,
                faygolover.rpmedicine.server.RpTimeService::onSleepCount);
        // Сон сидя или лёжа (RP Core /sleep): иногда «отлежал».
        bus.addListener(net.minecraftforge.eventbus.api.EventPriority.NORMAL, false, faygolover.rpcore.api.event.RpPostureWakeEvent.class,
                faygolover.rpmedicine.server.RpTimeService::onPostureWake);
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
        faygolover.rpmedicine.server.FallService.tick(sp);
        // Тащат, везут, лежит на койке или столе — эмоции Emotecraft снимаются (Ж6).
        if (sp.tickCount % 5 == 0 && Medical.placedByOthers(sp)) faygolover.rpmedicine.integration.EmoteCompat.stop(sp);
        MedicalData d = Medical.data(sp);
        if (d != null) HospitalService.tickPlayer(sp, d);
        faygolover.rpmedicine.server.GuideBook.tick(sp);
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
        faygolover.rpmedicine.server.RpClock.tick(e.getServer());
        Profiler.recordOther(System.nanoTime() - t0);
        Profiler.serverTick();
    }

    private static void onLogin(PlayerEvent.PlayerLoggedInEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer sp)) return;
        StubService.onLogin(sp);
        faygolover.rpmedicine.server.BloodService.onLogin(sp);
        faygolover.rpmedicine.medcard.MedcardService.onLogin(sp);
        faygolover.rpmedicine.server.SurvivalService.onLogin(sp);
        faygolover.rpmedicine.server.RpClock.onLogin(sp);
        Medical.migrateSkill(sp);
        faygolover.rpmedicine.server.GuideBook.onLogin(sp);
        faygolover.rpmedicine.stats.History.load(sp.server, sp.getUUID());
        SelfSync.forceSync(sp);
        MedicalState m = Medical.state(sp);
        if (m != null && (m.isDown() || HospitalService.isOnBed(sp))) faygolover.rpmedicine.server.DownedService.broadcastPose(sp);
    }

    private static void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer sp)) return;
        // До заглушки: встать с кресла (иначе ваниль унесёт его вместе с игроком) и отпустить ручки.
        faygolover.rpmedicine.entity.MedCartEntity.onLogout(sp);
        StubService.onLogout(sp);
        ExamService.onLogout(sp);
        faygolover.rpmedicine.stats.History.saveAndForget(sp.server, sp.getUUID());
        faygolover.rpmedicine.integration.voice.VoiceState.remove(sp.getUUID());
        faygolover.rpmedicine.medcard.MedcardStore.forgetOffline(sp.server, sp.getUUID());
        // Таблицы по игрокам, которые иначе росли бы до перезапуска сервера (ревью 11.10, п. 7).
        faygolover.rpmedicine.server.MedicineXp.forget(sp);
        faygolover.rpmedicine.server.FallService.forget(sp);
        faygolover.rpmedicine.server.SubstanceService.forget(sp);
        faygolover.rpmedicine.hospital.IvStandService.forget(sp);
        faygolover.rpmedicine.server.TreatmentService.forget(sp);
        faygolover.rpmedicine.server.VialService.forget(sp);
        faygolover.rpmedicine.server.Feedback.forget(sp);
        faygolover.rpmedicine.integration.CoreBody.forget(sp);
    }

    /** Смерть: после возрождения здоровье чистое; что сохранить — по конфигу (п. 5.6 ТЗ). */
    private static void onClone(PlayerEvent.Clone e) {
        Player oldP = e.getOriginal();
        oldP.reviveCaps();
        MedicalData oldD = MedicalCapability.get(oldP);
        MedicalData newD = MedicalCapability.get(e.getEntity());
        if (oldD != null && newD != null) {
            // Настройки клиента приходят только при их смене, сам клиент их заново не пришлёт.
            newD.leaveBody = oldD.leaveBody;
            newD.noMinigames = oldD.noMinigames;
            if (!e.isWasDeath()) {
                newD.state.copyFrom(oldD.state);
            } else {
                MedicalSettings s = MedicalSettings.get();
                MedicalState o = oldD.state;
                MedicalState n = newD.state;
                n.weightKg = o.weightKg;
                n.heightCm = o.heightCm;
                n.bloodType = o.bloodType;
                n.reset(s);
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
                faygolover.rpmedicine.core.Limbs.keepAmputee(o, n, faygolover.rpmedicine.server.Medical.traits(oldP).amputee);
            }
            newD.markDirty();
        }
        oldP.invalidateCaps();
    }

    private static void onRespawn(PlayerEvent.PlayerRespawnEvent e) {
        if (e.getEntity() instanceof ServerPlayer sp) {
            sp.setForcedPose(null);
            SelfSync.forceSync(sp);
            faygolover.rpmedicine.server.DownedService.broadcastDowned(sp, false);
        }
    }

    private static void onDeathCleanup(LivingDeathEvent e) {
        if (e.isCanceled() || !(e.getEntity() instanceof ServerPlayer sp)) return;
        ActionManager.cancel(sp, null);
        CarryService.dropCarried(sp);
        CarryService.dropIfCarried(sp);
    }

    /** Новый наблюдатель увидел лежачего игрока — сообщить ему позу. */
    private static void onStartTracking(PlayerEvent.StartTracking e) {
        if (e.getEntity() instanceof ServerPlayer viewer) CarryService.onStartTracking(viewer, e.getTarget());
        // Отсутствующие конечности — новому наблюдателю (третий этап, п. 12).
        if (e.getTarget() instanceof ServerPlayer target && e.getEntity() instanceof ServerPlayer viewer) {
            var m = Medical.state(target);
            int mask = m != null ? faygolover.rpmedicine.server.PatientTicker.limbMask(m) : 0;
            if (mask != 0) Network.CHANNEL.send(PacketDistributor.PLAYER.with(() -> viewer),
                    new faygolover.rpmedicine.network.LimbsVisualPacket(target.getId(), mask));
        }
        if (e.getTarget() instanceof ServerPlayer target && e.getEntity() instanceof ServerPlayer viewer
                && (Medical.isDown(target) || HospitalService.isOnBed(target) || Medical.data(target) != null && Medical.data(target).crawling)) {
            Network.CHANNEL.send(PacketDistributor.PLAYER.with(() -> viewer),
                    new EntityDownedPacket(target.getId(), Medical.isDown(target), HospitalService.isOnBed(target),
                            faygolover.rpmedicine.server.DownedService.bedQuarter(target), Medical.data(target).crawling));
        }
    }

    private static void onReloadListeners(AddReloadListenerEvent e) {
        e.addListener(DamageRules.INSTANCE);
        e.addListener(ItemRules.ITEMS);
        e.addListener(faygolover.rpmedicine.data.UseTimes.LOADER);
        e.addListener(ItemRules.ALIASES);
        e.addListener(MobRules.INSTANCE);
        e.addListener(HospitalBlocks.LOADER);
        e.addListener(faygolover.rpmedicine.data.DrugRules.LOADER);
        e.addListener(faygolover.rpmedicine.data.SubstanceRules.LOADER);
    }

    /** Клиенты получают списки функций госпиталя при входе и после /reload. */
    private static void onDatapackSync(net.minecraftforge.event.OnDatapackSyncEvent e) {
        var packet = new faygolover.rpmedicine.network.HospitalBlocksPacket(HospitalBlocks.entries(), HospitalBlocks.radii());
        var info = faygolover.rpmedicine.data.ItemRules.infoPacket();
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
        faygolover.rpmedicine.server.RpClock.onServerStopped();
        ActionManager.clear();
        CarryService.clear();
        faygolover.rpmedicine.server.FallService.clear();
        faygolover.rpmedicine.entity.MedCartEntity.clear();
        ExamService.clear();
        Integrations.serverStopped();
        faygolover.rpmedicine.integration.voice.VoiceState.clear();
        faygolover.rpmedicine.medcard.MedcardStore.shutdown();
        faygolover.rpmedicine.stats.History.saveAll(e.getServer());
        faygolover.rpmedicine.stats.StatsLog.flush();
    }
}
