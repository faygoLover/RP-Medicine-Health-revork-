package faygolover.rpmedicine.server;

import faygolover.rpmedicine.core.Limbs;
import faygolover.rpmedicine.config.ServerConfig;
import faygolover.rpmedicine.core.Autopsy;
import faygolover.rpmedicine.core.BodyPart;
import faygolover.rpmedicine.core.GameplayEffects;
import faygolover.rpmedicine.core.MedicalSettings;
import faygolover.rpmedicine.core.MedicalState;
import faygolover.rpmedicine.core.PainEffects;
import faygolover.rpmedicine.core.Minigames;
import faygolover.rpmedicine.core.Skill;
import faygolover.rpmedicine.core.TreatmentAction;
import faygolover.rpmedicine.core.Treatments;
import faygolover.rpmedicine.data.ItemRules;
import faygolover.rpmedicine.registry.ModSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.SplittableRandom;
import java.util.UUID;
import faygolover.rpmedicine.core.Body;
import faygolover.rpmedicine.core.BodyPartState;
import faygolover.rpmedicine.core.Drug;
import faygolover.rpmedicine.core.DrugLevels;
import faygolover.rpmedicine.core.Drugs;
import faygolover.rpmedicine.core.Examination;
import faygolover.rpmedicine.core.Organ;
import faygolover.rpmedicine.core.Physiology;
import faygolover.rpmedicine.core.Surgery;
import faygolover.rpmedicine.data.UseTimes;
import faygolover.rpmedicine.integration.CoreCompat;
import faygolover.rpmedicine.item.BloodBagItem;
import faygolover.rpmedicine.item.DeviceScreen;
import faygolover.rpmedicine.item.Dosing;
import faygolover.rpmedicine.item.FilledSyringeItem;
import faygolover.rpmedicine.item.OrganItem;
import faygolover.rpmedicine.item.Perishable;
import faygolover.rpmedicine.item.ProstheticItem;
import faygolover.rpmedicine.item.SeveredLimbItem;
import faygolover.rpmedicine.item.SurgicalInstrumentItem;
import faygolover.rpmedicine.network.DosePacket;
import faygolover.rpmedicine.network.Network;
import faygolover.rpmedicine.network.OrganChoicePacket;
import faygolover.rpmedicine.network.ProgressPacket;
import faygolover.rpmedicine.registry.ModItems;
import faygolover.rpmedicine.stats.StatsService;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Лечение (п. 6 ТЗ): быстрый способ (ПКМ по себе или игроку — часть выбирается сама), перетаскивание
 * на панели (часть выбрана), удерживаемые действия (СЛР, мешок Амбу).
 */
public final class TreatmentService {
    private TreatmentService() {}

    private static final SplittableRandom RANDOM = new SplittableRandom();
    /** Удерживаемые действия: последний тик, когда медик продлил действие. */
    private static final Map<UUID, Long> HOLDS = new HashMap<>();

    /**
     * Начать лечение предметом из слота {@code slot} инвентаря медика.
     *
     * @param part часть тела; null — выбрать автоматически
     * @return true, если событие взаимодействия нужно поглотить
     */
    public static boolean startWithItem(ServerPlayer actor, LivingEntity target, int slot, @Nullable BodyPart part) {
        // Новое применение (не продолжение идущего действия или мини-игры) — старый выбор органа забыть,
        // иначе сорвавшаяся попытка навсегда давала «органа здесь нет» на другой части (замечание живого теста 12).
        if (!(ActionManager.current(actor) instanceof TreatmentTimedAction) && MinigameService.currentSession(actor) <= 0)
            ORGAN_PICKS.remove(actor.getUUID());
        return startWithItem(actor, target, slot, part, null);
    }

    /** Выбранный медиком орган для изъятия (до конца действия). */
    private static final Map<UUID, Organ> ORGAN_PICKS = new HashMap<>();

    /** Ответ на выбор органа: пусто — отмена. */
    public static void onOrganChoice(ServerPlayer actor, int targetId, int slot, BodyPart part, String organ) {
        var o = Organ.byId(organ).orElse(null);
        ORGAN_PICKS.remove(actor.getUUID());
        if (o == null || o.part != part || slot < 0 || slot >= actor.getInventory().getContainerSize()) return;
        Entity e = targetId < 0 ? actor : actor.level().getEntity(targetId);
        if (!(e instanceof LivingEntity target) || !Medical.isPatient(target)) return;
        ORGAN_PICKS.put(actor.getUUID(), o);
        startWithItem(actor, target, slot, part, null);
    }

    /** Ждём выбора дозы ручкой: проверка «нужно ли» уже пройдена (forced — продавлена повтором). */
    private record PendingDose(int targetId, int slot, @Nullable BodyPart part, boolean forced, long tick) {}
    private static final Map<UUID, PendingDose> PENDING_DOSE = new HashMap<>();

    /** Ответ на выбор объёма укола шприц-ручкой, мл: 0 — отмена. Дальше считается в стандартных дозах (Dosing). */
    public static void onDoseChoice(ServerPlayer actor, int targetId, int slot, @Nullable BodyPart part, float ml) {
        PendingDose pd = PENDING_DOSE.remove(actor.getUUID());
        if (ml <= 0 || slot < 0 || slot >= actor.getInventory().getContainerSize()) return;
        Entity e = targetId < 0 ? actor : actor.level().getEntity(targetId);
        if (!(e instanceof LivingEntity target) || !Medical.isPatient(target)) return;
        ItemStack st = actor.getInventory().getItem(slot);
        double per = ModItems.isPen(st) ? ModItems.mlPerDose(st) : 1.0;
        double maxMl = ModItems.isPen(st) ? ModItems.remainingMl(st) : 3;
        double d = Math.max(0.1, Math.min(maxMl, Math.round(ml * 10) / 10.0)) / per;
        boolean same = pd != null && pd.targetId == targetId && pd.slot == slot && actor.level().getGameTime() - pd.tick < 20 * 60;
        startWithItem(actor, target, slot, same ? pd.part : part, d, same ? pd.forced : null);
    }

    /** {@code dose} — выбранная доза (null — спросить опытного или случайная у неопытного). */
    public static boolean startWithItem(ServerPlayer actor, LivingEntity target, int slot, @Nullable BodyPart part, @Nullable Double dose) {
        return startWithItem(actor, target, slot, part, dose, null);
    }

    /** preForced не null — проверка «нужно ли» уже пройдена до выбора дозы. */
    static boolean startWithItem(ServerPlayer actor, LivingEntity target, int slot, @Nullable BodyPart part, @Nullable Double dose,
                                 @Nullable Boolean preForced) {
        ItemStack stack = actor.getInventory().getItem(slot);
        ItemRules.Spec spec = ItemRules.specFor(stack);
        if (spec == null) return false;
        // Пока зажата ПКМ, взаимодействие повторяется каждые 4 тика — идущее лечение тем же предметом не перезапускаем.
        if (ActionManager.current(actor) instanceof TreatmentTimedAction cur && cur.target == target && cur.slot == slot
                && ItemStack.isSameItem(cur.original, stack)) return true;
        // Идёт мини-игра — повторные клики (удержание ПКМ) её не перезапускают.
        if (MinigameService.currentSession(actor) > 0) return true;
        MedicalState m = Medical.state(target);
        if (m == null) return false;
        MedicalSettings s = MedicalSettings.get();
        String refuse = actorRefusal(actor, target);
        if (refuse != null) {
            actor.displayClientMessage(Component.translatable(refuse).withStyle(ChatFormatting.YELLOW), true);
            return true;
        }
        TreatmentAction action = spec.action();
        if (!Autopsy.allowedOnDead(action) && refuseDead(actor, target)) return true;
        // Флакон сам не применяется: шприц в руку, флакон во вторую — набрать (решения, п. 1.16).
        if (ModItems.isVial(stack)) {
            actor.displayClientMessage(Component.translatable("rpmedicine.refuse.vial_use_syringe").withStyle(ChatFormatting.YELLOW), true);
            return true;
        }
        Treatments.Extra extra = extraFor(stack, actor, target, action);
        boolean pen = ModItems.isPen(stack);
        boolean filled = stack.getItem() instanceof FilledSyringeItem;
        // Набранный шприц: доза уже выбрана при наборе, вводится в вену.
        if (filled) dose = FilledSyringeItem.doses(stack);
        extra = withDose(extra, action, dose, filled);
        if (action.target == TreatmentAction.Target.HOLD) {
            hold(actor, target, action, spec.minLevel());
            return true;
        }
        BodyPart p = part;
        // Жгут на шею (замечание 35): уровень и кому можно — до проверки «нужно ли»; без мини-игры.
        boolean neck = p == BodyPart.HEAD && (action == TreatmentAction.TOURNIQUET || action == TreatmentAction.ESMARCH);
        if (neck) {
            String nr = NeckTourniquet.refusal(actor, target);
            if (nr != null) {
                actor.displayClientMessage(Component.translatable(nr, MedicalSettings.get().neckTourniquetLevel).withStyle(ChatFormatting.YELLOW), true);
                return true;
            }
        }
        // Скальпель ПКМ сам выбирает часть: если что-то уже вскрыто, новую часть молча не режем — назвать вскрытую
        // и отправить в панель, где часть выбирают явно (замечание живого теста 14).
        if (action == TreatmentAction.INCISE && p == null) {
            for (BodyPartState ps : m.parts) {
                if (ps.surgery == BodyPartState.SurgeryStage.NONE) continue;
                actor.displayClientMessage(Component.translatable("rpmedicine.refuse.incise_other",
                        Component.translatable(ps.part.translationKey())).withStyle(ChatFormatting.YELLOW), true);
                return true;
            }
        }
        boolean forced = false;
        String why;
        // Изъятие: в части несколько органов — медик выбирает, какой (п. 7.1).
        if (action == TreatmentAction.ORGAN_REMOVE && !(extra instanceof Treatments.OrganPick)) {
            BodyPart cand = p != null ? p : Treatments.bestPart(m, action, s, extra);
            if (cand != null) {
                List<String> present = new ArrayList<>();
                for (var o : Organ.VALUES) if (o.part == cand && m.hasOrgan(o)) present.add(o.id);
                if (present.size() > 1) {
                    Network.send(actor, new OrganChoicePacket.Request(
                            target == actor ? -1 : target.getId(), slot, cand.ordinal(), present));
                    return true;
                }
                if (present.size() == 1) {
                    ORGAN_PICKS.put(actor.getUUID(), Organ.byId(present.get(0)).orElseThrow());
                    extra = extraFor(stack, actor, target, action);
                }
            }
        }
        if (preForced != null) {
            // Проверено до выбора дозы.
            if (p == null) p = Treatments.bestPart(m, action, s, extra);
            if (p == null) p = defaultPart(action);
            forced = preForced;
            why = null;
        } else if (p == null) {
            p = Treatments.bestPart(m, action, s, extra);
            // Проверка «нужно ли» всегда до мини-игры: для препаратов на всё тело bestPart отдаёт грудь без проверки
            // (замечание 10.10, Ф40 — раньше проверка срабатывала только после мини-игры).
            why = check(target, m, p == null ? defaultPart(action) : p, action, s, extra);
            if (p == null && why == null) why = "not_needed";
            if (p == null) p = defaultPart(action);
        } else {
            why = check(target, m, p, action, s, extra);
        }
        if (CorpseService.isCorpse(target)) {
            String deadWhy = corpseRefusal(actor, target, m, p, action, s);
            if (deadWhy != null) {
                actor.displayClientMessage(Component.translatable("rpmedicine.refuse." + deadWhy).withStyle(ChatFormatting.YELLOW), true);
                return true;
            }
        }
        if (why != null) {
            // Отказ «не нужно» можно продавить повторным применением — с последствиями (решения, п. 1.13).
            if (Treatments.FORCEABLE.contains(why) && confirmForce(actor, target, action)) {
                forced = true;
            } else {
                var msg = Component.translatable("rpmedicine.refuse." + why).withStyle(ChatFormatting.YELLOW);
                if (Treatments.FORCEABLE.contains(why))
                    msg.append(Component.translatable("rpmedicine.refuse.force_hint").withStyle(ChatFormatting.GRAY));
                actor.displayClientMessage(msg, true);
                return true;
            }
        }
        if (action == TreatmentAction.INTUBATE && !actor.getAbilities().instabuild
                && !actor.getInventory().contains(new ItemStack(ModItems.LARYNGOSCOPE.get()))) {
            actor.displayClientMessage(Component.translatable("rpmedicine.refuse.need_laryngoscope").withStyle(ChatFormatting.YELLOW), true);
            return true;
        }
        // Изъятие органа: связки и сосуды режет скальпель, контейнер только принимает орган (замечание 86).
        if (action == TreatmentAction.ORGAN_REMOVE && !hasItem(actor, ModItems.SCALPEL.get())) {
            actor.displayClientMessage(Component.translatable("rpmedicine.refuse.need_scalpel").withStyle(ChatFormatting.YELLOW), true);
            return true;
        }
        if (action == TreatmentAction.BLOOD_SAMPLE && !hasItem(actor, ModItems.TEST_TUBE.get())) {
            actor.displayClientMessage(Component.translatable("rpmedicine.refuse.need_test_tube").withStyle(ChatFormatting.YELLOW), true);
            return true;
        }
        if (action == TreatmentAction.HEMOANALYZER && !hasLancet(actor)) {
            actor.displayClientMessage(Component.translatable("rpmedicine.refuse.need_lancet").withStyle(ChatFormatting.YELLOW), true);
            return true;
        }
        // Доза шприц-ручкой — после проверки «нужно ли» (решения, п. 1.16): опытный выбирает объём колёсиком,
        // неопытный не умеет — колет случайно 0,75–1,25 дозы. Налоксон и циклоспорин — всегда целая доза (Dosing).
        if (pen && dose == null && (Treatments.drugOf(extra) != null || Treatments.DOSE_ACTIONS.contains(action))) {
            double left = ModItems.remainingDoses(stack);
            var dosing = Dosing.spec(net.minecraftforge.registries.ForgeRegistries.ITEMS.getKey(stack.getItem()).getPath());
            int lvl = Medical.medicineLevel(actor);
            if (dosing != null && !dosing.choose()) {
                dose = Math.min(left, 1.0);
            } else if (lvl >= s.dosingMinLevel) {
                PENDING_DOSE.put(actor.getUUID(), new PendingDose(target == actor ? -1 : target.getId(), slot, part == null ? null : p, forced,
                        actor.level().getGameTime()));
                double per = ModItems.mlPerDose(stack);
                double leftMl = ModItems.remainingMl(stack);
                // До dosingHintLevel — только вес на глаз (±5 кг) и «на 70 кг - 2 мл»: считает сам (решение 26.11).
                boolean hinted = lvl >= s.dosingHintLevel;
                double hintMl = hinted ? Math.min(leftMl, Math.round(Drugs.neededDoses(m, s, lvl >= s.dosingExactHintLevel) * per * 10) / 10.0) : 0;
                int kg = hinted ? (int) Math.round(m.weightKg) : 5 * (int) Math.round(m.weightKg / 5.0);
                Network.send(actor, new DosePacket.Request(
                        target == actor ? -1 : target.getId(), slot, part == null ? -1 : p.ordinal(), stack.getHoverName(), kg,
                        (float) leftMl, (float) hintMl, stack.getMaxDamage() / 10f, (float) per));
                return true;
            } else {
                dose = Math.min(left, 0.75 + actor.getRandom().nextDouble() * 0.5);
            }
            extra = withDose(extraFor(stack, actor, target, action), action, dose, false);
        }
        int level = Medical.medicineLevel(actor);
        boolean self = actor == target;
        GameplayEffects.Mods mods = Medical.data(actor) != null ? Medical.data(actor).lastMods : new GameplayEffects.Mods();
        // Не быстрее, чем отыгрывает анимация предмета в руке.
        // Гемофоб в панике лечит медленнее; Расторопный быстрее, Медлительный медленнее.
        double usual = Math.max(Skill.applySeconds(spec.seconds(), level, self, mods.useTimeFactor, s),
                UseTimes.min(stack)) * (TraitService.panicking(actor) ? s.hemophobiaTreatmentFactor : 1.0)
                * CoreCompat.workFactor(actor, s) * painTime(actor, s);
        // Боевой стимулятор: себе 2 с, другому 3 с, навык не нужен (docs/14_combat_stims.md).
        Drug stimDrug = Treatments.drugOf(extra);
        double seconds = stimDrug != null && stimDrug.combat() ? (self ? s.stimSelfSeconds : s.stimOtherSeconds) : usual;
        boolean fromHand = part == null;
        // Вне боя — мини-игра (второй этап, п. 9); в бою и без мини-игры — прогресс-бар.
        // Операция — всегда мини-игрой на сцене тела (решения, п. 1.14), даже в бою.
        Minigames.Type surgical = p != null ? Minigames.surgeryType(action, m, m.part(p)) : null;
        // Набранный шприц при стоящем катетере — в порт, без мини-игры вены.
        boolean port = filled && m.catheterPart >= 0;
        Minigames.Type mg = port ? null : surgical != null ? (s.minigamesEnabled && !MinigameService.prefersBar(actor) ? surgical : null) : MinigameService.minigameFor(actor, target, m,
                Minigames.typeFor(action, extra instanceof Drug d ? d : null));
        // Продавленное «не нужно» — без мини-игры, кроме укола: шприц-ручку колют всегда одинаково (замечание 09.10, М4).
        if (forced && mg != Minigames.Type.INJECTION) mg = null;
        if (neck) mg = null;
        Minigames.Scene scene = surgical != null ? Minigames.Scene.of(m, p, target.getUUID().getLeastSignificantBits() ^ p.ordinal() * 0x9E3779B97F4A7C15L)
                : Minigames.Scene.NONE;
        if (extra instanceof Treatments.OrganPick op) scene = scene.withOrgan(op.organ());
        // Тонометр: тоны — по настоящему давлению (верхнее и нижнее — в полях сцены).
        if (mg == Minigames.Type.BP_CUFF) {
            int sys = m.beating() ? (int) Math.round(m.pressure) : 0;
            scene = new Minigames.Scene(-1, 0, 0, 0, sys, (int) Math.round(sys * 0.65), (int) Math.round(m.heartRate));
        }
        if (extra instanceof Treatments.DonorOrgan dn) scene = scene.withOrgan(dn.organ());
        if (mg != null) {
            final BodyPart part0 = p;
            final ItemStack copy = stack.copy();
            TreatmentTimedAction probe = new TreatmentTimedAction(actor, target, part0, spec, slot, copy, 1, level, fromHand);
            final Double dose0 = dose;
            final boolean forced0 = forced;
            MinigameService.start(actor, target, mg, level, spec.minLevel(), copy.getDescriptionId(), scene, q -> {
                // Забор крови: игла в вене — дальше кровь набирается сама, стоять на месте (замечание 38).
                int after = action == TreatmentAction.BLOOD_COLLECT ? (int) Math.round(seconds * 20) : 1;
                // После мини-игры — всегда короткое введение под анимацию предмета в руке (одинаково у всех).
                after = Math.max(after, (int) Math.round(UseTimes.min(copy) * 20));
                // Продавленное «не нужно» переживает мини-игру (замечание 10.10, Ф40: иначе повторная проверка отказывала).
                if (q >= 0) return new TreatmentTimedAction(actor, target, part0, spec, slot, copy, after, level, fromHand).withQuality(q).withDose(dose0)
                        .withForced(forced0);
                return new TreatmentTimedAction(actor, target, part0, spec, slot, copy,
                        (int) Math.round(seconds * 20 * s.minigameRefuseTimeFactor), level, fromHand).withErrorFactor(s.minigameRefuseErrorFactor).withDose(dose0)
                        .withForced(forced0);
            }, probe::checkItem);
            return true;
        }
        ActionManager.start(new TreatmentTimedAction(actor, target, p, spec, slot, stack.copy(), (int) Math.round(seconds * 20), level, fromHand)
                .withForced(forced).withDose(dose));
        return true;
    }

    /** Обернуть препарат дозой и путём: набранный шприц — в вену, ручка — в мышцу. */
    static Treatments.Extra withDose(Treatments.Extra extra, TreatmentAction action, @Nullable Double dose, boolean intravenous) {
        if (dose == null) return extra;
        if (extra instanceof Drug drug)
            return new Treatments.Dosed(drug, dose, intravenous ? DrugLevels.Route.IV : DrugLevels.routeOf(drug));
        if (Treatments.DOSE_ACTIONS.contains(action)) return new Treatments.ActionDose(dose);
        return extra;
    }

    private record ForcePending(int targetId, TreatmentAction action, long tick) {}
    private static final Map<UUID, ForcePending> FORCE = new HashMap<>();

    /** Второй раз подряд то же действие на того же пациента за 5 секунд — применить вопреки отказу. */
    private static boolean confirmForce(ServerPlayer actor, LivingEntity target, TreatmentAction action) {
        long now = actor.serverLevel().getGameTime();
        ForcePending prev = FORCE.get(actor.getUUID());
        if (prev != null && prev.targetId() == target.getId() && prev.action() == action && now - prev.tick() <= 100) {
            FORCE.remove(actor.getUUID());
            return true;
        }
        FORCE.put(actor.getUUID(), new ForcePending(target.getId(), action, now));
        return false;
    }

    /** Гемоанализатор берёт каплю крови ланцетом — ланцет нужен в инвентаре. */
    static boolean hasLancet(ServerPlayer actor) {
        return actor.getAbilities().instabuild || actor.getInventory().contains(new ItemStack(ModItems.LANCET.get()));
    }

    static boolean hasItem(ServerPlayer actor, Item item) {
        return actor.getAbilities().instabuild || actor.getInventory().contains(new ItemStack(item));
    }

    /** Потратить один предмет из инвентаря (в творческом — не тратится). */
    /** Отдать использованный предмет (грязный шприц, пробирку) — в инвентарь или под ноги. */
    static void giveWaste(ServerPlayer actor, Item item) {
        if (actor.getAbilities().instabuild) return;
        ItemStack st = new ItemStack(item);
        if (!actor.getInventory().add(st)) actor.drop(st, false);
    }

    static boolean consumeItem(ServerPlayer actor, Item item) {
        if (actor.getAbilities().instabuild) return true;
        var inv = actor.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (inv.getItem(i).is(item)) {
                inv.getItem(i).shrink(1);
                return true;
            }
        }
        return false;
    }

    private static boolean consumeLancet(ServerPlayer actor) {
        if (actor.getAbilities().instabuild) return true;
        var inv = actor.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (inv.getItem(i).is(ModItems.LANCET.get())) {
                inv.getItem(i).shrink(1);
                return true;
            }
        }
        return false;
    }

    /** Что несёт предмет: пакет крови (группа, годность) или препарат. */
    @Nullable
    /** То же для действия: шаги хирургии несут обстановку операции (место, стерильность, экипировка). */
    static Treatments.Extra extraFor(ItemStack stack, ServerPlayer actor, LivingEntity target, TreatmentAction a) {
        long now = RpClock.now(actor.level());
        switch (a) {
            case ORGAN_REMOVE -> {
                var o = ORGAN_PICKS.get(actor.getUUID());
                return o != null ? new Treatments.OrganPick(o) : null;
            }
            case TRANSPLANT -> {
                return OrganItem.donorOrgan(stack, now);
            }
            case REATTACH -> {
                Limbs.Cut lp = SeveredLimbItem.cut(stack);
                return lp != null ? new Treatments.Limb(lp, !SeveredLimbItem.spoiled(stack, now)) : null;
            }
            default -> { }
        }
        if (Surgery.isSurgical(a)) return SurgeryService.context(actor, target, stack);
        return extraFor(stack, actor);
    }

    /** Шанс ошибки с учётом места операции: множитель успеха уменьшает шанс сделать всё правильно. */
    static double surgeryError(double chance, Treatments.Extra extra) {
        if (!(extra instanceof Surgery.Context c)) return chance;
        return 1 - (1 - Math.min(1, chance)) * c.successFactor();
    }

    static Treatments.Extra extraFor(ItemStack stack, ServerPlayer actor) {
        if (stack.getItem() instanceof BloodBagItem)
            return BloodBagItem.bag(stack, RpClock.now(actor.level()));
        if (stack.getItem() instanceof SurgicalInstrumentItem)
            return new Treatments.Instrument(SurgicalInstrumentItem.isSterile(stack));
        if (stack.getItem() instanceof ProstheticItem pi) return new Treatments.Prosthetic(pi.type, ProstheticItem.durability(stack));
        if (stack.is(ModItems.PROSTHETIC_COVER.get())) return new Treatments.ProstheticCover(false);
        if (stack.is(ModItems.PROSTHETIC_SLEEVE.get())) return new Treatments.ProstheticCover(true);
        return ItemRules.drugFor(stack);
    }

    /** Часть, по которой объясняется отказ, если предмет нигде не нужен. */
    static BodyPart defaultPart(TreatmentAction a) {
        return switch (a) {
            case SPLINT, TOURNIQUET, ESMARCH -> BodyPart.RIGHT_THIGH;
            case SURGICAL_KIT -> BodyPart.ABDOMEN;
            default -> BodyPart.CHEST;
        };
    }

    /** Почему медик не может лечить (или null). */
    @Nullable
    static String actorRefusal(ServerPlayer actor, LivingEntity target) {
        MedicalState own = Medical.state(actor);
        if (own != null && own.isDown()) return "rpmedicine.refuse.actor_down";
        if (own != null && own.restrained) return "rpmedicine.refuse.actor_restrained";
        var d = Medical.data(actor);
        if (d != null && d.lastMods.armsDisabled) return "rpmedicine.refuse.arms_broken";
        if (actor != target && actor.distanceTo(target) > ServerConfig.INTERACT_DISTANCE.get() + 0.5) return "rpmedicine.refuse.too_far";
        return null;
    }

    /** Труп не лечат: сказать и отказать. */
    static boolean refuseDead(ServerPlayer actor, LivingEntity target) {
        if (!CorpseService.isCorpse(target)) return false;
        actor.displayClientMessage(Component.translatable("rpmedicine.refuse.dead").withStyle(ChatFormatting.YELLOW), true);
        return true;
    }

    /** «Нужно ли» для этой цели: у трупа кровь берут, пока её хватает на пакет, — донорские нормы живых не про него. */
    @Nullable
    private static String check(LivingEntity target, MedicalState m, BodyPart part, TreatmentAction a, MedicalSettings s, @Nullable Treatments.Extra extra) {
        String why = Treatments.check(m, part, a, s, extra);
        if (a == TreatmentAction.BLOOD_COLLECT && "donor_low".equals(why) && CorpseService.isCorpse(target))
            return m.bloodVolume < s.bloodBagVolume ? "corpse_no_blood" : null;
        return why;
    }

    /** Проверка разбора трупа (кровь, органы, конечности): окна свежести и запрет на свой труп. */
    private static String corpseRefusal(ServerPlayer actor, LivingEntity target, MedicalState m, BodyPart part, TreatmentAction action, MedicalSettings s) {
        Autopsy.Death d = CorpseService.deathOf(target);
        if (d == null) return null;
        String why = Autopsy.harvestCheck(m, part, action, CorpseService.hoursSince(target, d), s);
        if (why != null) return why;
        if (action != TreatmentAction.SCANNER && action != TreatmentAction.TWEEZERS
                && !ServerConfig.CORPSE_SELF_HARVEST.get() && CorpseService.isOwnCorpse(actor, target) && !actor.isCreative())
            return "own_corpse";
        return null;
    }

    /**
     * Действие пустой рукой с панели (вправление вывиха): прогресс-бар, проверка «нужно», ошибка по навыку.
     */
    public static void startHandAction(ServerPlayer actor, LivingEntity target, BodyPart part, TreatmentAction action, double seconds, int minLevel) {
        MedicalState m = Medical.state(target);
        if (m == null) return;
        MedicalSettings s = MedicalSettings.get();
        String refuse = actorRefusal(actor, target);
        if (refuse != null) {
            actor.displayClientMessage(Component.translatable(refuse).withStyle(ChatFormatting.YELLOW), true);
            return;
        }
        if (refuseDead(actor, target)) return;
        String why = Treatments.check(m, part, action, s);
        if (why != null) {
            actor.displayClientMessage(Component.translatable("rpmedicine.refuse." + why).withStyle(ChatFormatting.YELLOW), true);
            return;
        }
        int level = Medical.medicineLevel(actor);
        GameplayEffects.Mods mods = Medical.data(actor) != null ? Medical.data(actor).lastMods : new GameplayEffects.Mods();
        double sec = Skill.applySeconds(seconds, level, actor == target, mods.useTimeFactor, s) * painTime(actor, s);
        Minigames.Type mg = MinigameService.minigameFor(actor, target, m, Minigames.typeFor(action, null));
        if (mg != null) {
            MinigameService.start(actor, target, mg, level, minLevel, "rpmedicine.action." + action.id, q -> {
                if (q >= 0) return new HandTimedAction(actor, target, part, action, 1, level, minLevel).withQuality(q);
                return new HandTimedAction(actor, target, part, action, (int) Math.round(sec * 20 * s.minigameRefuseTimeFactor), level, minLevel)
                        .withErrorFactor(s.minigameRefuseErrorFactor);
            }, () -> actor.getMainHandItem().isEmpty() ? null : "rpmedicine.action.item_changed");
            return;
        }
        ActionManager.start(new HandTimedAction(actor, target, part, action, (int) Math.round(sec * 20), level, minLevel));
    }

    static final class HandTimedAction extends ActionManager.TimedAction {
        private final LivingEntity target;
        private final BodyPart part;
        private final TreatmentAction action;
        private final int level;
        private final int minLevel;

        /** Качество мини-игры (−1 — прогресс-бар) и множитель ошибки (отказ от мини-игры). */
        private double quality = -1;
        private double errorFactor = 1;

        HandTimedAction withQuality(double q) {
            this.quality = q;
            return this;
        }

        HandTimedAction withErrorFactor(double f) {
            this.errorFactor = f;
            return this;
        }

        HandTimedAction(ServerPlayer actor, LivingEntity target, BodyPart part, TreatmentAction action, int ticks, int level, int minLevel) {
            super(actor, ticks);
            this.target = target;
            this.part = part;
            this.action = action;
            this.level = level;
            this.minLevel = minLevel;
        }

        @Override
        public String label() {
            return "rpmedicine.action." + action.id;
        }

        @Override
        public LivingEntity patient() {
            return target;
        }

        @Override
        public String checkContinue() {
            if (target.isRemoved() || (target instanceof ServerPlayer tp && tp.isDeadOrDying())) return "rpmedicine.action.target_lost";
            if (actor != target && actor.distanceTo(target) > ServerConfig.INTERACT_DISTANCE.get() + 1.0) return "rpmedicine.action.target_lost";
            if (!actor.getMainHandItem().isEmpty()) return "rpmedicine.action.item_changed";
            return actorRefusal(actor, target);
        }

        @Override
        public void complete() {
            MedicalState m = Medical.state(target);
            if (m == null) return;
            MedicalSettings s = MedicalSettings.get();
            String why = Treatments.check(m, part, action, s);
            if (why != null) {
                actor.displayClientMessage(Component.translatable("rpmedicine.refuse." + why).withStyle(ChatFormatting.YELLOW), true);
                return;
            }
            boolean error = quality >= 0 ? Minigames.failed(quality, s)
                    : RANDOM.nextDouble() < Math.min(s.maxErrorChance, Skill.errorChance(level, minLevel, s) * errorFactor + painError(actor, s));
            Treatments.Result r = Treatments.apply(m, part, action, error, RANDOM.split(), s, null, quality >= 0 ? quality : 1.0);
            if (r.applied) MedicineXp.award(actor, target, action, minLevel, level, error);
            StatsService.treatment(actor, target, "hand", action.id, part, r.key, error);
            Medical.changed(target);
            if (action == TreatmentAction.REDUCE && r.key.equals("reduction_fracture"))
                target.level().playSound(null, target.getX(), target.getY(), target.getZ(), ModSounds.BONE_BREAK.get(), SoundSource.PLAYERS, 1.0f, 1.0f);
            actor.displayClientMessage(resultMessage(r, part), true);
        }
    }

    /** Лечение предметом с прогресс-баром. */
    static final class TreatmentTimedAction extends ActionManager.TimedAction {
        final LivingEntity target;
        private final BodyPart part;
        private final ItemRules.Spec spec;
        final int slot;
        final ItemStack original;
        private final int level;
        private final boolean fromHand;
        /** Где стоял пациент в начале (забор крови и капельница — стоять на месте). */
        private final Vec3 startPos;

        /** Качество мини-игры (−1 — прогресс-бар) и множитель ошибки (отказ от мини-игры). */
        private double quality = -1;
        private double errorFactor = 1;

        TreatmentTimedAction withQuality(double q) {
            this.quality = q;
            return this;
        }

        TreatmentTimedAction withErrorFactor(double f) {
            this.errorFactor = f;
            return this;
        }

        /** Применение вопреки отказу проверки. */
        private boolean forced;
        /** Доза шприцем (null — стандартная). */
        @Nullable
        private Double dose;

        TreatmentTimedAction withDose(@Nullable Double d) {
            this.dose = d;
            return this;
        }

        TreatmentTimedAction withForced(boolean f) {
            this.forced = f;
            return this;
        }

        /** Предмет на месте (для мини-игры, пока идёт). */
        String checkItem() {
            ItemStack now = actor.getInventory().getItem(slot);
            if (!ItemStack.isSameItem(now, original)) return "rpmedicine.action.item_changed";
            if (fromHand && slot < 9 && actor.getInventory().selected != slot) return "rpmedicine.action.item_changed";
            return actorRefusal(actor, target);
        }

        TreatmentTimedAction(ServerPlayer actor, LivingEntity target, BodyPart part, ItemRules.Spec spec, int slot, ItemStack original, int ticks, int level, boolean fromHand) {
            super(actor, ticks);
            this.target = target;
            this.part = part;
            this.spec = spec;
            this.slot = slot;
            this.original = original;
            this.level = level;
            this.fromHand = fromHand;
            this.startPos = target.position();
            var drug = ItemRules.drugFor(original);
            this.still = spec.action().requiresStill() || (drug != null && drug.form() == Drug.Form.DRIP);
        }

        /** Пациент должен стоять на месте всё действие. */
        private final boolean still;

        @Override
        public String label() {
            return original.getDescriptionId();
        }

        @Override
        public ItemStack icon() {
            return original;
        }

        @Override
        public LivingEntity patient() {
            return target;
        }

        @Override
        public String checkContinue() {
            if (target.isRemoved() || (target instanceof ServerPlayer tp && tp.isDeadOrDying())) return "rpmedicine.action.target_lost";
            if (actor != target && actor.distanceTo(target) > ServerConfig.INTERACT_DISTANCE.get() + 1.0) return "rpmedicine.action.target_lost";
            ItemStack now = actor.getInventory().getItem(slot);
            if (!ItemStack.isSameItem(now, original)) return "rpmedicine.action.item_changed";
            // Быстрый способ: предмет в руке, смена слота прерывает.
            if (fromHand && slot < 9 && actor.getInventory().selected != slot) return "rpmedicine.action.item_changed";
            if (still && !Medical.isDown(target) && target.position().distanceToSqr(startPos) > 0.35 * 0.35)
                return "rpmedicine.action.target_moved";
            if (part == BodyPart.HEAD && (spec.action() == TreatmentAction.TOURNIQUET || spec.action() == TreatmentAction.ESMARCH)) {
                String nr = NeckTourniquet.refusal(actor, target);
                if (nr != null) return nr;
            }
            // Состояние изменилось по ходу (поставили другую капельницу, кончилась СЛР) — прервать сразу.
            if (!forced) {
                MedicalState m = Medical.state(target);
                if (m != null) {
                    String why = check(target, m, part, spec.action(), MedicalSettings.get(),
                            extraFor(actor.getInventory().getItem(slot), actor, target, spec.action()));
                    if (why != null && !why.equals("not_needed")) return "rpmedicine.refuse." + why;
                }
            }
            return actorRefusal(actor, target);
        }

        @Override
        public void complete() {
            MedicalState m = Medical.state(target);
            if (m == null) return;
            MedicalSettings s = MedicalSettings.get();
            // Повторная проверка: за время применения состояние могло измениться.
            Treatments.Extra extra = extraFor(actor.getInventory().getItem(slot), actor, target, spec.action());
            // Набранный шприц — в вену (в порт катетера), ручка — в мышцу (решения, п. 1.16).
            extra = TreatmentService.withDose(extra, spec.action(), dose, original.getItem() instanceof FilledSyringeItem);
            String why = check(target, m, part, spec.action(), s, extra);
            if (forced && why != null && Treatments.FORCEABLE.contains(why)) {
                Treatments.Result fr = Treatments.applyForced(m, part, spec.action(), RANDOM.split(), s, extra);
                StatsService.treatment(actor, target, String.valueOf(ForgeRegistries.ITEMS.getKey(original.getItem())),
                        spec.action().id, part, fr.key, true);
                if (fr.consumed && spec.consume()) consume();
                Medical.changed(target);
                sound(spec.action());
                actor.displayClientMessage(resultMessage(fr, part), true);
                return;
            }
            if (why != null) {
                actor.displayClientMessage(Component.translatable("rpmedicine.refuse." + why).withStyle(ChatFormatting.YELLOW), true);
                return;
            }
            boolean error;
            if (spec.action().isDiagnostic()) MedcardHooks.examined(actor, target);
            if (spec.action().isDiagnostic()) {
                // Прибор работает у любого, но без нужного уровня показания не разобрать.
                error = quality >= 0 ? Minigames.failed(quality, s)
                        : RANDOM.nextDouble() < Math.min(s.maxErrorChance, Math.max(0, spec.minLevel() - level) * s.underLevelErrorPerLevel);
                if (spec.action() == TreatmentAction.HEMOANALYZER && !consumeLancet(actor)) {
                    actor.displayClientMessage(Component.translatable("rpmedicine.refuse.need_lancet").withStyle(ChatFormatting.YELLOW), true);
                    return;
                }
            } else {
                error = quality >= 0 ? Minigames.failed(quality, s)
                        : !spec.action().isInstrument() && RANDOM.nextDouble() < surgeryError(Math.min(s.maxErrorChance, Skill.errorChance(level, spec.minLevel(), s) * errorFactor + painError(actor, s)), extra);
            }
            // Остеосинтез тратит набор (пластины и винты) из инвентаря хирурга.
            // На голове дрель — трепанация и возврат кости: набор для остеосинтеза не нужен (замечание 18).
            if (spec.action() == TreatmentAction.OSTEOSYNTHESIS && part != BodyPart.HEAD && !hasItem(actor, ModItems.OSTEOSYNTHESIS_KIT.get())) {
                actor.displayClientMessage(Component.translatable("rpmedicine.refuse.need_osteosynthesis_kit").withStyle(ChatFormatting.YELLOW), true);
                return;
            }
            // Изъятие: повреждение органа до того, как он покинет тело.
            Organ taken = spec.action() == TreatmentAction.ORGAN_REMOVE
                    ? (extra instanceof Treatments.OrganPick op ? op.organ() : Surgery.firstOrgan(m, part)) : null;
            double takenDamage = taken != null ? m.organ(taken) : 0;
            // Разряд: шанс зависит от навыка того, кто бьёт.
            if (spec.action() == TreatmentAction.DEFIBRILLATOR) m.resusLevel = level;
            Limbs.Cut cut = Limbs.cut(m, part);
            // Отнимают выше протеза: он не пропадает с конечностью, а остаётся у хирурга.
            BodyPartState worn = new BodyPartState(part);
            if (spec.action() == TreatmentAction.AMPUTATE)
                for (BodyPart d : part.limb()) if (m.part(d).prosthesis != BodyPartState.Prosthesis.NONE) worn.copyFrom(m.part(d));
            Treatments.Result r = Treatments.apply(m, part, spec.action(), error, RANDOM.split(), s, extra, quality >= 0 ? quality : 1.0);
            // На трупе сердце не качает — зажим не нужен, разрез сразу готов к ретрактору или трепанации.
            if (r.applied && spec.action() == TreatmentAction.INCISE && CorpseService.isCorpse(target))
                m.part(part).surgery = BodyPartState.SurgeryStage.CLAMPED;
            if (Surgery.isSurgical(spec.action())) SurgeryService.stepDone(actor, target);
            if (spec.action() == TreatmentAction.SCANNER && r.key.equals("scanner")) ExamService.scanned(actor, target, part);
            if (r.applied && target instanceof ServerPlayer tp)
                AllergyTrigger.after(tp, extra, String.valueOf(ForgeRegistries.ITEMS.getKey(original.getItem())));
            // Опыт «Медицины» (рост навыков в RP Perks): удачное и нужное лечение.
            if (r.applied && !forced) MedicineXp.award(actor, target, spec.action(), spec.minLevel(), level, error);
            if (spec.action() == TreatmentAction.ORGAN_REMOVE) ORGAN_PICKS.remove(actor.getUUID());
            if (r.applied && r.key.equals("organ_removed") && taken != null) {
                ItemStack organ = OrganItem.create(ModItems.ORGAN.get(), taken, takenDamage,
                        m.bloodType, target.getName().getString(), RpClock.now(actor.level()));
                Autopsy.Death cd = CorpseService.deathOf(target);
                if (cd != null && Autopsy.organSpoiled(m, CorpseService.hoursSince(target, cd))) Perishable.spoil(organ);
                if (!actor.getInventory().add(organ)) actor.drop(organ, false);
            }
            if (r.applied && spec.action() == TreatmentAction.TRANSPLANT) {
                ItemStack empty = new ItemStack(ModItems.ORGAN_CONTAINER.get());
                if (!actor.getInventory().add(empty)) actor.drop(empty, false);
            }
            StatsService.treatment(actor, target, String.valueOf(ForgeRegistries.ITEMS.getKey(original.getItem())),
                    spec.action().id, part, r.key, error);
            if (r.consumed && spec.consume()) {
                consume();
                // Шприц для забора после укола — грязный, а не исчезает.
                if (original.is(ModItems.BLOOD_DRAW_SYRINGE.get())
                        || original.is(ModItems.SYRINGE.get()))
                    giveWaste(actor, ModItems.DIRTY_SYRINGE.get());
            }
            if (spec.action() == TreatmentAction.BLOOD_COLLECT && r.applied) BloodService.giveFilledBag(actor, target);
            if (spec.action() == TreatmentAction.BLOOD_SAMPLE && r.applied) {
                // Пустая пробирка становится пробиркой с кровью.
                if (!consumeItem(actor, ModItems.TEST_TUBE.get())) {
                    actor.displayClientMessage(Component.translatable("rpmedicine.refuse.need_test_tube").withStyle(ChatFormatting.YELLOW), true);
                    return;
                }
                LabService.giveSample(actor, target);
            }
            // Предложения записей в медкарту (второй этап, п. 10).
            if (spec.action() == TreatmentAction.BLOOD_BAG && r.applied && extra instanceof Treatments.Bag bag)
                MedcardHooks.transfusion(actor, target, bag.type());
            if (spec.action() == TreatmentAction.TWEEZERS && r.applied)
                MedcardHooks.extraction(actor, target, part, r.key.equals("bullet_removed"));
            if ((spec.action() == TreatmentAction.DRUG || spec.action() == TreatmentAction.DRUG_TOPICAL) && r.applied && Treatments.drugOf(extra) != null)
                MedcardHooks.drug(actor, target, original, Treatments.drugOf(extra), extra instanceof Treatments.Dosed ds ? ds.dose() : 1.0);
            if (spec.action() == TreatmentAction.INTUBATE && r.applied) MedcardHooks.intubation(actor, target);
            // Инструмент побывал в ране — больше не стерилен.
            ItemStack used = actor.getInventory().getItem(slot);
            if (used.getItem() instanceof SurgicalInstrumentItem
                    && (spec.action() == TreatmentAction.TWEEZERS || Surgery.isSurgical(spec.action())))
                SurgicalInstrumentItem.setSterile(used, false);
            if (spec.action() == TreatmentAction.OSTEOSYNTHESIS && r.applied && part != BodyPart.HEAD) consumeItem(actor, ModItems.OSTEOSYNTHESIS_KIT.get());
            if (r.applied && MedcardHooks.SURGERY_KEYS.contains(r.key)) MedcardHooks.surgery(actor, target, part, r.key);
            if (r.applied && r.key.equals("amputated")) {
                Autopsy.Death cd = CorpseService.deathOf(target);
                for (ItemStack st : ProstheticItem.takeOff(worn)) if (!actor.getInventory().add(st)) actor.drop(st, false);
                LimbDrops.drop(target, cut, cd != null && Autopsy.limbSpoiled(m, CorpseService.hoursSince(target, cd)));
            }
            // Глюкометр и термометр: результат 30 с на экране прибора (Г7, Т2).
            if (r.applied && r.args.length > 0) {
                if (spec.action() == TreatmentAction.GLUCOMETER && used.is(ModItems.GLUCOMETER.get()))
                    DeviceScreen.show(used, DeviceScreen.glucose(r.args[0]), actor.level().getGameTime());
                if (spec.action() == TreatmentAction.THERMOMETER && used.is(ModItems.THERMOMETER.get()))
                    DeviceScreen.show(used, DeviceScreen.temperature(r.args[0]), actor.level().getGameTime());
            }
            Medical.changed(target);
            sound(spec.action());
            Component msg = resultMessage(r, part);
            // Опытный хирург (6+) сразу видит следующий шаг операции (замечание живого теста 20).
            var ops = m.part(part);
            if (r.applied && Surgery.isSurgical(spec.action()) && level >= 6
                    && ops.surgery != BodyPartState.SurgeryStage.NONE) {
                msg = msg.copy().append(Component.literal(" ·").withStyle(ChatFormatting.GRAY)).append(Component.translatable(
                        "rpmedicine.exam.next_step_" + Examination.nextSurgeryStep(m, ops)).withStyle(ChatFormatting.AQUA));
            }
            // Показания приборов длинные — в чат, остальное — над панелью.
            actor.displayClientMessage(msg, !spec.action().isDiagnostic());
            if (target != actor && target instanceof ServerPlayer tp && !(spec.action().isInstrument())) {
                tp.displayClientMessage(Component.translatable("rpmedicine.msg.treated_by", actor.getDisplayName(), Component.translatable(original.getDescriptionId())), true);
            }
        }

        private void consume() {
            ItemStack stack = actor.getInventory().getItem(slot);
            if (actor.getAbilities().instabuild) return;
            if (stack.getItem() instanceof FilledSyringeItem) {
                // Шприц после укола — использованный (многоразовый: стерилизатор вернёт чистым).
                stack.shrink(1);
                giveWaste(actor, ModItems.DIRTY_SYRINGE.get());
                return;
            }
            if (stack.isDamageableItem()) {
                // Ручки считают десятые доли мл: доза × мл на дозу (Dosing).
                boolean pen = ModItems.isPen(stack);
                int units = pen ? Math.max(1, (int) Math.round((dose != null ? dose : 1.0) * ModItems.mlPerDose(stack) * 10)) : 1;
                // Полные ручки и флаконы укладываются в стопку, а износ — один на всю стопку: тратим одну штуку,
                // остальные остаются целыми (баг: лечили из стопки — страдала каждая).
                ItemStack worn = stack.getCount() > 1 ? stack.split(1) : stack;
                if (pen) ModItems.normalizeDoses(worn);
                worn.hurtAndBreak(units, actor, p -> {
                    if (pen) giveWaste(actor, ModItems.USED_PEN.get());
                });
                if (worn != stack && !worn.isEmpty() && !actor.getInventory().add(worn)) actor.drop(worn, false);
            } else {
                // Регенератин и боевые стимуляторы — одноразовые ручки: после укола остаётся пустая (П11, запрос 26.11).
                boolean regen = stack.is(ModItems.REGENERINE.get()) || ModItems.isStim(stack);
                stack.shrink(1);
                if (regen) giveWaste(actor, ModItems.USED_PEN.get());
            }
        }

        private void sound(TreatmentAction a) {
            SoundEvent ev = switch (a) {
                case BANDAGE, PRESSURE_DRESSING, HEMOSTATIC, OCCLUSIVE -> ModSounds.BANDAGE.get();
                case SPLINT -> ModSounds.SPLINT.get();
                case AIRWAY, INTUBATE -> ModSounds.SURGERY_TRACHEA.get();
                case TOURNIQUET, ESMARCH -> ModSounds.TOURNIQUET.get();
                case MORPHINE, ADRENALINE, TXA, NEEDLE, SALINE, BLOOD_BAG, BLOOD_COLLECT, CATHETER -> ModSounds.INJECTION.get();
                case DRUG -> {
                    var d = ItemRules.drugFor(original);
                    yield d != null && d.form() == Drug.Form.PILL ? ModSounds.PILLS.get() : ModSounds.INJECTION.get();
                }
                case DRUG_TOPICAL -> ModSounds.BANDAGE.get();
                case SUTURE -> ModSounds.SURGERY_STITCH.get();
                case PAINKILLER -> ModSounds.PILLS.get();
                case AMMONIA -> ModSounds.AMMONIA.get();
                case SURGICAL_KIT -> ModSounds.SURGERY_CAUTERY.get();
                case TWEEZERS -> ModSounds.SURGERY_RETRACT.get();
                case INCISE -> ModSounds.SURGERY_CUT.get();
                case CLAMP -> ModSounds.SURGERY_CLAMP.get();
                case RETRACT -> ModSounds.SURGERY_RETRACT.get();
                case VESSEL_SUTURE -> ModSounds.SURGERY_STITCH.get();
                case OSTEOSYNTHESIS -> ModSounds.BONE_DRILL.get();
                case DRAIN -> ModSounds.SURGERY_SUCTION.get();
                case AMPUTATE -> ModSounds.BONE_SAW.get();
                case INSTALL_PROSTHESIS -> ModSounds.SPLINT.get();
                case SCANNER -> ModSounds.SCANNER.get();
                case DEFIBRILLATOR -> ModSounds.DEFIB_SHOCK.get();
                default -> null;
            };
            if (ev != null) target.level().playSound(null, target.getX(), target.getY(), target.getZ(), ev, SoundSource.PLAYERS, 0.8f, 1.0f);
        }
    }

    static Component resultMessage(Treatments.Result r, BodyPart part) {
        Object[] args = new Object[r.args.length + 1];
        args[0] = Component.translatable(part.translationKey());
        for (int i = 0; i < r.args.length; i++) {
            double v = r.args[i];
            // Целые — без дробной части; термометр и т.п. — с одним знаком.
            args[i + 1] = Math.abs(v - Math.rint(v)) < 1e-9 ? (Object) (int) Math.rint(v) : String.format(Locale.ROOT, "%.1f", v);
        }
        ChatFormatting color = r.applied ? ChatFormatting.GREEN : ChatFormatting.RED;
        MutableComponent msg = Component.translatable("rpmedicine.treat." + r.key, args).withStyle(color);
        // Показания приборов словами: «Стетоскоп: дыхание чистое; тоны ритмичные».
        for (int i = 0; i < r.words.length; i++) {
            msg.append(Component.literal(i == 0 ? " " : "; ").withStyle(ChatFormatting.GRAY));
            msg.append(Component.translatable("rpmedicine.word." + r.words[i]).withStyle(ChatFormatting.WHITE));
        }
        return msg;
    }

    // ------------------------------------------------------------------ удержание (СЛР, Амбу)

    /** Одно продление удерживаемого действия (взаимодействие повторяется, пока зажата ПКМ). */
    public static void hold(ServerPlayer actor, LivingEntity target, TreatmentAction action, int minLevel) {
        MedicalState m = Medical.state(target);
        if (m == null) return;
        MedicalSettings s = MedicalSettings.get();
        String refuse = actorRefusal(actor, target);
        if (refuse != null) {
            actor.displayClientMessage(Component.translatable(refuse).withStyle(ChatFormatting.YELLOW), true);
            return;
        }
        if (actor == target || refuseDead(actor, target)) return;
        String why = Treatments.check(m, BodyPart.CHEST, action, s);
        if (why != null) {
            actor.displayClientMessage(Component.translatable("rpmedicine.refuse." + why).withStyle(ChatFormatting.YELLOW), true);
            return;
        }
        long now = actor.serverLevel().getGameTime();
        // Само удержание даёт лишь слабый эффект; настоящая СЛР и вдохи — в ритм пробелом (onRhythm).
        if (action == TreatmentAction.CPR) m.cprSeconds = Math.max(m.cprSeconds, 0.25);
        else if (action == TreatmentAction.AMBU) m.ambuSeconds = Math.max(m.ambuSeconds, 0.25);
        HOLD_INFO.put(actor.getUUID(), new HoldInfo(target, action, minLevel));
        Medical.changed(target);
        Long last = HOLDS.put(actor.getUUID(), now);
        if (last == null || now - last > 10) {
            String label = action == TreatmentAction.CPR ? "rpmedicine.action.cpr" : "rpmedicine.action.ambu";
            // В «сделано» — уровень медицины: от него ширина окна попадания в ритм.
            Network.send(actor, new ProgressPacket(label, -1, Medical.medicineLevel(actor)));
        }
    }

    /** Своя боль мешает медику: прибавка к шансу ошибки (docs/19_pain.md). */
    static double painError(ServerPlayer actor, MedicalSettings s) {
        MedicalState am = Medical.state(actor);
        return am == null ? 0 : PainEffects.workError(am.pain, s);
    }

    /** Своя боль мешает медику: множитель времени действия. */
    static double painTime(ServerPlayer actor, MedicalSettings s) {
        MedicalState am = Medical.state(actor);
        return am == null ? 1.0 : PainEffects.workTime(am.pain, s);
    }

    /** Когда в последний раз подсказывали медику, что мешает запустить сердце (тики). */
    private static final Map<UUID, Long> LAST_HINT = new HashMap<>();

    private record HoldInfo(LivingEntity target, TreatmentAction action, int minLevel) {}

    private static final Map<UUID, HoldInfo> HOLD_INFO = new HashMap<>();

    /**
     * Такт удерживаемого действия: нажатие пробела в ритм при СЛР (100–120 в минуту) или вдох мешком
     * Амбу. Точность 0–1 даёт силу компрессии или вдоха; ошибка по навыку — вдвое слабее.
     */
    public static void onRhythm(ServerPlayer actor, boolean ambu, float quality) {
        Long last = HOLDS.get(actor.getUUID());
        HoldInfo info = HOLD_INFO.get(actor.getUUID());
        if (last == null || info == null || actor.serverLevel().getGameTime() - last > 12) return;
        if ((info.action() == TreatmentAction.AMBU) != ambu) return;
        MedicalState m = Medical.state(info.target());
        if (m == null) return;
        MedicalSettings s = MedicalSettings.get();
        double q = Math.max(0, Math.min(1, quality));
        int level = Medical.medicineLevel(actor);
        if (RANDOM.nextDouble() < Skill.errorChance(level, info.minLevel(), s) + painError(actor, s)) q *= 0.5;
        // Компрессии: сильному проще продавить грудную клетку, полного пациента — тяжелее.
        if (!ambu) q = Math.min(1, q * Math.max(0.6, CoreCompat.strengthFactor(actor))
                * (Body.obese(m) ? 0.85 : 1.0));
        if (ambu) {
            m.ambuSeconds = Math.max(m.ambuSeconds, 1.5 + 3.5 * q);
            // Остановка сердца: вдохи «заряжают» лёгкие, медик в одиночку чередует их с компрессиями (30:2).
            if (m.pulseless()) m.ventChargeSeconds = Math.min(s.ambuChargeMaxSeconds, m.ventChargeSeconds + s.ambuChargePerBreath * q);
        } else {
            // Нажатие держит СЛР весь такт (пропуск такта не обрывает её); сила — в качестве, навык — в уровне.
            m.cprSeconds = Math.max(m.cprSeconds, s.cprPressSeconds);
            m.cprQuality = q;
            m.resusLevel = level;
            m.cprRecentSeconds = s.defibAfterCprSeconds;
            // Сердце не заведётся, пока есть причина: подсказать медику, что мешает (замечание 11).
            String blocker = m.pulseless() ? Physiology.restartBlocker(m, s) : null;
            long now = actor.serverLevel().getGameTime();
            if (blocker != null && now - LAST_HINT.getOrDefault(actor.getUUID(), 0L) > 120) {
                LAST_HINT.put(actor.getUUID(), now);
                actor.displayClientMessage(Component.translatable("rpmedicine.hint.restart_" + blocker).withStyle(ChatFormatting.GOLD), true);
            }
            // Компрессия видна: рука опускается только на нажатие пробела (замечание 16).
            actor.swing(InteractionHand.MAIN_HAND, true);
        }
        Medical.changed(info.target());
    }

    /** Выход игрока: забыть его незаконченные выборы, дозы, подтверждения и подсказки. */
    public static void forget(ServerPlayer sp) {
        UUID id = sp.getUUID();
        ORGAN_PICKS.remove(id);
        PENDING_DOSE.remove(id);
        FORCE.remove(id);
        LAST_HINT.remove(id);
        HOLDS.remove(id);
        HOLD_INFO.remove(id);
    }

    /** Каждый тик: удержание, которое не продлевали, закончилось. */
    public static void tickHolds(MinecraftServer server) {
        if (HOLDS.isEmpty()) return;
        long now = server.overworld().getGameTime();
        HOLDS.entrySet().removeIf(e -> {
            if (now - e.getValue() <= 10) return false;
            ServerPlayer sp = server.getPlayerList().getPlayer(e.getKey());
            if (sp != null && !ActionManager.isBusy(sp)) Network.send(sp, ProgressPacket.stop());
            HOLD_INFO.remove(e.getKey());
            return true;
        });
    }
}
