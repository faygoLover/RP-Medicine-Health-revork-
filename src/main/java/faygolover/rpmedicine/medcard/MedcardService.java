package faygolover.rpmedicine.medcard;

import faygolover.rpmedicine.core.BloodType;
import faygolover.rpmedicine.core.MedicalState;
import faygolover.rpmedicine.entity.BodyStubEntity;
import faygolover.rpmedicine.entity.CorpseEntity;
import faygolover.rpmedicine.item.MedcardItem;
import faygolover.rpmedicine.network.MedcardActionPacket;
import faygolover.rpmedicine.network.MedcardDataPacket;
import faygolover.rpmedicine.network.Network;
import faygolover.rpmedicine.server.Medical;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;
import faygolover.rpcore.api.BodyProfile;
import faygolover.rpcore.api.RpCoreAPI;
import faygolover.rpmedicine.core.MedicalSettings;
import faygolover.rpmedicine.item.LabReportItem;
import faygolover.rpmedicine.registry.ModItems;
import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.SplittableRandom;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.registries.RegistryObject;

/**
 * Медкарта (ТЗ второго этапа, п. 10): синхронизация роста, веса и группы с состоянием, предложения
 * записей после событий, правка с экрана, команда ГМа.
 */
public final class MedcardService {
    private MedcardService() {}

    /** Одинаковые предложения не чаще (очередь выстрелов не должна заваливать карту). */
    private static final long DEDUPE_MS = 10 * 60 * 1000L;
    public static final int MAX_TEXT = 300;
    private static final int MAX_ENTRIES = 500;
    /** Правок карты от игрока за секунду: экран шлёт поля титула разом, больше — только подделанный клиент. */
    private static final int MAX_ACTIONS_PER_SECOND = 20;
    private static final long ADD_COOLDOWN_MS = 1000L;

    /** UUID персонажа: у заглушки — её владельца. У трупа нет: карта принадлежит тому, кто возродился. */
    @Nullable
    public static UUID ownerOf(@Nullable Entity e) {
        if (e instanceof Player p) return p.getUUID();
        if (e instanceof BodyStubEntity stub && !(e instanceof CorpseEntity)) return stub.ownerId();
        return null;
    }

    /** Вход: имя; рост, вес и группа — из карты, если ГМ их задал, иначе карта берёт их у персонажа. */
    public static void onLogin(ServerPlayer sp) {
        Medcard c = MedcardStore.get(sp.server, sp.getUUID());
        MedicalState m = Medical.state(sp);
        if (m == null) return;
        c.name = sp.getGameProfile().getName();
        if (c.height > 0) m.heightCm = c.height;
        else c.height = m.heightCm;
        if (c.weight > 0) {
            double f = m.bloodFraction(MedicalSettings.get());
            m.weightKg = c.weight;
            m.bloodVolume = m.normalBlood(MedicalSettings.get()) * f;
        } else {
            c.weight = m.weightKg;
        }
        if (!c.bloodType.isEmpty()) BloodType.byId(c.bloodType).ifPresent(t -> m.bloodType = t);
        else if (m.bloodType != null) c.bloodType = m.bloodType.id;
        // Хронические состояния от перков — предложение записи один раз (третий этап, п. 11).
        var traits = Medical.traits(sp);
        // «Алкоголизм» — у Алкоголика (зависимость), не у «Закалённого» (аудит С5).
        String[][] chronic = {{"diabetic", String.valueOf(traits.diabetic)}, {"smoker", String.valueOf(traits.smoker)}, {"alcoholic", String.valueOf(traits.alcoholAddict)}};
        for (String[] ch : chronic) {
            if (!Boolean.parseBoolean(ch[1])) continue;
            String key = "chronic_" + ch[0];
            if (c.entries.stream().noneMatch(e -> e.key.equals(key))) c.add(key, List.of(), "", "", true);
        }
        Medical.changed(sp);
        MedcardStore.save(sp.server, c);
    }

    /**
     * Мод предлагает запись: она появляется в карте как «предложение» (принять, отклонить, изменить).
     * Аргументы, начинающиеся с {@code #}, — ключи перевода (часть тела и т.п.).
     */
    public static void propose(MinecraftServer server, @Nullable Entity patient, String key, List<String> args, String author) {
        propose(server, patient, key, args, author, "");
    }

    /** {@code circumstances} — обстоятельства травмы ({@code #ключ} — перевод), пусто — не известны. */
    public static void propose(MinecraftServer server, @Nullable Entity patient, String key, List<String> args, String author, String circumstances) {
        UUID uuid = ownerOf(patient);
        if (uuid == null) return;
        Medcard c = MedcardStore.get(server, uuid);
        long now = System.currentTimeMillis();
        for (Medcard.Entry e : c.entries) {
            if (e.proposed && e.key.equals(key) && e.args.equals(args) && now - e.time < DEDUPE_MS) return;
        }
        c.add(key, args, "", author, true).circumstances = circumstances == null ? "" : circumstances;
        if (c.entries.size() > MAX_ENTRIES) c.entries.remove(0);
        MedcardStore.save(server, c);
    }

    /** Женский персонаж (пол — в медкарте; замечание 28). */
    public static boolean female(@Nullable Entity e) {
        // Пол из анкеты тела RP Core, если она заполнена; иначе — из медкарты.
        if (e instanceof Player p) {
            BodyProfile prof = RpCoreAPI.profile(p);
            if (prof.filled() && prof.sex() != BodyProfile.Sex.NONE)
                return prof.sex() == BodyProfile.Sex.FEMALE;
        }
        UUID uuid = ownerOf(e);
        if (uuid == null || e.getServer() == null) return false;
        return MedcardStore.get(e.getServer(), uuid).gender.equals("f");
    }

    /** Голос по полу: мужской или женский вариант звука (стоны, вскрики, кашель). */
    public static SoundEvent voice(@Nullable Entity e, RegistryObject<SoundEvent> male,
                                                        RegistryObject<SoundEvent> female) {
        return female(e) ? female.get() : male.get();
    }

    /** Открыть карту: проверяется, что у игрока карта этого персонажа (или он оператор). */
    public static void open(ServerPlayer viewer, UUID uuid) {
        if (!canAccess(viewer, uuid)) return;
        Network.send(viewer, MedcardDataPacket.of(MedcardStore.get(viewer.server, uuid)));
    }

    private static boolean canAccess(ServerPlayer viewer, UUID uuid) {
        if (viewer.hasPermissions(2)) return true;
        for (ItemStack st : new ItemStack[]{viewer.getMainHandItem(), viewer.getOffhandItem()}) {
            if (st.getItem() instanceof MedcardItem && uuid.equals(MedcardItem.owner(st))) return true;
        }
        return false;
    }

    /** Поля титула, которые правят с экрана карты (рост, вес и группу — только ГМ командой). */
    private static final Set<String> EDITABLE = Set.of("fullName", "callsign", "serviceDate", "birthDate", "gender",
            "department", "allergies", "chronic", "medications", "implants", "disability", "comment", "marks", "closed", "bloodNoted");

    /** Правка с экрана карты. Открыть и дописать может любой с картой (известная проблема 1.10). */
    public static void onAction(ServerPlayer sp, MedcardActionPacket p) {
        if (!canAccess(sp, p.uuid()) || overLimit(sp)) return;
        Medcard c = MedcardStore.get(sp.server, p.uuid());
        String me = sp.getGameProfile().getName();
        switch (p.op()) {
            case ADD -> {
                String text = clip(p.value(0));
                if (!text.isBlank() && !addedJustNow(c, me)) {
                    Medcard.Entry e = c.add("", List.of(), text, me, false);
                    e.circumstances = clip(p.value(1));
                    e.consequences = clip(p.value(2));
                }
            }
            case EDIT -> {
                Medcard.Entry e = c.entry(p.entryId());
                if (e != null) {
                    String text = clip(p.value(0));
                    if (!text.isBlank()) e.text = text;
                    e.circumstances = clip(p.value(1));
                    e.consequences = clip(p.value(2));
                    e.proposed = false;
                    if (!e.author.contains(me)) e.author = e.author.isEmpty() ? me : e.author + ", " + me;
                }
            }
            case ACCEPT -> {
                Medcard.Entry e = c.entry(p.entryId());
                if (e != null) e.proposed = false;
            }
            case DECLINE -> {
                Medcard.Entry e = c.entry(p.entryId());
                if (e != null && e.proposed) c.entries.remove(e);
            }
            case SET -> {
                if (!EDITABLE.contains(p.field())) return;
                setField(c, p.field(), clip(p.value(0)));
            }
            case ATTACH_LAB -> {
                // Вложить бланк анализа этого пациента из инвентаря (замечание 06.10).
                var inv = sp.getInventory();
                for (int i = 0; i < inv.getContainerSize(); i++) {
                    var st = inv.getItem(i);
                    if (!st.is(ModItems.LAB_REPORT.get()) || !p.uuid().equals(LabReportItem.patient(st)))
                        continue;
                    var r = LabReportItem.read(st);
                    if (r == null) continue;
                    // Анализ показал группу — она и вносится в карту.
                    BloodType.byLabel(r.bloodType()).ifPresent(t -> c.bloodNoted = t.id);
                    double[] v = r.values();
                    c.add("lab", List.of(r.bloodType().isEmpty() ? "?" : r.bloodType(), String.valueOf(Math.round(v[0])),
                            String.format(Locale.ROOT, "%.1f", v[1]), r.sepsis() ? "#rpmedicine.medcard.yes" : "#rpmedicine.medcard.no"), "", me, false);
                    c.add("lab_nutrition", List.of(String.valueOf(Math.round(v[5])), String.format(Locale.ROOT, "%.1f", v[6]),
                            String.format(Locale.ROOT, "%.1f", v[7]), String.valueOf(Math.round(v[8]))), "", me, false);
                    st.shrink(1);
                    break;
                }
            }
        }
        while (c.entries.size() > MAX_ENTRIES) c.entries.remove(0);
        MedcardStore.save(sp.server, c);
        Network.send(sp, MedcardDataPacket.of(c));
    }

    private static boolean overLimit(ServerPlayer sp) {
        var d = Medical.data(sp);
        if (d == null) return false;
        int now = sp.server.getTickCount();
        if (now - d.medcardWindowTick >= 20 || now < d.medcardWindowTick) {
            d.medcardWindowTick = now;
            d.medcardWindowCount = 0;
        }
        return ++d.medcardWindowCount > MAX_ACTIONS_PER_SECOND;
    }

    /** Последняя запись — только что от этого же автора. */
    private static boolean addedJustNow(Medcard c, String author) {
        if (c.entries.isEmpty()) return false;
        Medcard.Entry last = c.entries.get(c.entries.size() - 1);
        return !last.proposed && author.equals(last.author) && System.currentTimeMillis() - last.time < ADD_COOLDOWN_MS;
    }

    private static String clip(String s) {
        return s.length() > MAX_TEXT ? s.substring(0, MAX_TEXT) : s;
    }

    /** Поле титула по имени (с экрана и командой ГМа). */
    static void setField(Medcard c, String field, String v) {
        switch (field) {
            case "fullName" -> c.fullName = v.length() > 64 ? v.substring(0, 64) : v;
            case "callsign" -> c.callsign = v.length() > 32 ? v.substring(0, 32) : v;
            case "serviceDate" -> c.serviceDate = v.length() > 16 ? v.substring(0, 16) : v;
            case "birthDate" -> c.birthDate = v.length() > 16 ? v.substring(0, 16) : v;
            case "gender" -> c.gender = v.equals("m") || v.equals("f") ? v : "";
            case "department" -> c.department = Arrays.asList(Medcard.DEPARTMENTS).contains(v) ? v : "";
            case "allergies" -> c.allergies = v;
            case "chronic" -> c.chronic = v;
            case "medications" -> c.medications = v;
            case "implants" -> c.implants = v;
            case "disability" -> c.disability = v;
            case "comment" -> c.comment = v;
            case "marks" -> {
                try {
                    c.marks = Integer.parseInt(v.trim()) & 7;
                } catch (NumberFormatException ignored) {
                }
            }
            case "closed" -> c.closed = v.equals("1") || v.equalsIgnoreCase("true");
            case "bloodNoted" -> c.bloodNoted = BloodType.byId(v).map(t -> t.id).orElse("");
            default -> { }
        }
    }

    /** Команда ГМа: рост, вес, группа, аллергии, хронические состояния. */
    public static Component gmSet(MinecraftServer server, UUID uuid, String name, String field, String value) {
        Medcard c = MedcardStore.get(server, uuid);
        if (c.name.isEmpty()) c.name = name;
        ServerPlayer online = server.getPlayerList().getPlayer(uuid);
        MedicalState m = online != null ? Medical.state(online) : null;
        var s = MedicalSettings.get();
        switch (field) {
            case "height" -> {
                double v = Double.parseDouble(value);
                if (v < 100 || v > 250) throw new IllegalArgumentException("100–250");
                c.height = v;
                if (m != null) m.heightCm = v;
            }
            case "weight" -> {
                double v = Double.parseDouble(value);
                if (v < 20 || v > 300) throw new IllegalArgumentException("20–300");
                c.weight = v;
                if (m != null) {
                    double f = m.bloodFraction(s);
                    m.weightKg = v;
                    m.bloodVolume = m.normalBlood(s) * f;
                }
            }
            case "blood_type" -> {
                BloodType t = value.equalsIgnoreCase("random") ? BloodType.random(s.bloodTypeWeights, new SplittableRandom())
                        : BloodType.byId(value).orElseThrow(() -> new IllegalArgumentException("o-, o+, a-, a+, b-, b+, ab-, ab+, random"));
                c.bloodType = t.id;
                c.bloodNoted = t.id;
                if (m != null) m.bloodType = t;
            }
            case "gender" -> {
                if (!value.equals("m") && !value.equals("f") && !value.equals("-")) throw new IllegalArgumentException("m, f, -");
                c.gender = value.equals("-") ? "" : value;
            }
            case "department" -> {
                if (!Arrays.asList(Medcard.DEPARTMENTS).contains(value)) throw new IllegalArgumentException("health, security, research, engineering, admin");
                c.department = value;
            }
            default -> {
                String f = switch (field) {
                    case "full_name" -> "fullName";
                    case "birth_date" -> "birthDate";
                    case "service_date" -> "serviceDate";
                    default -> field;
                };
                if (!EDITABLE.contains(f)) throw new IllegalArgumentException(
                        "height, weight, blood_type, full_name, callsign, birth_date, service_date, gender, department, allergies, chronic, medications, implants, disability, comment");
                setField(c, f, value);
            }
        }
        if (online != null) Medical.changed(online);
        MedcardStore.save(server, c);
        return Component.translatable("rpmedicine.cmd.card_set", c.name, field, value).withStyle(ChatFormatting.GREEN);
    }
}
