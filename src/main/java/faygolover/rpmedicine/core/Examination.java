package faygolover.rpmedicine.core;

import faygolover.rpmedicine.core.BodyPartState.Fracture;
import faygolover.rpmedicine.core.MedicalState.Down;
import faygolover.rpmedicine.core.MedicalState.Heart;
import faygolover.rpmedicine.core.MedicalState.Pneumo;

import java.util.ArrayList;
import java.util.List;
import java.util.Arrays;
import java.util.Locale;

/**
 * Что видно при осмотре (п. 6.3 и 7 ТЗ). Цифр нет: только строки-ключи перевода с детализацией по
 * уровню медицины осматривающего. Результат уходит клиенту — поэтому здесь отсекается всё, что
 * осматривающему знать не положено.
 */
public final class Examination {
    private Examination() {}

    /** Строка осмотра: ключ перевода {@code rpmedicine.exam.<key>} и целые аргументы. */
    public record Line(String key, int[] args) {
        public Line(String key) {
            this(key, new int[0]);
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Line l && l.key.equals(key) && Arrays.equals(l.args, args);
        }

        @Override
        public int hashCode() {
            return key.hashCode() * 31 + Arrays.hashCode(args);
        }
    }

    /**
     * Отметка раны на рисунке тела, по одной на рану в том же порядке, что строки ран.
     *
     * @param type  порядковый номер {@link WoundType} или −1 — осматривающий видит просто рану
     * @param color 1–4, как у части
     * @param bleed сила кровотечения 0–4
     */
    public record Mark(int type, int color, int bleed, int flags) {
        public static final int DRESSED = 1, SOAKED = 2, SUTURED = 4, INFECTED = 8, THROUGH = 16;

        public boolean has(int flag) {
            return (flags & flag) != 0;
        }
    }

    /**
     * Осмотр части: цвет 0–5 (норма … критично, 5 — части нет), строки, отметки ран и признаки для рисунка.
     * Чего осматривающий не знает, того нет и здесь.
     */
    public record PartView(BodyPart part, int color, List<Line> lines, List<Mark> marks, int flags) {
        public static final int FRACTURE = 1, OPEN_FRACTURE = 2, TOURNIQUET = 4, SPLINT = 8, OCCLUSIVE = 16, BULLET = 32,
                SUSPECT = 64, SCANNED = 128, GONE = 256, PROSTHESIS = 512, DEAD = 1024, STUMP = 2048,
                SURGERY_OPEN = 4096, SURGERY_CLAMPED = 8192, SURGERY_RETRACTED = 16384,
                PROSTHESIS_BROKEN = 32768, PALPATED = 65536;

        public boolean has(int flag) {
            return (flags & flag) != 0;
        }

        /** Строка начинает новую рану: {@link #marks} идут в том же порядке. */
        public static boolean startsWound(String key) {
            return key.equals("wound") || key.equals("wound_severity") || key.equals("wound_shrapnel")
                    || key.startsWith("wound_type") || key.startsWith("wound_holes");
        }

        /** Строка относится к ране над ней. */
        public static boolean belongsToWound(String key) {
            return key.equals("wound_pus") || key.equals("wound_inflamed") || key.startsWith("dressing_") || key.equals("sutured")
                    || key.equals("suture_weak") || key.startsWith("shot_") || key.startsWith("burn_degree") || key.startsWith("frostbite_degree")
                    || key.equals("fragments_likely") || key.equals("fragments_superficial");
        }
    }

    /**
     * @param organs состояние органов по {@link Organ}: −1 — неизвестно, 0 — цел, 1–4 — повреждён, 5 — нет
     * @param slow   причины, что замедляет ({@code rpmedicine.hinder.<ключ>})
     * @param aim    причины, что сбивает прицел
     */
    public record View(List<PartView> parts, List<Line> general, int level, List<Integer> organs, List<String> slow, List<String> aim) {
        public View withGeneral(List<Line> lines) {
            return new View(parts, lines, level, organs, slow, aim);
        }
    }

    public static int bleedClass(double mlPerMin, MedicalSettings s) {
        if (mlPerMin <= 1) return 0;
        if (mlPerMin <= s.slightBleedMax) return 1;
        if (mlPerMin <= s.moderateBleedMax) return 2;
        if (mlPerMin <= s.heavyBleedMax) return 3;
        return 4;
    }

    /** Цвет части 0–4 по тому, что видно глазами: целостность, кровь, перелом. */
    public static int partColor(MedicalState m, BodyPartState ps, MedicalSettings s) {
        return partColor(m, ps, s, false);
    }

    /** @param dead тело мертво: раны уже не кровят */
    static int partColor(MedicalState m, BodyPartState ps, MedicalSettings s, boolean dead) {
        return partColor(m, ps, s, dead, true);
    }

    /** @param knownHidden известны ли скрытые (закрытый перелом, вывих) — после пальпации/сканера/себе */
    static int partColor(MedicalState m, BodyPartState ps, MedicalSettings s, boolean dead, boolean knownHidden) {
        // 5 — часть разрушена или её нет (серая).
        if (ps.isDestroyed(s) || ps.missing && Limbs.stumpHealed(ps)) return 5;
        int c = 0;
        // От максимума части: зажившая часть со шрамами — зелёная (П11).
        double integ = ps.relativeIntegrity();
        if (integ < 95) c = 1;
        if (integ < 70) c = 2;
        if (integ < 45) c = 3;
        if (integ < 20) c = 4;
        int b = dead ? 0 : bleedClass(Physiology.partExternalBleed(m, ps, s), s);
        if (b >= 4) c = Math.max(c, 4);
        else if (b == 3) c = Math.max(c, 3);
        else if (b == 2) c = Math.max(c, 2);
        else if (b == 1) c = Math.max(c, 1);
        if (ps.fracture == Fracture.OPEN) c = Math.max(c, 3);
        else if (ps.fracture == Fracture.CLOSED && knownHidden) c = Math.max(c, 2);
        if (ps.dislocated && knownHidden) c = Math.max(c, 2);
        // Мышцы (тренировки): боль — слегка подсвечена, растяжение и надрыв — заметно.
        if (ps.muscle == 1) c = Math.max(c, 1);
        else if (ps.muscle >= 2) c = Math.max(c, ps.muscle == 3 ? 3 : 2);
        return c;
    }

    /**
     * @param level уровень медицины осматривающего
     * @param self  осмотр себя: детализация не выше {@code selfViewMaxLevel}
     */
    public static View examine(MedicalState m, int level, boolean self, MedicalSettings s) {
        return examine(m, level, self, s, 0, PatientTraits.NONE);
    }

    /** @param scanned части, просканированные с открытия панели (биты {@link BodyPart}): их кости и органы известны */
    public static View examine(MedicalState m, int level, boolean self, MedicalSettings s, int scanned, PatientTraits traits) {
        return examine(m, level, self, s, scanned, traits, false);
    }

    /**
     * @param scanned части, просканированные с открытия панели (биты {@link BodyPart}): их кости и органы известны
     * @param gm      ГМ в креативе видит органы без сканера
     */
    public static View examine(MedicalState m, int level, boolean self, MedicalSettings s, int scanned, PatientTraits traits, boolean gm) {
        return examine(m, level, self, s, scanned, -1, traits, gm);
    }

    /**
     * @param scanned  части, просканированные с открытия панели (биты {@link BodyPart}): их кости и органы известны
     * @param palpated части, осмотренные пальпацией (биты {@link BodyPart}): закрытые переломы, пули, выходное, тип похожих ран
     * @param gm       ГМ в креативе видит всё без сканера и пальпации
     */
    public static View examine(MedicalState m, int level, boolean self, MedicalSettings s, int scanned, int palpated, PatientTraits traits, boolean gm) {
        int lvl = self ? Math.min(level, s.selfViewMaxLevel) : level;
        List<PartView> parts = new ArrayList<>();
        for (BodyPartState ps : m.parts) {
            boolean scan = (scanned & 1 << ps.part.ordinal()) != 0 && !ps.missing;
            boolean palp = self || gm || scan || ps.surgery != BodyPartState.SurgeryStage.NONE
                    || (palpated & 1 << ps.part.ordinal()) != 0;
            int color = partColor(m, ps, s, false, palp);
            List<Line> lines = partLines(m, ps, lvl, self, palp, s);
            if (scan) {
                lines.add(new Line("scan_title"));
                for (String w : Diagnostics.scanPart(m, ps.part)) lines.add(new Line("@rpmedicine.word." + w));
            }
            parts.add(new PartView(ps.part, color, lines, marks(m, ps, lvl, color, palp, s), flags(m, ps, lvl, scan, palp, s)));
        }
        List<Integer> organs = new ArrayList<>();
        for (Organ o : Organ.VALUES) {
            boolean visible = gm || (scanned & 1 << o.part.ordinal()) != 0
                    || m.part(o.part).surgery == BodyPartState.SurgeryStage.RETRACTED;
            organs.add(visible ? organColor(m, o) : -1);
        }
        GameplayEffects.Causes c = GameplayEffects.causes(m, traits, s);
        return new View(parts, general(m, lvl, self, s), lvl, organs, filterCauses(c.slow(), lvl, self, gm), filterCauses(c.aim(), lvl, self, gm));
    }

    /** Скрыть диагнозы, которые осматривающий ещё не вправе знать (вывих до ур. 4, скрытая ломка/паника/слабость до ур. 2). */
    private static List<String> filterCauses(java.util.Set<String> raw, int lvl, boolean self, boolean gm) {
        if (raw.isEmpty() || self || gm || lvl >= 4) return List.copyOf(raw);
        java.util.LinkedHashSet<String> out = new java.util.LinkedHashSet<>();
        for (String k : raw) {
            if (k.startsWith("leg_dislocation_")) {
                out.add("leg_fracture_" + k.substring("leg_dislocation_".length()));
                continue;
            }
            if (k.startsWith("arm_dislocation_")) {
                out.add("arm_fracture_" + k.substring("arm_dislocation_".length()));
                continue;
            }
            if (lvl < 2 && (k.equals("withdrawal") || k.equals("weakness") || k.equals("panic") || k.equals("dizzy"))) continue;
            out.add(k);
        }
        return List.copyOf(out);
    }

    /** Цвет органа на снимке: те же ступени, что слова сканера. */
    static int organColor(MedicalState m, Organ o) {
        String w = Diagnostics.organWord(m, o);
        return w == null ? 0 : switch (w) {
            case "bruise" -> 1;
            case "damage" -> 3;
            case "severe" -> 4;
            default -> 5;
        };
    }

    /** Понятен ли тип раны при нынешнем осмотре: ожог/обморожение/ушиб видны сразу, похожие — после пальпации или опытному медику. */
    static boolean woundTypeKnown(Wound w, int lvl, boolean palp) {
        if (lvl <= 0) return false;
        if (palp) return true;
        if (w.type == WoundType.BRUISE || w.type == WoundType.BURN || w.type == WoundType.FROSTBITE) return true;
        if (lvl >= 4 && (w.type == WoundType.CUT || w.type == WoundType.BITE || w.type == WoundType.SHRAPNEL)) return true;
        return lvl >= 6;
    }

    /** Отметки ран: вид раны — с уровня 1 (похожие — после пальпации), тяжесть — с уровня 2 (ниже цветом части), воспаление — с уровня 4. */
    static List<Mark> marks(MedicalState m, BodyPartState ps, int lvl, int partColor, boolean palp, MedicalSettings s) {
        List<Mark> out = new ArrayList<>();
        boolean cut = Physiology.isUnderTourniquet(m, ps.part);
        for (Wound w : ps.wounds) {
            int f = 0;
            int bleed = cut ? 0 : bleedClass(w.bleed(s), s);
            if (w.isDressed()) f |= Mark.DRESSED | (bleed > 0 ? Mark.SOAKED : 0);
            if (w.sutured) f |= Mark.SUTURED;
            if (w.isInfected() && lvl >= 4) f |= Mark.INFECTED;
            if (palp && w.type == WoundType.GUNSHOT && w.exits > 0 && lvl >= 1) f |= Mark.THROUGH;
            int color = lvl >= 2 ? severityWord(w.severity) + 1 : Math.max(1, Math.min(4, partColor));
            out.add(new Mark(woundTypeKnown(w, lvl, palp) ? w.type.ordinal() : -1, color, bleed, f));
        }
        return out;
    }

    static int flags(MedicalState m, BodyPartState ps, int lvl, boolean scan, boolean palp, MedicalSettings s) {
        int f = 0;
        // Открытый перелом виден сразу; закрытый (и рёбра) — только себе, после пальпации или по снимку.
        if (ps.hasFracture() && !ps.missing) {
            if (ps.fracture == Fracture.OPEN) {
                f |= PartView.FRACTURE | PartView.OPEN_FRACTURE;
            } else if (palp && (ps.part != BodyPart.CHEST || lvl >= 2 || scan)) {
                f |= PartView.FRACTURE;
            }
        }
        if (ps.hasTourniquet() || ps.part == BodyPart.HEAD && m.neckTourniquet != BodyPartState.Tourniquet.NONE) f |= PartView.TOURNIQUET;
        if (ps.splint) f |= PartView.SPLINT;
        if (ps.occlusive) f |= PartView.OCCLUSIVE;
        if (ps.hasForeignBodies() && (scan || palp && lvl >= 3)) f |= PartView.BULLET;
        if (lvl >= 2 && !scan && (ps.internalBleed > 0 || ps.part == BodyPart.CHEST && m.pneumo != Pneumo.NONE)) f |= PartView.SUSPECT;
        if (scan) f |= PartView.SCANNED;
        if (palp) f |= PartView.PALPATED;
        if (ps.missing) {
            f |= PartView.GONE;
            if (Limbs.stump(m, ps.part) == ps.part) f |= PartView.STUMP;
        }
        if (ps.missing && Limbs.installedProsthesis(m, ps.part) != BodyPartState.Prosthesis.NONE) {
            f |= PartView.PROSTHESIS;
            if (Limbs.prosthesisBroken(m, ps.part)) f |= PartView.PROSTHESIS_BROKEN;
        }
        if (!ps.missing && ps.necrosis > 0) f |= PartView.DEAD;
        if (ps.surgery == BodyPartState.SurgeryStage.OPEN) f |= PartView.SURGERY_OPEN;
        else if (ps.surgery == BodyPartState.SurgeryStage.CLAMPED) f |= PartView.SURGERY_CLAMPED;
        else if (ps.surgery == BodyPartState.SurgeryStage.RETRACTED) f |= PartView.SURGERY_RETRACTED;
        return f;
    }

    /**
     * Куда годится предмет, судя по тому, что видно: подсветка мест при перетаскивании. Правила лечения проверяет
     * сервер, здесь только подсказка без скрытых сведений.
     */
    public static boolean suits(TreatmentAction a, View v, BodyPart part) {
        // Труп не лечат: на мёртвом теле подходят только действия из Autopsy.allowedOnDead.
        boolean dead = !v.general().isEmpty() && v.general().get(0).key().equals("dead");
        if (dead && !Autopsy.allowedOnDead(a)) return false;
        PartView p = v.parts().get(part.ordinal());
        if (p.has(PartView.GONE)) {
            if (!p.has(PartView.STUMP)) return false;
            return switch (a) {
                case REATTACH -> !p.has(PartView.PROSTHESIS);
                case INSTALL_PROSTHESIS -> !p.has(PartView.PROSTHESIS) && p.marks().isEmpty();
                case BANDAGE, PRESSURE_DRESSING, HEMOSTATIC -> p.marks().stream()
                        .anyMatch(w -> !w.has(Mark.DRESSED) && !w.has(Mark.SUTURED));
                case SUTURE -> p.marks().stream().anyMatch(w -> !w.has(Mark.SUTURED));
                case SCISSORS -> p.marks().stream().anyMatch(w -> w.has(Mark.SUTURED));
                default -> false;
            };
        }
        if (a.target != TreatmentAction.Target.PART) return true;
        boolean inSurgery = p.has(PartView.SURGERY_OPEN) || p.has(PartView.SURGERY_CLAMPED) || p.has(PartView.SURGERY_RETRACTED);
        return switch (a) {
            case BANDAGE, PRESSURE_DRESSING, HEMOSTATIC -> p.marks().stream()
                    .anyMatch(w -> !w.has(Mark.DRESSED) && !w.has(Mark.SUTURED) && w.type() != WoundType.BRUISE.ordinal());
            // Жгут держит только то, что ниже него.
            case TOURNIQUET, ESMARCH -> part.acceptsTourniquet() && !p.has(PartView.TOURNIQUET) && v.parts().stream()
                    .anyMatch(o -> o.part().isDistalTo(part) && o.marks().stream().anyMatch(w -> w.bleed() > 0));
            case SPLINT -> p.part().isLimb() && p.has(PartView.FRACTURE) && !p.has(PartView.SPLINT);
            case OCCLUSIVE -> p.part() == BodyPart.CHEST && !p.marks().isEmpty() && !p.has(PartView.OCCLUSIVE);
            case NEEDLE, DRAIN -> p.part() == BodyPart.CHEST;
            case SURGICAL_KIT -> p.part().isTorso();
            case CATHETER -> p.part().isArm();
            case SUTURE -> inSurgery || p.marks().stream().anyMatch(w -> !w.has(Mark.SUTURED)
                    && w.type() != WoundType.BRUISE.ordinal() && (w.type() < 0 || !WoundType.byOrdinal(w.type()).isThermal()));
            case SCISSORS -> p.marks().stream().anyMatch(w -> w.has(Mark.SUTURED));
            case TWEEZERS -> p.has(PartView.BULLET) || p.has(PartView.SURGERY_RETRACTED);
            case SCANNER -> !p.has(PartView.SCANNED);
            // Цвет без ран: забитые мышцы (разогревающая мазь).
            case DRUG_TOPICAL -> !p.marks().isEmpty() || p.color() > 0;
            case INCISE -> !inSurgery && (dead || p.color() > 0 || p.has(PartView.FRACTURE) || p.has(PartView.BULLET) || p.has(PartView.SUSPECT) || p.has(PartView.DEAD));
            case CLAMP -> p.has(PartView.SURGERY_OPEN);
            case RETRACT -> p.has(PartView.SURGERY_CLAMPED) && p.part() != BodyPart.HEAD;
            case VESSEL_SUTURE -> p.has(PartView.SURGERY_RETRACTED);
            case OSTEOSYNTHESIS -> dead ? p.part() == BodyPart.HEAD && p.has(PartView.SURGERY_CLAMPED)
                    : p.part() == BodyPart.HEAD && p.has(PartView.SURGERY_CLAMPED) || p.part().isLimb() && p.has(PartView.SURGERY_RETRACTED);
            case AMPUTATE -> p.part().isLimb() && p.has(PartView.SURGERY_RETRACTED);
            case ORGAN_REMOVE, TRANSPLANT -> p.has(PartView.SURGERY_RETRACTED) && (p.part().isTorso() || p.part() == BodyPart.HEAD);
            default -> false;
        };
    }

    /** Следующий шаг операции на раскрытой части: зажим, ретрактор, затем то, что внутри, и закрыть. */
    public static String nextSurgeryStep(MedicalState m, BodyPartState ps) {
        boolean head = ps.part == BodyPart.HEAD;
        return switch (ps.surgery) {
            case OPEN -> "clamp";
            case CLAMPED -> head ? (ps.skullClosed ? "close" : "trepan") : "retract";
            default -> {
                if (ps.arterial) yield "vessel";
                if (ps.hasForeignBodies()) yield "tweezers";
                if (ps.hasFracture() && !ps.fixated && ps.part.isLimb()) yield "osteosynthesis";
                if (ps.internalBleed > 0) yield "bleed_suture";
                if (ps.part == BodyPart.CHEST && m.pneumo != MedicalState.Pneumo.NONE) yield "drain";
                for (Organ o : Organ.VALUES) if (o.part == ps.part && m.organs[o.ordinal()] > 0) yield "organ_suture";
                yield head ? "skull_back" : "close";
            }
        };
    }

    /** Сустав, который вывихивает эта часть: плечо, локоть, запястье, бедро, колено, голеностоп. */
    static String joint(BodyPart p) {
        return (p.isArm() ? new String[]{"shoulder", "elbow", "wrist"} : new String[]{"hip", "knee", "ankle"})[p.pos];
    }

    static List<Line> partLines(MedicalState m, BodyPartState ps, int lvl, boolean self, boolean palp, MedicalSettings s) {
        List<Line> out = new ArrayList<>();
        // Операция — первой строкой, следующий шаг сразу под ней: в конце длинного списка его не находили (замечание живого теста 20).
        if (ps.surgery != BodyPartState.SurgeryStage.NONE) {
            String stage = ps.part == BodyPart.HEAD && ps.surgery == BodyPartState.SurgeryStage.RETRACTED ? "skull_open"
                    : ps.surgery.name().toLowerCase(Locale.ROOT);
            out.add(new Line("surgery_" + stage, new int[]{(int) (ps.surgeryOpenSeconds / 60)}));
            // Опытный медик видит, какой шаг операции следующий (замечание 74).
            if (lvl >= 6) out.add(new Line("next_step_" + nextSurgeryStep(m, ps)));
        }
        if (ps.missing && Limbs.stump(m, ps.part) != ps.part) {
            // Отнято выше: культя и протез описаны на ней.
            out.add(new Line("part_gone"));
        } else if (ps.missing) {
            out.add(new Line(Limbs.stumpHealed(ps) ? "stump_healed" : "stump"));
            if (ps.prosthesis != BodyPartState.Prosthesis.NONE) {
                out.add(new Line("prosthesis_" + ps.prosthesis.name().toLowerCase(Locale.ROOT)));
                if (ps.prosthesisCovered && !ps.prosthesisBroken()) out.add(new Line("prosthesis_covered"));
                if (ps.prosthesisSleeve && !ps.prosthesisBroken()) out.add(new Line("prosthesis_sleeve"));
                if (ps.prosthesisBroken()) out.add(new Line("prosthesis_broken"));
                else if (ps.prosthesisDurability < 30) out.add(new Line("prosthesis_critical"));
                else if (ps.prosthesisDurability < 70) out.add(new Line("prosthesis_damaged"));
            }
        }
        if (ps.necrosis > 0 && !ps.missing) {
            if (lvl >= 4) out.add(new Line(Limbs.irreversible(ps, s) ? "necrosis_irreversible" : "necrosis_reversible", new int[]{(int) ps.necrosis}));
            else if (lvl >= 2) out.add(new Line("necrosis"));
            else out.add(new Line("skin_black"));
        }
        for (Wound w : ps.wounds) {
            if (lvl <= 0) {
                out.add(new Line(noviceWound(w, palp)));
            } else if (!woundTypeKnown(w, lvl, palp)) {
                out.add(lvl >= 2 ? new Line("wound_severity", new int[]{severityWord(w.severity)}) : new Line("wound"));
            } else if (lvl == 1) {
                out.add(new Line("wound_type", new int[]{w.type.ordinal()}));
            } else {
                out.add(new Line("wound_typed_severity", new int[]{w.type.ordinal(), severityWord(w.severity)}));
            }
            if (palp) channelLines(out, ps, w, lvl);
            if (w.type == WoundType.BURN && lvl >= 1) out.add(new Line("burn_degree", new int[]{w.burnDegree(s)}));
            if (w.type == WoundType.FROSTBITE && lvl >= 1) out.add(new Line("frostbite_degree", new int[]{w.burnDegree(s)}));
            // Признаки инфекции раны — с уровня 4 (второй этап, п. 3).
            if (w.isInfected() && lvl >= 4) out.add(new Line(w.infection >= 60 ? "wound_pus" : "wound_inflamed"));
            if (w.isDressed()) {
                // Качество повязки видно с уровня 2; промокает ли — видно всем.
                int q = lvl >= 2 ? (w.dressingQuality >= 0.85 ? 0 : w.dressingQuality >= 0.6 ? 1 : 2) : 0;
                out.add(new Line("dressing_" + w.dressing.id + (q > 0 ? "_q" : ""), new int[]{q}));
                double under = Physiology.isUnderTourniquet(m, ps.part) ? 0 : w.bleed(s);
                int uc = bleedClass(under, s);
                if (uc > 0) out.add(lvl <= 0 ? new Line("dressing_soaking") : new Line("dressing_seeping", new int[]{uc}));
            }
            if (w.sutured) out.add(new Line(w.weakSuture() && lvl >= 3 ? "suture_weak" : "sutured"));
        }
        double bleed = Physiology.partExternalBleed(m, ps, s);
        int bc = bleedClass(bleed, s);
        boolean arterial = ps.arterial && !Physiology.isUnderTourniquet(m, ps.part);
        if (arterial) bc = 4;
        if (bc > 0) {
            // Детализация по уровню: 0 — «кровит», 1–2 — сила, 3 — ещё и вид, 4+ — и мл/мин.
            if (lvl <= 0) out.add(new Line(bc >= 3 ? "bleeding_heavy" : "bleeding"));
            else if (lvl <= 2) out.add(new Line("bleeding_class_" + bc));
            else {
                int kind = arterial ? 2 : bc >= 2 ? 1 : 0;
                out.add(new Line("bleeding_kind", new int[]{bc, kind}));
                if (lvl >= 4) out.add(new Line("bleeding_rate", new int[]{(int) Math.round(bleed)}));
            }
        }
        if (ps.hasFracture()) {
            boolean visibleFracture = ps.fracture == Fracture.OPEN || palp;
            if (visibleFracture) {
                if (lvl <= 0) out.add(new Line("broken"));
                else if (ps.part == BodyPart.CHEST) out.add(new Line(lvl >= 2 ? "fracture_ribs" : "chest_pain_breathing"));
                else out.add(new Line(ps.fracture == Fracture.OPEN ? "fracture_open" : "fracture_closed"));
            }
            if (ps.splint) out.add(new Line("splint"));
        }
        if (ps.hasTourniquet()) {
            out.add(new Line(ps.tourniquet == BodyPartState.Tourniquet.ESMARCH ? "esmarch" : "tourniquet",
                    new int[]{(int) (ps.tourniquetSeconds / 60)}));
        }
        if (ps.part == BodyPart.HEAD && m.neckTourniquet != BodyPartState.Tourniquet.NONE)
            out.add(new Line("neck_tourniquet", new int[]{(int) (m.neckTourniquetSeconds / 60)}));
        if (ps.ischemia > 20 && lvl >= 1) out.add(new Line("ischemia"));
        // Вывих видно после пальпации (с ур. 4 — точно, ниже — «сустав деформирован»); без пальпации — только опытный замечает деформацию.
        if (ps.dislocated) {
            if (palp) {
                if (lvl >= 4) out.add(new Line("dislocation_" + joint(ps.part)));
                else if (lvl >= 1) out.add(new Line("joint_deformed"));
                else out.add(new Line("broken"));
            } else if (lvl >= 4) {
                out.add(new Line("joint_deformed"));
            }
        }
        // Мышцы: что именно — чем опытнее медик, тем точнее.
        if (ps.muscle > 0) {
            if (ps.muscle == 1) out.add(new Line(lvl >= 1 ? "muscle_sore" : "muscle_hurts"));
            else if (lvl >= (ps.muscle == 3 ? 5 : 3)) out.add(new Line(ps.muscle == 3 ? "muscle_tear" : "muscle_strain"));
            else out.add(new Line(lvl >= 1 ? "muscle_injured" : "muscle_hurts"));
        }
        // Отторжение пересаженного органа видно анализами и врачу опытному.
        if (lvl >= 6) for (Organ o : Organ.VALUES)
            if (o.part == ps.part && (m.organRejection & o.bit()) != 0) out.add(new Line("organ_rejection", new int[]{o.ordinal()}));
        if (ps.fixated && ps.hasFracture() && palp && lvl >= 1) out.add(new Line("fixated"));
        if (ps.occlusive) out.add(new Line("occlusive"));
        if (ps.localAnesthesiaSeconds > 0 && lvl >= 1) out.add(new Line("local_anesthesia"));
        if (lvl >= 2 && ps.internalBleed > 0) out.add(new Line("suspect_internal"));
        if (lvl >= 2 && ps.part == BodyPart.CHEST && m.pneumo != Pneumo.NONE) out.add(new Line("suspect_pneumothorax"));
        // С уровня 3 после пальпации — точно, сколько пуль и осколков (запрос 26.11).
        if (palp && lvl >= 3 && ps.hasForeignBodies()) {
            if (ps.bullets > 0) out.add(new Line("bullet_inside", new int[]{ps.bullets}));
            if (ps.fragments > 0) out.add(new Line("fragments_inside", new int[]{ps.fragments}));
        }
        // Шрамы и следы травм (П11): видно всем; опытный медик понимает, что было.
        int mark = Scars.mark(ps, s);
        if (mark > 0) {
            out.add(new Line(lvl >= 2 ? (mark == 3 ? "scars_heavy" : mark == 2 ? "scars_many" : "scars_few") : "scars"));
            if (lvl >= 4 && ps.fracturesHealed > 0) out.add(new Line("old_fracture", new int[]{ps.fracturesHealed}));
            if (lvl >= 4 && ps.dislocations > 0) out.add(new Line("old_dislocation", new int[]{ps.dislocations}));
        }
        return out;
    }

    /**
     * Новичок видит отверстия, а не тип раны (запрос 26.11): огнестрел — «одна рана» или «две раны», осколки —
     * «посечён осколками». Без пальпации выходное отверстие не видно.
     */
    static String noviceWound(Wound w) {
        return noviceWound(w, true);
    }

    static String noviceWound(Wound w, boolean palp) {
        if (w.type == WoundType.SHRAPNEL) return "wound_shrapnel";
        if (!palp || w.type != WoundType.GUNSHOT || w.entries <= 0) return "wound";
        int h = w.holes();
        return h <= 1 ? "wound_holes_1" : h == 2 ? "wound_holes_2" : "wound_holes_many";
    }

    /**
     * Навылет или слепое (запрос 26.11). Огнестрел: с уровня 1 — «прошла навылет» или «выходного нет, пуля, похоже,
     * внутри» (пулю достали — не пишется); осколки: с уровня 2 — «осколки, похоже, остались» или «поверхностно».
     * С уровня 3 точное число — строкой части ({@code bullet_inside}, {@code fragments_inside}).
     */
    static void channelLines(List<Line> out, BodyPartState ps, Wound w, int lvl) {
        if (w.entries <= 0 || lvl <= 0) return;
        if (w.type == WoundType.GUNSHOT) {
            if (w.exits > 0) out.add(new Line("shot_through"));
            if (w.exits < w.entries && ps.bullets > 0 && lvl < 3) out.add(new Line("shot_blind"));
        } else if (w.type == WoundType.SHRAPNEL && lvl == 2) {
            out.add(new Line(ps.fragments > 0 ? "fragments_likely" : "fragments_superficial"));
        }
    }

    /** Тяжесть словами 0–3: лёгкая, средняя, тяжёлая, критическая. */
    public static int severityWord(double severity) {
        if (severity < 15) return 0;
        if (severity < 35) return 1;
        if (severity < 60) return 2;
        return 3;
    }

    static List<Line> general(MedicalState m, int lvl, boolean self, MedicalSettings s) {
        List<Line> out = new ArrayList<>();
        if (Nutrition.poorAppetite(m, s) && lvl >= 1) out.add(new Line("poor_appetite"));
        // Питание: истощение видно.
        if (Nutrition.anyLow(m, s) && lvl >= 1) out.add(new Line(Nutrition.low(m, Nutrition.PROTEIN, s) ? "malnourished" : "undernourished"));
        // Алкоголь и ломка (п. 9).
        if (m.intoxication > 10) out.add(new Line(m.intoxication > 40 ? "drunk" : "smells_alcohol"));
        for (Substance x : Substance.VALUES) {
            if (!Substances.withdrawal(m, x, s)) continue;
            out.add(lvl >= 3 ? new Line("withdrawal", new int[]{x.ordinal()})
                    : new Line(s.withdrawalTremor[x.ordinal()] > 0 ? "withdrawal_signs" : "withdrawal_signs_mild"));
            break;
        }
        if (m.seizureSeconds > 0) out.add(new Line("seizure"));
        if (m.panicSeconds > 0) out.add(new Line("panicking"));
        // Последствия питания (RP Culinary): чем опытнее медик, тем точнее.
        double over = m.cond[NutritionConditions.OVERFILL];
        if (over > 0 && lvl >= 3) out.add(new Line(lvl >= 5 ? (over >= 0.6 ? "overfilled_vomit" : "overfilled") : "bloated"));
        double water = m.cond[NutritionConditions.OVERHYDRATION];
        if (water > 0 && lvl >= 5) out.add(new Line(water >= 0.5 && lvl >= 7 ? "brain_edema_risk" : "overhydrated"));
        if (m.cond[NutritionConditions.SCURVY] > 0 && lvl >= 4) out.add(new Line(lvl >= 7 ? "scurvy" : "gums_bleeding"));
        if (m.cond[NutritionConditions.KIDNEY] > 0 && lvl >= 6) out.add(new Line("kidney_stones"));
        if (m.hematuriaSeconds > 0 && lvl >= 4) out.add(new Line("hematuria"));
        if (m.cond[NutritionConditions.PROTEIN] > 0 && lvl >= 5) out.add(new Line("protein_exhausted"));
        // Приступ астмы: хрипы и одышка видно всем, что это астма — с уровня 3.
        if (m.asthmaAttackSeconds > 0) out.add(new Line(lvl >= 3 ? "asthma_attack" : "wheezing"));
        // Сахар (диабет): холодный пот при низком, запах ацетона при высоком.
        if (m.bloodSugar < s.sugarLow) out.add(new Line("cold_sweat"));
        if (m.bloodSugar > s.sugarHigh && lvl >= 3) out.add(new Line("acetone_breath"));
        // Сознание
        if (!self) {
            int cons = m.down == Down.CLINICAL ? 3 : m.down != Down.NONE ? 2 : m.consciousness < s.dazedConsciousness ? 1 : 0;
            out.add(new Line("consciousness", new int[]{cons}));
        }
        // Цвет кожи: бледность от кровопотери, синюшность от гипоксии.
        double loss = 1 - m.bloodFraction(s);
        int skin = 0;
        if (loss >= 0.15) skin = 1;
        if (loss >= 0.30) skin = 2;
        if (m.spo2 < 85 || m.pulseless()) skin = 3;
        if (!self) out.add(new Line("skin", new int[]{skin}));
        // Кровопотеря отдельной строкой, синюшность её не перекрывает; точность — по навыку (новичок видит только кожу).
        if (!self) {
            Line bl = bloodLossLine(m, lvl, s);
            if (bl != null) out.add(bl);
        }
        // Дыхание: есть/нет видно всем, частоту — на ощупь с уровня 3.
        boolean breathing = !m.respiratoryArrest && m.beating() && m.respRate > 0;
        if (!self) {
            if (!breathing) out.add(new Line("breathing_none"));
            else if (lvl >= 3) out.add(new Line("breathing_rate", new int[]{rateWord(m.respRate, 10, 22)}));
            else out.add(new Line("breathing_present"));
        }
        // Пульс на ощупь — с уровня 3.
        if (!self && lvl >= 3) {
            if (m.pulseless() || m.pressure < 50) out.add(new Line("pulse_none"));
            else out.add(new Line("pulse", new int[]{rateWord(m.heartRate, 55, 100), m.pressure < 85 ? 1 : 0}));
        }
        // Капельница видна всем; жар на ощупь — с уровня 4 (второй этап).
        if (m.intubated) out.add(new Line("intubated"));
        if (m.onOxygen) out.add(new Line("on_oxygen"));
        // Телосложение видно всем (полный, худой, мускулистый); цифры ИМТ — с уровня 4.
        String build = Body.buildWord(m);
        if (build != null) out.add(new Line(build));
        if (lvl >= 4 && !self) out.add(new Line("bmi", new int[]{(int) Math.round(Body.bmi(m)), (int) Math.round(m.bodyFat)}));
        if (!self && lvl >= 4 && m.effect(DrugEffect.ANESTHESIA) > 0) out.add(new Line("anesthesia"));
        // Болезни (docs/18): врач видит начавшиеся; инкубация скрыта. Строка на болезнь — ключ disease_<id>.
        // Болезни (docs/18): диагноз в осмотре не пишется (27.11) — видны только признаки и жалобы, диагноз — по анализу
        // крови (LabService.bloodDiseases).
        if (m.bloodDripRemaining > 0) out.add(new Line("drip_blood"));
        if (m.salineDripRemaining > 0) out.add(new Line("drip_saline"));
        if (m.catheterPart >= 0) out.add(new Line(BodyPart.byOrdinal(m.catheterPart).side == BodyPart.Side.LEFT ? "catheter_left" : "catheter_right"));
        if (!self && lvl >= 4) {
            if (m.bodyTemp >= 37.8) out.add(new Line("feels_hot"));
            else if (m.bodyTemp <= 35.5) out.add(new Line("feels_cold"));
            // Органы (третий этап): желтуха, отёки, напряжённый живот.
            if (m.organ(Organ.LIVER) >= 80) out.add(new Line("jaundice"));
            if (m.organ(Organ.HEART) >= 80 || m.organ(Organ.KIDNEYS) >= 80) out.add(new Line("edema"));
            if (m.organ(Organ.INTESTINES) >= 30) out.add(new Line("abdomen_tense"));
        }
        // Жалобы — только от того, кто в сознании (и свои ощущения).
        if (m.down == Down.NONE) {
            for (String k : complaints(m, s)) out.add(new Line("complaint_" + k));
        }
        if (lvl >= 2 && !self && m.down == Down.KNOCKDOWN && Physiology.lifeThreat(m, s)) out.add(new Line("dying"));
        if (!self && m.down != Down.NONE) forensicLines(out, m, lvl, s);
        return out;
    }

    /** Судмед-сводка для лежачего / клинической смерти / заглушки: давность, вероятная причина, главная травма. */
    static void forensicLines(List<Line> out, MedicalState m, int lvl, MedicalSettings s) {
        out.add(new Line("forensic_title"));
        if (m.downSeconds < 60) out.add(new Line("forensic_down_moments"));
        else if (m.downSeconds < 300) out.add(new Line("forensic_down_recent"));
        else out.add(new Line("forensic_down_long"));
        double loss = 1 - m.bloodFraction(s);
        String cause = null;
        if (m.pulseless()) cause = "cardiac";
        else if (loss >= 0.35) cause = "blood";
        else if (lvl >= 2) {
            if (m.pneumo == Pneumo.TENSION) cause = "pneumo";
            else if (m.respiratoryArrest || m.spo2 < 75) cause = "asphyxia";
            else if (m.concussion >= 60 || m.concussionKoSeconds > 0) cause = "head";
            else if (m.morphineOverdoseSeconds > 0 || m.opioidSeconds > 0 && m.spo2 < 88 || m.cyanideSeconds > 0 || m.doomSeconds > 0) cause = "overdose";
            else if (m.sepsis >= 50) cause = "sepsis";
            else if (m.painShock || m.pain >= 80) cause = "pain";
            else if (m.down == Down.FAINT) cause = "faint";
        }
        if (cause != null) out.add(new Line("forensic_cause_" + cause));
        if (lvl >= 1) {
            BodyPart worst = null;
            double worstScore = 0;
            for (BodyPartState ps : m.parts) {
                if (ps.missing && Limbs.stump(m, ps.part) != ps.part) continue;
                double score = 0;
                if (ps.missing && !Limbs.stumpHealed(ps)) score = 100;
                else if (!ps.missing) {
                    double dmg = 100 - ps.integrity();
                    if (dmg >= 50 || ps.internalBleed > 0) score = dmg + ps.internalBleed;
                }
                if (score > worstScore) {
                    worstScore = score;
                    worst = ps.part;
                }
            }
            if (worst != null) out.add(new Line("forensic_main_injury", new int[]{worst.ordinal()}));
        }
        double bleed = 0;
        for (BodyPartState ps : m.parts) bleed += Physiology.partExternalBleed(m, ps, s);
        if (bleed > 1) out.add(new Line("forensic_still_bleeding"));
    }

    /** Диетолог при осмотре: по каждому нутриенту — мало, маловато, многовато, много; всё в норме — одной строкой. */
    public static List<Line> dietitian(MedicalState m, MedicalSettings s) {
        List<Line> out = new ArrayList<>();
        if (!s.nutritionEnabled || !m.nutritionKnown) return out;
        String[] ids = {"protein", "fat", "carbs", "vitamins"};
        String[] zones = {"low", "edge_low", "ok", "edge_high", "high"};
        for (int i = 0; i < Nutrition.COUNT; i++) {
            double v = m.nutrients[i];
            int z = v < s.nutrientLow ? 0 : v < s.balancedMin ? 1 : v <= s.balancedMax ? 2 : v <= s.nutrientHigh ? 3 : 4;
            if (z != 2) out.add(new Line("diet_" + ids[i] + "_" + zones[z]));
        }
        if (out.isEmpty()) out.add(new Line("diet_ok"));
        return out;
    }

    /**
     * Кровопотеря по уровню медицины (docs/17, раздел 10): со {@code bloodLossWordLevel} — степень словами,
     * с {@code bloodLossApproxLevel} — «около литра», с {@code bloodLossNumberLevel} — число до 500 мл,
     * с {@code bloodLossExactLevel} — до 100 мл и доля объёма. Ниже — ничего (только кожа).
     */
    static Line bloodLossLine(MedicalState m, int lvl, MedicalSettings s) {
        double normal = m.normalBlood(s);
        double lostMl = Math.max(0, normal - m.bloodVolume);
        double loss = lostMl / Math.max(1, normal);
        if (lvl >= s.bloodLossExactLevel) {
            if (lostMl < 100) return null;
            int ml = (int) (Math.round(lostMl / 100.0) * 100);
            int pct = (int) Math.round(loss * 100);
            return new Line("blood_loss_exact", new int[]{ml, pct});
        }
        if (lvl >= s.bloodLossNumberLevel) {
            if (lostMl < 250) return null;
            int ml = (int) (Math.max(1, Math.round(lostMl / 500.0)) * 500);
            return new Line("blood_loss_number", new int[]{ml});
        }
        if (lvl >= s.bloodLossApproxLevel) {
            if (lostMl < 300) return null;
            return new Line("blood_loss_approx_" + (lostMl < 750 ? 0 : lostMl < 1500 ? 1 : lostMl < 2500 ? 2 : 3));
        }
        if (lvl >= s.bloodLossWordLevel) {
            if (loss < 0.10) return null;
            return new Line("blood_loss_" + (loss < 0.20 ? 1 : loss < 0.35 ? 2 : 3));
        }
        return null;
    }

    /** 0 — редкий, 1 — норма, 2 — частый. */
    static int rateWord(double v, double low, double high) {
        return v < low ? 0 : v > high ? 2 : 1;
    }

    /** Жалобы и ощущения (п. 7.2 ТЗ). Ключи: {@code rpmedicine.exam.complaint_<k>}. */
    public static List<String> complaints(MedicalState m, MedicalSettings s) {
        List<String> c = new ArrayList<>();
        double loss = 1 - m.bloodFraction(s);
        if (m.pressure < 95 || loss >= 0.2 || m.concussion > 40 || m.dizzySeconds > 0) c.add("dizzy");
        if (m.spo2 < 92 || m.pneumo != Pneumo.NONE || m.respRate > 24) c.add("hard_to_breathe");
        if (loss >= 0.15) c.add("cold_fingers");
        for (BodyPart.Side side : BodyPart.SIDES) {
            boolean numb = Limbs.armBroken(m, side) || Limbs.zoneIntegrity(m, BodyPart.arm(side).get(0).zone) < s.limbIntegrityThreshold;
            for (BodyPart p : BodyPart.arm(side)) numb |= m.part(p).ischemia > 20;
            if (numb) c.add(side == BodyPart.Side.RIGHT ? "right_arm_numb" : "left_arm_numb");
        }
        BodyPart worst = null;
        double worstPain = 0;
        for (BodyPartState ps : m.parts) {
            double p = Physiology.partPain(m, ps, s);
            if (p > worstPain) {
                worstPain = p;
                worst = ps.part;
            }
        }
        if (worst != null && m.pain >= 15) c.add("pain_" + worst.id);
        if (m.concussion > 30 || m.part(BodyPart.ABDOMEN).internalBleed > 0 || m.nauseaSeconds > 0) c.add("nausea");
        if (m.concussion > 20) c.add("ringing");
        if (m.heartRate > 115 || m.panicSeconds > 0) c.add("heart_pounding");
        if (m.panicSeconds > 0) c.add("panic");
        if (m.cond[NutritionConditions.OVERFILL] >= 0.6) c.add("belly_pain");
        else if (m.cond[NutritionConditions.OVERFILL] > 0) c.add("belly_heavy");
        if (m.cond[NutritionConditions.OVERHYDRATION] > 0 || m.headacheSeconds > 0) c.add("headache");
        // Старые раны ноют (П11): перелом — отдельной строкой.
        if (m.acheSeconds > 0 && Scars.anyMarked(m, s)) {
            boolean fracture = false;
            for (BodyPartState ps : m.parts) if (Scars.level(ps, s) > 0 && ps.fracturesHealed > 0) fracture = true;
            c.add(fracture ? "old_fracture_aches" : "old_wounds_ache");
        }
        if (m.cond[NutritionConditions.SCURVY] > 0) c.add("gums");
        if (m.cond[NutritionConditions.KIDNEY] > 0 && !c.contains("side_pain")) c.add("side_pain");
        if (m.postClinicalSeconds > 0 || loss >= 0.3 || m.sepsis >= 30) c.add("weak");
        if (m.bodyTemp >= 37.8) c.add("fever");
        if (m.transfusionReactionSeconds > 0) c.add("back_pain");
        // Голод, жажда, среда (второй этап, п. 12). Своя жажда — только без LSO, у LSO своя полоска.
        if (m.thirst < s.dehydrationThreshold * 100 + 10) c.add("thirsty");
        if (m.bodyTemp < 35.5) c.add("freezing");
        if (m.deafSeconds > 0) c.add("deaf");
        // Органы (третий этап).
        if (m.organ(Organ.LUNGS) >= 50 || m.organ(Organ.HEART) >= 50) c.add("cough");
        if (m.organ(Organ.LIVER) >= 50) c.add("side_pain");
        if (m.organ(Organ.KIDNEYS) >= 50 && !c.contains("nausea")) c.add("nausea");
        return c;
    }
}
