package faygolover.rpmedicine.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import faygolover.rpcore.api.RpCoreAPI;
import faygolover.rpmedicine.server.CorpseService;
import net.minecraft.world.phys.AABB;
import faygolover.rpmedicine.config.ServerConfig;
import faygolover.rpmedicine.core.BodyPart;
import faygolover.rpmedicine.core.Diseases;
import faygolover.rpmedicine.core.InjuryProfile;
import faygolover.rpmedicine.core.Injuries;
import faygolover.rpmedicine.core.MedicalSettings;
import faygolover.rpmedicine.core.MedicalState;
import faygolover.rpmedicine.core.Physiology;
import faygolover.rpmedicine.core.WoundType;
import faygolover.rpmedicine.entity.BodyStubEntity;
import faygolover.rpmedicine.server.DamageHandler;
import faygolover.rpmedicine.server.DownedService;
import faygolover.rpmedicine.server.Medical;
import faygolover.rpmedicine.server.MedicalReports;
import faygolover.rpmedicine.server.Profiler;
import faygolover.rpmedicine.server.StubRegistry;
import faygolover.rpmedicine.server.StubService;
import net.minecraft.commands.CommandSourceStack;
import org.jetbrains.annotations.Nullable;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.function.BiConsumer;
import faygolover.rpmedicine.RpMedicine;
import faygolover.rpmedicine.core.BodyPartState;
import faygolover.rpmedicine.core.Limbs;
import faygolover.rpmedicine.core.Organ;
import faygolover.rpmedicine.core.Scars;
import faygolover.rpmedicine.core.Substance;
import faygolover.rpmedicine.core.Wound;
import faygolover.rpmedicine.data.DamageRules;
import faygolover.rpmedicine.hospital.HospitalBlocks;
import faygolover.rpmedicine.hospital.HospitalService;
import faygolover.rpmedicine.integration.CoreNutrition;
import faygolover.rpmedicine.medcard.MedcardService;
import faygolover.rpmedicine.server.GmPanelService;
import faygolover.rpmedicine.server.TraitService;
import faygolover.rpmedicine.stats.History;
import faygolover.rpmedicine.stats.StatsService;
import java.util.stream.Stream;
import net.minecraft.commands.arguments.GameProfileArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.resources.ResourceLocation;

/** Команды ГМа {@code /rpmedicine …} (п. 10 ТЗ). Уровень оператора 2. Общий список команд — {@link #describe}. */
public final class MedCommand {
    private MedCommand() {}

    private static final SimpleCommandExceptionType NOT_PATIENT = new SimpleCommandExceptionType(Component.translatable("rpmedicine.cmd.not_patient"));
    private static final SimpleCommandExceptionType BAD_TYPE = new SimpleCommandExceptionType(Component.translatable("rpmedicine.cmd.bad_type"));
    private static final SimpleCommandExceptionType BAD_PART = new SimpleCommandExceptionType(Component.translatable("rpmedicine.cmd.bad_part"));
        private static final SuggestionProvider<CommandSourceStack> PARTS = (c, b) -> SharedSuggestionProvider.suggest(
            Arrays.stream(BodyPart.VALUES).map(p -> p.id), b);
    private static final SuggestionProvider<CommandSourceStack> PARTS_ALL = (c, b) -> SharedSuggestionProvider.suggest(
            Stream.concat(Arrays.stream(BodyPart.VALUES).map(p -> p.id), Stream.of("all")), b);
    /** Что лечить в части по отдельности: номер раны или вид повреждения (Ж14). */
    private static final List<String> HEAL_KINDS = List.of("fracture", "dislocation", "arterial", "internal",
            "bullets", "fragments", "infection", "necrosis", "ischemia");
    private static final SuggestionProvider<CommandSourceStack> HEAL_WHAT = (c, b) -> SharedSuggestionProvider.suggest(
            Stream.concat(Stream.of("1", "2", "3"), HEAL_KINDS.stream()), b);
    private static final SimpleCommandExceptionType BAD_WHAT = new SimpleCommandExceptionType(Component.translatable("rpmedicine.cmd.bad_heal_what"));
    private static final SuggestionProvider<CommandSourceStack> TYPES = (c, b) -> SharedSuggestionProvider.suggest(
            Arrays.stream(WoundType.VALUES).map(t -> t.id), b);

    /** Команды мода в общий список RP Core ({@code /rpcore commands}); один раз, в FMLCommonSetupEvent. */
    public static void describe() {
        String m = RpMedicine.MODID;
        RpCoreAPI.registerCommand(m, "/rpmedicine reload", "rpmedicine.help.reload", 2, false);
        RpCoreAPI.registerCommand(m, "/rpmedicine profile", "rpmedicine.help.profile", 2, true);
        RpCoreAPI.registerCommand(m, "/rpmedicine hitboxes [on|off]", "rpmedicine.help.hitboxes", 2, false);
        RpCoreAPI.registerCommand(m, "/rpmedicine inspect <цель> [full]", "rpmedicine.help.inspect", 2, false);
        RpCoreAPI.registerCommand(m, "/rpmedicine injure <цели> <тип> <часть> [тяжесть]", "rpmedicine.help.injure", 2, false);
        RpCoreAPI.registerCommand(m, "/rpmedicine amputate|restore <цели> <часть>", "rpmedicine.help.amputate", 2, false);
        RpCoreAPI.registerCommand(m, "/rpmedicine heal <цели> [часть|all]", "rpmedicine.help.heal", 2, false);
        RpCoreAPI.registerCommand(m, "/rpmedicine scars <цели> [часть|all clear|reduce <пункты>|set <следы>]", "rpmedicine.help.scars", 2, false);
        RpCoreAPI.registerCommand(m, "/rpmedicine revive|kill <цели>", "rpmedicine.help.revive", 2, false);
        RpCoreAPI.registerCommand(m, "/rpmedicine corpses remove <радиус>", "rpmedicine.help.corpses", 2, false);
        RpCoreAPI.registerCommand(m, "/rpmedicine set <цели> <параметр> <значение>", "rpmedicine.help.set", 2, false);
        RpCoreAPI.registerCommand(m, "/rpmedicine disease <цели> list|clear|<id> [время] [тяжесть]", "rpmedicine.help.disease", 2, false);
        RpCoreAPI.registerCommand(m, "/rpmedicine stats [history] <игрок> [часы]", "rpmedicine.help.stats", 2, false);
        RpCoreAPI.registerCommand(m, "/rpmedicine bed <цели> <место>", "rpmedicine.help.bed", 2, false);
        RpCoreAPI.registerCommand(m, "/rpmedicine panel", "rpmedicine.help.panel", 2, false);
        RpCoreAPI.registerCommand(m, "/rpmedicine card <игрок> <поле> <значение>", "rpmedicine.help.card", 2, false);
    }

    public static void register(CommandDispatcher<CommandSourceStack> d) {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("rpmedicine");
        root.then(op("reload").executes(MedCommand::reload));
        root.then(op("hitboxes")
                .executes(c -> hitboxes(c, null))
                .then(Commands.literal("on").executes(c -> hitboxes(c, Boolean.TRUE)))
                .then(Commands.literal("off").executes(c -> hitboxes(c, Boolean.FALSE))));
        // Отладочная: только если в конфиге RP Core включены отладочные команды (ревью 11.10, п. 6).
        root.then(Commands.literal("profile").requires(s -> s.hasPermission(2) && RpCoreAPI.debugCommands()).executes(MedCommand::profile));
        // «Ампутант»: выбор, какой конечности нет (кликом из чата; сам себе и один раз).
        LiteralArgumentBuilder<CommandSourceStack> amputee = Commands.literal("amputee");
        for (BodyPart p : TraitService.AMPUTEE_CHOICES) {
            amputee.then(Commands.literal(p.id).executes(c -> {
                ServerPlayer sp = c.getSource().getPlayerOrException();
                if (!TraitService.chooseAmputation(sp, p)) {
                    c.getSource().sendFailure(Component.translatable("rpmedicine.amputee.cannot"));
                    return 0;
                }
                c.getSource().sendSuccess(() -> Component.translatable("rpmedicine.amputee.done",
                        Component.translatable(p.cutKey())), false);
                return 1;
            }));
        }
        root.then(amputee);
        root.then(op("corpses").then(Commands.literal("remove").then(Commands.argument("radius", DoubleArgumentType.doubleArg(0, 256)).executes(c -> {
            int n = CorpseService.removeAround(c.getSource().getLevel(),
                    AABB.ofSize(c.getSource().getPosition(), 0, 0, 0).inflate(DoubleArgumentType.getDouble(c, "radius")));
            c.getSource().sendSuccess(() -> Component.translatable("rpmedicine.cmd.corpses_removed", n), true);
            return n;
        }))));
        root.then(op("inspect").then(Commands.argument("target", EntityArgument.entity()).executes(c -> {
            LivingEntity t = patient(EntityArgument.getEntity(c, "target"));
            for (Component line : MedicalReports.report(t, false)) c.getSource().sendSuccess(() -> line, false);
            return 1;
        }).then(Commands.literal("full").executes(c -> {
            LivingEntity t = patient(EntityArgument.getEntity(c, "target"));
            for (Component line : MedicalReports.report(t, true)) c.getSource().sendSuccess(() -> line, false);
            return 1;
        }))));
        root.then(op("injure").then(Commands.argument("targets", EntityArgument.entities())
                .then(Commands.argument("type", StringArgumentType.word()).suggests(TYPES)
                        .then(Commands.argument("part", StringArgumentType.word()).suggests(PARTS)
                                .executes(c -> injure(c, 20))
                                .then(Commands.argument("severity", DoubleArgumentType.doubleArg(0, 100))
                                        .executes(c -> injure(c, DoubleArgumentType.getDouble(c, "severity"))))))));
        // ГМ: убрать или вернуть часть тела (третий этап, п. 11).
        root.then(op("amputate").then(Commands.argument("targets", EntityArgument.entities())
                .then(Commands.argument("part", StringArgumentType.word()).suggests(PARTS).executes(c -> limbs(c, true)))));
        root.then(op("restore").then(Commands.argument("targets", EntityArgument.entities())
                .then(Commands.argument("part", StringArgumentType.word()).suggests(PARTS).executes(c -> limbs(c, false)))));
        root.then(op("heal").then(Commands.argument("targets", EntityArgument.entities())
                .executes(c -> heal(c, "all"))
                .then(Commands.argument("part", StringArgumentType.word()).suggests(PARTS_ALL)
                        .executes(c -> heal(c, StringArgumentType.getString(c, "part")))
                        // Одно повреждение части (Ж14): рана по номеру из inspect (#1, #2…) или перелом, пули и т. п.
                        .then(Commands.argument("what", StringArgumentType.word()).suggests(HEAL_WHAT)
                                .executes(c -> healOne(c, StringArgumentType.getString(c, "part"), StringArgumentType.getString(c, "what")))))));
        // ГМ: шрамы и следы травм (П11). heal их не трогает; без действия — показать.
        root.then(op("scars").then(Commands.argument("targets", EntityArgument.entities())
                .executes(MedCommand::scarsShow)
                .then(Commands.argument("part", StringArgumentType.word()).suggests(PARTS_ALL)
                        .then(Commands.literal("clear").executes(c -> scars(c, "clear", 0)))
                        .then(Commands.literal("reduce").then(Commands.argument("points", DoubleArgumentType.doubleArg(0, 100))
                                .executes(c -> scars(c, "reduce", DoubleArgumentType.getDouble(c, "points")))))
                        .then(Commands.literal("set").then(Commands.argument("trauma", DoubleArgumentType.doubleArg(0, 100))
                                .executes(c -> scars(c, "set", DoubleArgumentType.getDouble(c, "trauma"))))))));
        root.then(op("revive").then(Commands.argument("targets", EntityArgument.entities()).executes(MedCommand::revive)));
        // Живучесть (запрос 26.11): свой множитель игрока, итог = конфиг × свой. Без числа — показать.
        root.then(op("toughness").then(Commands.argument("targets", EntityArgument.entities())
                .executes(c -> toughness(c, -1))
                .then(Commands.argument("factor", DoubleArgumentType.doubleArg(0.25, 10))
                        .executes(c -> toughness(c, DoubleArgumentType.getDouble(c, "factor"))))));
        root.then(op("kill").then(Commands.argument("targets", EntityArgument.entities()).executes(MedCommand::kill)));
        // Болезни (docs/18_diseases.md): список, снятие, постановка по id.
        root.then(op("disease").then(Commands.argument("targets", EntityArgument.entities())
                .then(Commands.literal("list").executes(MedCommand::diseaseList))
                .then(Commands.literal("clear").executes(c -> diseaseClear(c, null)))
                .then(Commands.argument("id", StringArgumentType.word()).suggests(DISEASES)
                        .then(Commands.literal("clear").executes(c -> diseaseClear(c, StringArgumentType.getString(c, "id"))))
                        .executes(c -> diseaseStart(c, 0, 100))
                        .then(Commands.argument("time", DoubleArgumentType.doubleArg(0, 86400))
                                .executes(c -> diseaseStart(c, DoubleArgumentType.getDouble(c, "time"), 100))
                                .then(Commands.argument("level", DoubleArgumentType.doubleArg(0, 100))
                                        .executes(c -> diseaseStart(c, DoubleArgumentType.getDouble(c, "time"),
                                                DoubleArgumentType.getDouble(c, "level"))))))));
        root.then(op("set").then(Commands.argument("targets", EntityArgument.entities())
                .then(scalar("blood", 0, 20000, (m, v) -> m.bloodVolume = Math.min(v, m.normalBlood(MedicalSettings.get()))))
                .then(nutrition(scalar("weight", 20, 300, (m, v) -> {
                    double f = m.bloodFraction(MedicalSettings.get());
                    m.weightKg = v;
                    m.bloodVolume = m.normalBlood(MedicalSettings.get()) * f;
                })))
                // Пол персонажа (замечание 28): поле медкарты, от него — мужские или женские звуки боли.
                .then(Commands.literal("sex").then(Commands.literal("male").executes(c -> sex(c, "m")))
                        .then(Commands.literal("female").executes(c -> sex(c, "f"))))
                .then(scalar("height", 100, 250, (m, v) -> m.heightCm = v))
                .then(nutrition(scalar("bodyfat", 2, 60, (m, v) -> m.bodyFat = v)))
                .then(scalar("brain", 0, 100, (m, v) -> m.brain = Math.max(m.down == MedicalState.Down.CLINICAL ? 1 : 0.5, v)))
                .then(scalar("spo2", 0, 100, (m, v) -> m.spo2 = v))
                .then(scalar("concussion", 0, 100, (m, v) -> m.concussion = v))
                .then(scalar("pain_shock", 0, 1, (m, v) -> {
                    // Обморок от боли держится, пока болит: даём острую боль на полминуты.
                    m.painShock = v >= 0.5;
                    if (m.painShock) {
                        m.acutePain = Math.max(m.acutePain, 95);
                        m.acutePainSeconds = Math.max(m.acutePainSeconds, 30);
                    }
                }))
                .then(scalar("sepsis", 0, 100, (m, v) -> m.sepsis = v))
                .then(scalar("sugar", 1, 35, (m, v) -> m.bloodSugar = v))
                .then(scalar("intoxication", 0, 100, (m, v) -> m.intoxication = v))
                .then(tolerance())
                .then(nutrition(scalar("protein", 0, 120, (m, v) -> m.nutrients[0] = v)))
                .then(nutrition(scalar("fat", 0, 120, (m, v) -> m.nutrients[1] = v)))
                .then(nutrition(scalar("carbs", 0, 120, (m, v) -> m.nutrients[2] = v)))
                .then(nutrition(scalar("vitamins", 0, 120, (m, v) -> m.nutrients[3] = v)))
                .then(scalar("temperature", 30, 43, (m, v) -> m.bodyTemp = v))
                .then(organ())
                .then(foreign("bullets", true))
                .then(foreign("fragments", false))));
        // Прокрутка времени (time add, food add) — теперь /rptime RP Core (server/RpTimeService).
        // Уровень «Медицины» — /rpcore skill <игрок> rpcore:medicine (ревью 11.10, п. 6).
        // Статистика и история (второй этап, п. 11.1).
        root.then(op("stats")
                .then(Commands.literal("history").then(Commands.argument("player", GameProfileArgument.gameProfile())
                        .executes(MedCommand::statsHistory)))
                .then(Commands.argument("player", GameProfileArgument.gameProfile())
                        .executes(c -> stats(c, 24))
                        .then(Commands.argument("hours", DoubleArgumentType.doubleArg(0.1, 24 * 90)).executes(c -> stats(c, DoubleArgumentType.getDouble(c, "hours"))))));
        // Уложить на койку (ГМ и проверка позы).
        root.then(op("bed").then(Commands.argument("targets", EntityArgument.entities())
                .then(Commands.argument("pos", BlockPosArgument.blockPos()).executes(c -> {
                    var pos = BlockPosArgument.getLoadedBlockPos(c, "pos");
                    if (!HospitalBlocks.isBed(c.getSource().getLevel().getBlockState(pos))) {
                        c.getSource().sendFailure(Component.translatable("rpmedicine.cmd.not_bed"));
                        return 0;
                    }
                    int n = 0;
                    for (Entity t : EntityArgument.getEntities(c, "targets")) {
                        if (t instanceof LivingEntity le && Medical.isPatient(le)) {
                            HospitalService.placeOnBed(le, pos);
                            n++;
                        }
                    }
                    return n;
                }))));
        // Панель ГМа (второй этап, п. 11.3).
        root.then(op("panel").executes(c -> {
            GmPanelService.open(c.getSource().getPlayerOrException());
            return 1;
        }));
        // Медкарта (второй этап, п. 10): рост, вес, группа, аллергии, хронические состояния.
        root.then(op("card").then(Commands.argument("player", GameProfileArgument.gameProfile())
                .then(Commands.argument("field", StringArgumentType.word())
                        .suggests((c, b) -> SharedSuggestionProvider.suggest(
                                List.of("height", "weight", "blood_type", "full_name", "callsign", "birth_date", "service_date", "gender", "department", "allergies", "chronic", "medications", "implants", "disability", "comment"), b))
                        .then(Commands.argument("value", StringArgumentType.greedyString()).executes(MedCommand::card)))));
        d.register(root);
    }

    /** id болезней для подсказок, по группам. */
    private static final SuggestionProvider<CommandSourceStack> DISEASES = (c, b) -> SharedSuggestionProvider.suggest(
            Diseases.all().stream().map(Diseases.Disease::id), b);

    private static int diseaseStart(CommandContext<CommandSourceStack> c, double time, double level) throws CommandSyntaxException {
        String id = StringArgumentType.getString(c, "id");
        if (Diseases.find(id) == null) {
            c.getSource().sendFailure(Component.translatable("rpmedicine.cmd.disease.unknown", id));
            return 0;
        }
        int n = 0;
        for (LivingEntity t : patients(c)) {
            Diseases.start(Medical.state(t), id, time, level, MedicalSettings.get());
            Medical.changed(t);
            n++;
            c.getSource().sendSuccess(() -> Component.translatable("rpmedicine.cmd.disease.started", t.getDisplayName(), id,
                    String.format(Locale.ROOT, "%.0f", time), String.format(Locale.ROOT, "%.0f", level)), true);
        }
        return n;
    }

    /** Снять одну болезнь или (id == null) все. */
    private static int diseaseClear(CommandContext<CommandSourceStack> c, @Nullable String id) throws CommandSyntaxException {
        int n = 0;
        for (LivingEntity t : patients(c)) {
            MedicalState m = Medical.state(t);
            if (id == null) {
                int cleared = Diseases.clearAll(m);
                c.getSource().sendSuccess(() -> Component.translatable("rpmedicine.cmd.disease.cleared_all", t.getDisplayName(), cleared), true);
            } else if (Diseases.clear(m, id)) {
                c.getSource().sendSuccess(() -> Component.translatable("rpmedicine.cmd.disease.cleared", t.getDisplayName(), id), true);
            } else {
                c.getSource().sendFailure(Component.translatable("rpmedicine.cmd.disease.not_found", t.getDisplayName(), id));
                continue;
            }
            Medical.changed(t);
            n++;
        }
        return n;
    }

    private static int diseaseList(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        int n = 0;
        for (LivingEntity t : patients(c)) {
            MedicalState m = Medical.state(t);
            var aliases = Diseases.activeAliases(m);
            if (m.diseases.isEmpty() && aliases.isEmpty()) {
                c.getSource().sendSuccess(() -> Component.translatable("rpmedicine.cmd.disease.none", t.getDisplayName()), false);
            }
            for (String id : aliases) {
                Diseases.Disease d = Diseases.find(id);
                c.getSource().sendSuccess(() -> Component.translatable("rpmedicine.cmd.disease.line", t.getDisplayName(),
                        d.group().name(), Component.literal(id + " (").append(Component.translatable("rpmedicine.cmd.disease.phase_state")).append(")"),
                        String.format(Locale.ROOT, "%.0f", Diseases.activeLevel(m, id))), false);
            }
            for (Diseases.Case cs : m.diseases.values()) {
                Diseases.Disease d = Diseases.find(cs.id);
                Component phase = cs.started()
                        ? Component.translatable("rpmedicine.cmd.disease.phase_run", String.format(Locale.ROOT, "%.0f", cs.elapsedSeconds))
                        : Component.translatable("rpmedicine.cmd.disease.phase_wait", String.format(Locale.ROOT, "%.0f", cs.delaySeconds));
                c.getSource().sendSuccess(() -> Component.translatable("rpmedicine.cmd.disease.line", t.getDisplayName(),
                        d == null ? "?" : d.group().name(), Component.literal(cs.id).append(" (").append(phase).append(")"),
                        String.format(Locale.ROOT, "%.0f", cs.level)), false);
            }
            n++;
        }
        return n;
    }

    private static int stats(CommandContext<CommandSourceStack> c, double hours) throws CommandSyntaxException {
        int n = 0;
        for (var gp : GameProfileArgument.getGameProfiles(c, "player")) {
            for (Component line : StatsService.summary(c.getSource().getServer(), gp.getId(), gp.getName(), hours))
                c.getSource().sendSuccess(() -> line, false);
            n++;
        }
        return n;
    }

    private static int statsHistory(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        int n = 0;
        for (var gp : GameProfileArgument.getGameProfiles(c, "player")) {
            History.load(c.getSource().getServer(), gp.getId());
            for (Component line : History.graph(gp.getId(), gp.getName())) c.getSource().sendSuccess(() -> line, false);
            n++;
        }
        return n;
    }

    private static int sex(CommandContext<CommandSourceStack> c, String value) throws CommandSyntaxException {
        int n = 0;
        for (Entity e : EntityArgument.getEntities(c, "targets")) {
            if (!(e instanceof ServerPlayer sp)) continue;
            Component msg = MedcardService.gmSet(c.getSource().getServer(), sp.getUUID(),
                    sp.getGameProfile().getName(), "gender", value);
            c.getSource().sendSuccess(() -> msg, true);
            n++;
        }
        if (n == 0) throw NOT_PATIENT.create();
        return n;
    }

    private static int card(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        var profiles = GameProfileArgument.getGameProfiles(c, "player");
        String field = StringArgumentType.getString(c, "field");
        String value = StringArgumentType.getString(c, "value");
        int n = 0;
        for (var gp : profiles) {
            try {
                Component msg = MedcardService.gmSet(c.getSource().getServer(), gp.getId(), gp.getName(), field, value);
                c.getSource().sendSuccess(() -> msg, true);
                n++;
            } catch (IllegalArgumentException e) {
                c.getSource().sendFailure(Component.translatable("rpmedicine.cmd.card_bad", field, e.getMessage()));
            }
        }
        return n;
    }

    /** Данные питания: с модом питания (RP Culinary) их ведёт он — тогда ветки нет, чтобы не было двух команд. */
    private static LiteralArgumentBuilder<CommandSourceStack> nutrition(LiteralArgumentBuilder<CommandSourceStack> branch) {
        return branch.requires(src -> CoreNutrition.provider() == null);
    }

    /** {@code scars <цели>}: следы травм по частям. */
    private static int scarsShow(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        int n = 0;
        for (LivingEntity t : patients(c)) {
            MedicalState m = Medical.state(t);
            StringBuilder sb = new StringBuilder();
            for (BodyPartState ps : m.parts) {
                if (!ps.hasHistory()) continue;
                if (sb.length() > 0) sb.append(", ");
                sb.append(ps.part.id).append(' ').append(Math.round(ps.trauma));
                if (ps.scars > 0) sb.append(" (шрамов ").append(ps.scars).append(')');
                if (ps.fracturesHealed > 0) sb.append(" переломов ").append(ps.fracturesHealed);
                if (ps.dislocations > 0) sb.append(" вывихов ").append(ps.dislocations);
            }
            String text = sb.length() == 0 ? "—" : sb.toString();
            c.getSource().sendSuccess(() -> Component.translatable("rpmedicine.cmd.scars_show", t.getDisplayName(), text), false);
            n++;
        }
        return n;
    }

    /** {@code scars <цели> <часть|all> clear|reduce <пункты>|set <следы>}. */
    private static int scars(CommandContext<CommandSourceStack> c, String mode, double value) throws CommandSyntaxException {
        String partId = StringArgumentType.getString(c, "part");
        List<BodyPart> parts = new ArrayList<>();
        if (partId.equalsIgnoreCase("all")) parts.addAll(Arrays.asList(BodyPart.VALUES));
        else parts.add(BodyPart.byId(partId).orElseThrow(() -> BAD_PART.create()));
        int n = 0;
        for (LivingEntity t : patients(c)) {
            MedicalState m = Medical.state(t);
            for (BodyPart p : parts) {
                var ps = m.part(p);
                switch (mode) {
                    case "clear" -> ps.clearHistory();
                    case "reduce" -> Scars.reduce(ps, value);
                    default -> Scars.set(ps, value);
                }
            }
            Medical.changed(t);
            n++;
            c.getSource().sendSuccess(() -> Component.translatable("rpmedicine.cmd.scars_changed", t.getDisplayName(), partId), true);
        }
        return n;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> op(String name) {
        return Commands.literal(name).requires(s -> s.hasPermission(2));
    }

    private static LivingEntity patient(Entity e) throws CommandSyntaxException {
        if (e instanceof LivingEntity le && Medical.isPatient(le)) return le;
        throw NOT_PATIENT.create();
    }

    private static List<LivingEntity> patients(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        List<LivingEntity> out = new ArrayList<>();
        // У мёртвого игрока на экране возрождения Forge уже снял capability — такие цели пропускаем.
        for (Entity e : EntityArgument.getEntities(c, "targets"))
            if (e instanceof LivingEntity le && Medical.isPatient(le) && Medical.state(le) != null) out.add(le);
        if (out.isEmpty()) throw NOT_PATIENT.create();
        return out;
    }

    private static int reload(CommandContext<CommandSourceStack> c) {
        ServerConfig.reloadFromDisk();
        MinecraftServer server = c.getSource().getServer();
        server.reloadResources(server.getPackRepository().getSelectedIds()).thenRun(() ->
                c.getSource().sendSuccess(() -> Component.translatable("rpmedicine.cmd.reloaded"), true));
        return 1;
    }

    private static int profile(CommandContext<CommandSourceStack> c) {
        MinecraftServer server = c.getSource().getServer();
        int stubs = StubRegistry.get(server).size();
        c.getSource().sendSuccess(() -> Component.translatable("rpmedicine.cmd.profile",
                String.format(Locale.ROOT, "%.1f", Profiler.microsPerTick()),
                String.format(Locale.ROOT, "%.2f", Profiler.stepsPerTick()),
                String.format(Locale.ROOT, "%.1f", Profiler.microsPerStep()),
                server.getPlayerCount(), stubs), false);
        return 1;
    }

    private static int injure(CommandContext<CommandSourceStack> c, double severity) throws CommandSyntaxException {
        String typeId = StringArgumentType.getString(c, "type");
        String partId = StringArgumentType.getString(c, "part");
        WoundType type = WoundType.byId(typeId).orElseThrow(() -> BAD_TYPE.create());
        BodyPart part = BodyPart.byId(partId).orElseThrow(() -> BAD_PART.create());
        MedicalSettings s = MedicalSettings.get();
        // Тяжесть задаётся напрямую: урон = тяжесть / 5; осложнения — по правилу датапака для этого типа.
        InjuryProfile prof = profileForType(type);
        double damage = severity / (s.severityPerDamage * Math.max(0.01, prof.severityMultiplier));
        int n = 0;
        for (LivingEntity t : patients(c)) {
            MedicalState m = Medical.state(t);
            InjuryProfile hp = copyAsHitPoint(prof, type);
            Injuries.Report rep = Injuries.apply(m, hp, damage, part, 0, Medical.traits(t), new Random(), s);
            Medical.changed(t);
            n++;
            String outcomes = rep.outcomes.toString().toLowerCase(Locale.ROOT);
            c.getSource().sendSuccess(() -> Component.translatable("rpmedicine.cmd.injured", t.getDisplayName(), typeId, partId,
                    String.format(Locale.ROOT, "%.0f", severity), outcomes), true);
        }
        return n;
    }

    private static InjuryProfile profileForType(WoundType type) {
        InjuryProfile p = DamageRules.INSTANCE.byId(
                new ResourceLocation("rpmedicine", "command/" + type.id));
        return p;
    }

    private static InjuryProfile copyAsHitPoint(InjuryProfile src, WoundType type) {
        InjuryProfile p = new InjuryProfile("command/" + type.id, type, InjuryProfile.Location.HIT_POINT);
        p.severityMultiplier = src.severityMultiplier;
        p.fracture = src.fracture;
        p.openFractureFraction = src.openFractureFraction;
        p.arterial = src.arterial;
        p.internal = src.internal;
        p.foreignBody = src.foreignBody;
        p.foreignBodyMin = src.foreignBodyMin;
        p.foreignBodyMax = src.foreignBodyMax;
        p.concussion = src.concussion;
        p.concussionPerSeverity = src.concussionPerSeverity;
        p.pneumothorax = src.pneumothorax;
        p.overflow = false;
        return p;
    }

    private static int heal(CommandContext<CommandSourceStack> c, String partId) throws CommandSyntaxException {
        int n = 0;
        for (LivingEntity t : patients(c)) {
            MedicalState m = Medical.state(t);
            if (partId.equalsIgnoreCase("all")) {
                boolean wasDown = m.isDown();
                m.resetKeepingHistory(MedicalSettings.get());
                if (wasDown && t instanceof ServerPlayer sp) DownedService.onWokeUp(sp);
            } else {
                BodyPart part = BodyPart.byId(partId).orElseThrow(() -> BAD_PART.create());
                m.healPart(part);
            }
            Medical.changed(t);
            n++;
            c.getSource().sendSuccess(() -> Component.translatable("rpmedicine.cmd.healed", t.getDisplayName(), partId), true);
        }
        return n;
    }

    /** Вылечить одно повреждение части: рану по номеру (как в inspect) или перелом, вывих, артерию, пули… (Ж14). */
    private static int healOne(CommandContext<CommandSourceStack> c, String partId, String what) throws CommandSyntaxException {
        BodyPart part = BodyPart.byId(partId).orElseThrow(() -> BAD_PART.create());
        Integer num = null;
        try {
            num = Integer.parseInt(what);
        } catch (NumberFormatException ignored) {
            if (!HEAL_KINDS.contains(what)) throw BAD_WHAT.create();
        }
        int n = 0;
        for (LivingEntity t : patients(c)) {
            MedicalState m = Medical.state(t);
            BodyPartState ps = m.part(part);
            boolean done;
            if (num != null) {
                done = num >= 1 && num <= ps.wounds.size();
                if (done) ps.wounds.remove(num - 1);
            } else {
                done = healKind(ps, what);
            }
            if (!done) {
                c.getSource().sendFailure(Component.translatable("rpmedicine.cmd.heal_nothing", t.getDisplayName(), partId, what));
                continue;
            }
            Medical.changed(t);
            n++;
            c.getSource().sendSuccess(() -> Component.translatable("rpmedicine.cmd.healed", t.getDisplayName(), partId + " " + what), true);
        }
        return n;
    }

    /** Убрать из части один вид повреждения; false — его не было. */
    private static boolean healKind(BodyPartState ps, String what) {
        switch (what) {
            case "fracture" -> {
                boolean had = ps.hasFracture();
                ps.fracture = BodyPartState.Fracture.NONE;
                ps.splint = false;
                ps.fractureHeal = 0;
                return had;
            }
            case "dislocation" -> {
                boolean had = ps.dislocated;
                ps.dislocated = false;
                return had;
            }
            case "arterial" -> {
                boolean had = ps.arterial;
                ps.arterial = false;
                return had;
            }
            case "internal" -> {
                boolean had = ps.internalBleed > 0;
                ps.internalBleed = 0;
                return had;
            }
            case "bullets", "fragments" -> {
                boolean bullets = what.equals("bullets");
                boolean had = bullets ? ps.bullets > 0 : ps.fragments > 0;
                if (bullets) ps.bullets = 0;
                else ps.fragments = 0;
                if (ps.bullets == 0 && ps.fragments == 0) ps.foreignBodySeconds = 0;
                return had;
            }
            case "infection" -> {
                boolean had = false;
                for (Wound w : ps.wounds) {
                    had |= w.isInfected() || w.infection > 0;
                    w.infection = 0;
                    w.infectionTimer = 0;
                    w.infectionStage = Wound.Infection.CLEAN;
                }
                return had;
            }
            case "necrosis" -> {
                boolean had = ps.necrosis > 0;
                ps.necrosis = 0;
                return had;
            }
            default -> {
                boolean had = ps.ischemia > 0;
                ps.ischemia = 0;
                return had;
            }
        }
    }

    private static int toughness(CommandContext<CommandSourceStack> c, double factor) throws CommandSyntaxException {
        int n = 0;
        MedicalSettings s = MedicalSettings.get();
        for (LivingEntity t : patients(c)) {
            MedicalState m = Medical.state(t);
            if (m == null) continue;
            if (factor > 0) {
                m.toughness = factor;
                Medical.changed(t);
            }
            String own = String.format(java.util.Locale.ROOT, "%.2f", m.toughness);
            String total = String.format(java.util.Locale.ROOT, "%.2f", DamageHandler.toughness(t, m, s));
            c.getSource().sendSuccess(() -> Component.translatable(factor > 0 ? "rpmedicine.cmd.toughness_set" : "rpmedicine.cmd.toughness",
                    t.getDisplayName(), own, total), factor > 0);
            n++;
        }
        return n;
    }

    private static int revive(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        int n = 0;
        for (LivingEntity t : patients(c)) {
            revive(t);
            n++;
            c.getSource().sendSuccess(() -> Component.translatable("rpmedicine.cmd.revived", t.getDisplayName()), true);
        }
        return n;
    }

    /** Поднять: устранить угрозу жизни и вернуть сознание (ГМ, команда и панель). */
    public static void revive(LivingEntity t) {
        MedicalSettings s = MedicalSettings.get();
        MedicalState m = Medical.state(t);
        if (m == null) return;
        boolean wasDown = Physiology.rescue(m, s, 0.7);
        Medical.changed(t);
        if (wasDown && t instanceof ServerPlayer sp) DownedService.onWokeUp(sp);
    }

    /** Вылечить всё (ГМ, команда и панель). */
    public static void healAll(LivingEntity t) {
        MedicalState m = Medical.state(t);
        if (m == null) return;
        boolean wasDown = m.isDown();
        m.resetKeepingHistory(MedicalSettings.get());
        Medical.changed(t);
        if (wasDown && t instanceof ServerPlayer sp) DownedService.onWokeUp(sp);
    }

    /** Убить по команде ГМа. */
    public static void gmKill(LivingEntity t, @Nullable Entity killer) {
        if (CorpseService.isCorpse(t)) return;
        if (t instanceof ServerPlayer sp) DownedService.kill(sp, DownedService.GM_KILL, null);
        else if (t instanceof BodyStubEntity stub) StubService.killStub(stub, DownedService.GM_KILL, killer);
    }

    private static int kill(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        int n = 0;
        Entity killer = c.getSource().getEntity();
        for (LivingEntity t : patients(c)) {
            if (CorpseService.isCorpse(t)) continue;
            if (t instanceof ServerPlayer sp) DownedService.kill(sp, DownedService.GM_KILL, null);
            else if (t instanceof BodyStubEntity stub) StubService.killStub(stub, DownedService.GM_KILL, killer);
            n++;
            c.getSource().sendSuccess(() -> Component.translatable("rpmedicine.cmd.killed", t.getDisplayName()), true);
        }
        return n;
    }

    /** {@code set <цели> tolerance <вещество> <0–100>}: 0 снимает и зависимость (третий этап, п. 11). */
    private static LiteralArgumentBuilder<CommandSourceStack> tolerance() {
        LiteralArgumentBuilder<CommandSourceStack> lit = Commands.literal("tolerance");
        for (Substance x : Substance.VALUES) {
            lit.then(Commands.literal(x.id).then(Commands.argument("value", DoubleArgumentType.doubleArg(0, 100)).executes(c -> {
                double v = DoubleArgumentType.getDouble(c, "value");
                int n = 0;
                for (LivingEntity t : patients(c)) {
                    MedicalState m = Medical.state(t);
                    m.tolerance[x.ordinal()] = v;
                    if (v <= 0) m.dependence &= ~x.bit();
                    m.sinceDose[x.ordinal()] = 0;
                    Medical.changed(t);
                    n++;
                    c.getSource().sendSuccess(() -> Component.translatable("rpmedicine.cmd.set", t.getDisplayName(), "tolerance " + x.id, v), true);
                }
                return n;
            })));
        }
        return lit;
    }

    /** {@code set <цели> organ <орган> <0–100>} (третий этап). */
    private static LiteralArgumentBuilder<CommandSourceStack> organ() {
        LiteralArgumentBuilder<CommandSourceStack> lit = Commands.literal("organ");
        for (Organ o : Organ.VALUES) {
            lit.then(Commands.literal(o.id).then(Commands.argument("value", DoubleArgumentType.doubleArg(0, 100)).executes(c -> {
                double v = DoubleArgumentType.getDouble(c, "value");
                int n = 0;
                for (LivingEntity t : patients(c)) {
                    MedicalState m = Medical.state(t);
                    m.organsMissing &= ~o.bit();
                    m.setOrgan(o, v);
                    Medical.changed(t);
                    n++;
                    c.getSource().sendSuccess(() -> Component.translatable("rpmedicine.cmd.set", t.getDisplayName(), "organ " + o.id, v), true);
                }
                return n;
            })));
        }
        return lit;
    }

    /** {@code amputate} / {@code restore}: часть руки или ноги вместе со всем, что дальше. */
    private static int limbs(CommandContext<CommandSourceStack> c, boolean amputate) throws CommandSyntaxException {
        BodyPart part = BodyPart.byId(StringArgumentType.getString(c, "part")).orElseThrow(() -> BAD_PART.create());
        if (!part.isLimb()) throw BAD_PART.create();
        int n = 0;
        for (LivingEntity t : patients(c)) {
            MedicalState m = Medical.state(t);
            if (amputate) {
                Limbs.removePart(m, part);
            } else {
                // Новая часть — своя история: следов травм нет (П11).
                Limbs.restore(m, part);
            }
            Medical.changed(t);
            n++;
            c.getSource().sendSuccess(() -> Component.translatable(amputate ? "rpmedicine.cmd.amputated" : "rpmedicine.cmd.restored",
                    t.getDisplayName(), Component.translatable(part.cutKey())), true);
        }
        return n;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> scalar(String name, double min, double max, BiConsumer<MedicalState, Double> setter) {
        return Commands.literal(name).then(Commands.argument("value", DoubleArgumentType.doubleArg(min, max)).executes(c -> {
            double v = DoubleArgumentType.getDouble(c, "value");
            int n = 0;
            for (LivingEntity t : patients(c)) {
                setter.accept(Medical.state(t), v);
                Medical.changed(t);
                n++;
                c.getSource().sendSuccess(() -> Component.translatable("rpmedicine.cmd.set", t.getDisplayName(), name,
                        String.format(Locale.ROOT, "%.1f", v)), true);
            }
            return n;
        }));
    }

    private static int hitboxes(CommandContext<CommandSourceStack> c, @Nullable Boolean forceState) throws CommandSyntaxException {
        ServerPlayer sp = c.getSource().getPlayerOrException();
        boolean on = faygolover.rpmedicine.server.HitboxDebugService.toggle(sp, forceState);
        c.getSource().sendSuccess(() -> Component.translatable(on ? "rpmedicine.cmd.hitboxes_on" : "rpmedicine.cmd.hitboxes_off"), false);
        return 1;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> foreign(String name, boolean bullets) {
        return Commands.literal(name).then(Commands.argument("part", StringArgumentType.word()).suggests(PARTS)
                .then(Commands.argument("count", IntegerArgumentType.integer(0, 20)).executes(c -> {
                    BodyPart part = BodyPart.byId(StringArgumentType.getString(c, "part")).orElseThrow(() -> BAD_PART.create());
                    int count = IntegerArgumentType.getInteger(c, "count");
                    int n = 0;
                    for (LivingEntity t : patients(c)) {
                        var ps = Medical.state(t).part(part);
                        if (bullets) ps.bullets = count;
                        else ps.fragments = count;
                        Medical.changed(t);
                        n++;
                        c.getSource().sendSuccess(() -> Component.translatable("rpmedicine.cmd.set", t.getDisplayName(), name + " " + part.id, count), true);
                    }
                    return n;
                })));
    }
}
