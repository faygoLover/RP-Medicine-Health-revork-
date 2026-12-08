package faygolover.rpmedicine.capability;

import faygolover.rpmedicine.core.Limbs;
import faygolover.rpmedicine.core.BloodType;
import faygolover.rpmedicine.core.BodyPart;
import faygolover.rpmedicine.core.DrugEffect;
import faygolover.rpmedicine.core.BodyPartState;
import faygolover.rpmedicine.core.Dressing;
import faygolover.rpmedicine.core.MedicalSettings;
import faygolover.rpmedicine.core.MedicalState;
import faygolover.rpmedicine.core.Wound;
import faygolover.rpmedicine.core.WoundType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import faygolover.rpcore.api.RpCoreAPI;
import faygolover.rpmedicine.core.DrugLevels;
import faygolover.rpmedicine.core.Stims;
import faygolover.rpmedicine.core.Metabolism;
import faygolover.rpmedicine.core.NutritionConditions;
import faygolover.rpmedicine.core.Organ;
import faygolover.rpmedicine.core.Substance;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.nbt.FloatTag;

/** Компактное сохранение {@link MedicalState} в NBT: здоровые части и нулевые таймеры не пишутся. */
public final class MedicalNbt {
    private MedicalNbt() {}

    /** 3 — пятнадцать частей тела (до неё рука и нога были цельными, см. {@code Limbs.splitOldLimbs}). */
    private static final int VERSION = 3;

    public static CompoundTag write(MedicalState m) {
        CompoundTag t = new CompoundTag();
        t.putInt("v", VERSION);
        t.putFloat("weight", (float) m.weightKg);
        t.putFloat("fat", (float) m.bodyFat);
        t.putFloat("height", (float) m.heightCm);
        if (Math.abs(m.toughness - 1) > 1e-6) t.putFloat("tough", (float) m.toughness);
        t.putFloat("blood", (float) m.bloodVolume);
        putIf(t, "saline", m.saline);
        if (m.stanchedUntil > 0) t.putLong("stanched", m.stanchedUntil);
        putIf(t, "dripLeft", m.salineDripRemaining);
        putIf(t, "dripRate", m.salineDripRate);
        if (m.heart != MedicalState.Heart.NORMAL) t.putByte("heart", (byte) m.heart.ordinal());
        putIf(t, "fibSec", m.fibrillationSeconds);
        t.putFloat("bp", (float) m.pressure);
        t.putFloat("hr", (float) m.heartRate);
        t.putFloat("rr", (float) m.respRate);
        t.putFloat("spo2", (float) m.spo2);
        if (m.respiratoryArrest) t.putBoolean("apnea", true);
        if (m.airway) t.putBoolean("airway", true);
        if (m.intubated) t.putBoolean("intub", true);
        if (m.restrained) t.putBoolean("restr", true);
        putIf(t, "adrenaline", m.adrenalineSeconds);
        putIf(t, "adrenalineInj", m.adrenalineInjectionSeconds);
        putIf(t, "painkiller", m.painkillerSeconds);
        putIf(t, "painkillerDelay", m.painkillerDelay);
        putIf(t, "morphine", m.morphineSeconds);
        putIf(t, "morphineDelay", m.morphineDelay);
        putIf(t, "morphineOd", m.morphineOverdoseSeconds);
        putIf(t, "txa", m.txaSeconds);
        putIf(t, "stab", m.stabilizedSeconds);
        if (m.stabilizationUsed) t.putBoolean("stabUsed", true);
        putIf(t, "shock", m.shockAccum);
        putIf(t, "shockLimit", m.shockLimit);
        if (m.painShock) t.putBoolean("painShock", true);
        if (m.amputeeDone) t.putBoolean("amputeeDone", true);
        if (!m.amputeePart.isEmpty()) t.putString("amputeePart", m.amputeePart);
        CompoundTag cond = new CompoundTag();
        for (int i = 0; i < NutritionConditions.COUNT; i++)
            if (m.cond[i] > 0) cond.putDouble(NutritionConditions.NAMES[i], m.cond[i]);
        if (!cond.isEmpty()) t.put("cond", cond);
        if (m.hematuriaSeconds > 0) t.putDouble("hematuria", m.hematuriaSeconds);
        putIf(t, "pain", m.pain);
        putIf(t, "rawPain", m.rawPain);
        t.putFloat("cons", (float) m.consciousness);
        t.putFloat("brain", (float) m.brain);
        putIf(t, "concussion", m.concussion);
        putIf(t, "concussionKo", m.concussionKoSeconds);
        putIf(t, "concRecent", m.concussionRecent);
        putIf(t, "ache", m.acheSeconds);
        putIf(t, "sprintLoad", m.sprintLoad);
        if (m.scarredApplied) t.putBoolean("scarredStart", true);
        putIf(t, "postClinical", m.postClinicalSeconds);
        if (m.pneumo != MedicalState.Pneumo.NONE) t.putByte("pneumo", (byte) m.pneumo.ordinal());
        putIf(t, "pneumoTimer", m.pneumoTimer);
        putIf(t, "tension", m.tensionProgress);
        if (m.down != MedicalState.Down.NONE) t.putByte("down", (byte) m.down.ordinal());
        if (m.wakeSeconds >= 0) t.putFloat("wake", (float) m.wakeSeconds);
        if (m.knockdownNoTimer) t.putBoolean("noTimer", true);
        putIf(t, "downSec", m.downSeconds);
        putIf(t, "healBoost", m.healBoostSeconds);
        // Второй этап
        putIf(t, "sepsis", m.sepsis);
        if (Math.abs(m.bodyTemp - MedicalSettings.get().normalBodyTemp) > 0.001) t.putFloat("temp", (float) m.bodyTemp);
        putIf(t, "spoiled", m.spoiledBloodSeconds);
        if (m.bloodType != null) t.putByte("bloodType", (byte) m.bloodType.ordinal());
        if (m.bloodDripRemaining > 0) {
            t.putFloat("bDrip", (float) m.bloodDripRemaining);
            t.putFloat("bDripRate", (float) m.bloodDripRate);
            if (m.bloodDripType != null) t.putByte("bDripType", (byte) m.bloodDripType.ordinal());
            if (m.bloodDripSpoiled) t.putBoolean("bDripSpoiled", true);
        }
        if (m.catheterPart >= 0) t.putByte("cath", (byte) m.catheterPart);
        putIf(t, "reaction", m.transfusionReactionSeconds);
        putIf(t, "opioid", m.opioidSeconds);
        putIf(t, "pFoodH", m.pendingFoodHours);
        writeOrgans(m, t);
        writeSubstancesAndDrugs(m, t);
        writeDiseases(m, t);

        writeParts(m, t);
        return t;
    }

    public static void read(MedicalState m, CompoundTag t, MedicalSettings s) {
        m.reset(s);
        // Следы травм лечение не снимает, поэтому reset их не трогает: при чтении — с чистого листа (П11).
        for (BodyPartState ps : m.parts) ps.clearHistory();
        m.scarredApplied = false;
        if (t.isEmpty()) return;
        if (t.contains("weight")) m.weightKg = t.getFloat("weight");
        if (t.contains("fat")) m.bodyFat = t.getFloat("fat");
        if (t.contains("height")) m.heightCm = t.getFloat("height");
        m.toughness = t.contains("tough") ? t.getFloat("tough") : 1;
        if (m.weightKg <= 0) m.weightKg = s.defaultWeightKg;
        if (m.heightCm <= 0) m.heightCm = s.defaultHeightCm;
        m.bloodVolume = t.contains("blood") ? t.getFloat("blood") : m.normalBlood(s);
        m.saline = t.getFloat("saline");
        m.stanchedUntil = t.getLong("stanched");
        m.salineDripRemaining = t.getFloat("dripLeft");
        m.salineDripRate = t.getFloat("dripRate");
        m.heart = MedicalState.Heart.byOrdinal(t.getByte("heart"));
        m.fibrillationSeconds = t.getFloat("fibSec");
        if (t.contains("bp")) m.pressure = t.getFloat("bp");
        if (t.contains("hr")) m.heartRate = t.getFloat("hr");
        if (t.contains("rr")) m.respRate = t.getFloat("rr");
        if (t.contains("spo2")) m.spo2 = t.getFloat("spo2");
        m.respiratoryArrest = t.getBoolean("apnea");
        m.airway = t.getBoolean("airway");
        m.intubated = t.getBoolean("intub");
        m.restrained = t.getBoolean("restr");
        m.adrenalineSeconds = t.getFloat("adrenaline");
        m.adrenalineInjectionSeconds = t.getFloat("adrenalineInj");
        m.painkillerSeconds = t.getFloat("painkiller");
        m.painkillerDelay = t.getFloat("painkillerDelay");
        m.morphineSeconds = t.getFloat("morphine");
        m.morphineDelay = t.getFloat("morphineDelay");
        m.morphineOverdoseSeconds = t.getFloat("morphineOd");
        m.txaSeconds = t.getFloat("txa");
        m.stabilizedSeconds = t.getFloat("stab");
        m.stabilizationUsed = t.getBoolean("stabUsed");
        m.shockAccum = t.getFloat("shock");
        m.shockLimit = t.getFloat("shockLimit");
        m.painShock = t.getBoolean("painShock");
        m.amputeeDone = t.getBoolean("amputeeDone");
        m.amputeePart = t.getString("amputeePart");
        CompoundTag cond = t.getCompound("cond");
        for (int i = 0; i < NutritionConditions.COUNT; i++)
            m.cond[i] = cond.getDouble(NutritionConditions.NAMES[i]);
        m.hematuriaSeconds = t.getDouble("hematuria");
        m.pain = t.getFloat("pain");
        m.rawPain = t.getFloat("rawPain");
        if (t.contains("cons")) m.consciousness = t.getFloat("cons");
        if (t.contains("brain")) m.brain = t.getFloat("brain");
        m.concussion = t.getFloat("concussion");
        m.concussionKoSeconds = t.getFloat("concussionKo");
        m.concussionRecent = t.getFloat("concRecent");
        m.acheSeconds = t.getFloat("ache");
        m.sprintLoad = t.getFloat("sprintLoad");
        m.scarredApplied = t.getBoolean("scarredStart");
        m.postClinicalSeconds = t.getFloat("postClinical");
        m.pneumo = MedicalState.Pneumo.byOrdinal(t.getByte("pneumo"));
        m.pneumoTimer = t.getFloat("pneumoTimer");
        m.tensionProgress = t.getFloat("tension");
        m.down = MedicalState.Down.byOrdinal(t.getByte("down"));
        m.wakeSeconds = t.contains("wake") ? t.getFloat("wake") : -1;
        m.knockdownNoTimer = t.getBoolean("noTimer");
        m.downSeconds = t.getFloat("downSec");
        m.healBoostSeconds = t.getFloat("healBoost");
        m.sepsis = t.getFloat("sepsis");
        if (t.contains("temp")) m.bodyTemp = t.getFloat("temp");
        m.spoiledBloodSeconds = t.getFloat("spoiled");
        m.bloodType = t.contains("bloodType") ? BloodType.byOrdinal(t.getByte("bloodType")) : null;
        m.bloodDripRemaining = t.getFloat("bDrip");
        m.bloodDripRate = t.getFloat("bDripRate");
        m.bloodDripType = t.contains("bDripType") ? BloodType.byOrdinal(t.getByte("bDripType")) : null;
        m.bloodDripSpoiled = t.getBoolean("bDripSpoiled");
        m.catheterPart = t.contains("cath") ? t.getByte("cath") : -1;
        m.transfusionReactionSeconds = t.getFloat("reaction");
        m.opioidSeconds = t.getFloat("opioid");
        // Вода и нутриенты с 0.3.0 живут в RP Culinary — здесь только копия, не сохраняется.
        m.pendingFoodHours = t.getFloat("pFoodH");
        readOrgans(m, t);
        readSubstancesAndDrugs(m, t, s);
        readDiseases(m, t);

        readParts(m, t, s);
    }

    /** Болезни: список записей {@code id, delay, level, target, ramp, el}; пустой список не пишется. */
    private static void writeDiseases(MedicalState m, CompoundTag t) {
        if (m.diseases.isEmpty()) return;
        ListTag l = new ListTag();
        for (var c : m.diseases.values()) {
            CompoundTag ct = new CompoundTag();
            ct.putString("id", c.id);
            putIf(ct, "delay", c.delaySeconds);
            ct.putFloat("level", (float) c.level);
            ct.putFloat("target", (float) c.target);
            putIf(ct, "ramp", c.rampSeconds);
            putIf(ct, "el", c.elapsedSeconds);
            l.add(ct);
        }
        t.put("diseases", l);
    }

    private static void readDiseases(MedicalState m, CompoundTag t) {
        ListTag l = t.getList("diseases", Tag.TAG_COMPOUND);
        for (int i = 0; i < l.size(); i++) {
            CompoundTag ct = l.getCompound(i);
            String id = ct.getString("id");
            // Неизвестный id (болезнь убрали из реестра) молча пропускаем.
            if (id.isEmpty() || faygolover.rpmedicine.core.Diseases.find(id) == null) continue;
            var c = new faygolover.rpmedicine.core.Diseases.Case(id, ct.getFloat("delay"), ct.getFloat("level"));
            c.target = ct.contains("target") ? ct.getFloat("target") : c.level;
            c.rampSeconds = ct.getFloat("ramp");
            c.elapsedSeconds = ct.getFloat("el");
            m.diseases.put(id, c);
        }
    }

    /** Органы: пишутся, только если что-то повреждено, изъято или сахар не в норме. */
    private static void writeOrgans(MedicalState m, CompoundTag t) {
        // Органы (третий этап): только если что-то повреждено или изъято.
        boolean anyOrgan = m.organsMissing != 0 || m.organRejection != 0 || Math.abs(m.bloodSugar - Metabolism.NORMAL_SUGAR) > 0.01;
        for (double v : m.organs) anyOrgan |= v > 0;
        if (anyOrgan) {
            ListTag ol = new ListTag();
            for (double v : m.organs) ol.add(FloatTag.valueOf((float) v));
            t.put("organs", ol);
        }
        if (m.organsMissing != 0) t.putByte("orgMiss", (byte) m.organsMissing);
        if (m.organRejection != 0) t.putByte("orgRej", (byte) m.organRejection);
    }

    /** Вещества (толерантность, зависимость, опьянение) и лекарства в крови (дозы, уровни, действующие эффекты). */
    private static void writeSubstancesAndDrugs(MedicalState m, CompoundTag t) {
        boolean anySub = m.dependence != 0 || m.intoxication > 0 || m.stimulantSeconds > 0 || m.substancePerk != 0 || m.substanceTrace != 0;
        for (double v : m.tolerance) if (v > 0) anySub = true;
        if (anySub) {
            CompoundTag sub = new CompoundTag();
            for (var x : Substance.VALUES) {
                putIf(sub, "tol_" + x.id, m.tolerance[x.ordinal()]);
                putIf(sub, "rp_since_" + x.id, m.sinceDose[x.ordinal()]);
            }
            if (m.dependence != 0) sub.putInt("dep", m.dependence);
            if (m.substancePerk != 0) sub.putInt("perk", m.substancePerk);
            if (m.substanceTrace != 0) sub.putInt("trace", m.substanceTrace);
            putIf(sub, "intox", m.intoxication);
            putIf(sub, "stim", m.stimulantSeconds);
            putIf(sub, "seiz", m.seizureSeconds);
            t.put("subst", sub);
        }
        if (Math.abs(m.bloodSugar - Metabolism.NORMAL_SUGAR) > 0.01) t.putFloat("sugar", (float) m.bloodSugar);
        if (m.cyanideSeconds >= 0) t.putFloat("cyanide", (float) m.cyanideSeconds);
        if (m.doomSeconds >= 0) t.putFloat("doom", (float) m.doomSeconds);
        putIf(t, "doomAt", m.doomOnset);
        if (!m.stims.isEmpty()) {
            ListTag st = new ListTag();
            for (var a : m.stims.values()) {
                CompoundTag at = new CompoundTag();
                at.putString("id", a.id);
                at.putFloat("t", (float) a.t);
                at.putFloat("b", (float) a.base);
                putIf(at, "x", a.extra);
                at.putFloat("k", (float) a.scale);
                putIf(at, "c", a.comedown);
                putIf(at, "h", a.heartLoad);
                if (a.over > 0) {
                    at.putByte("o", (byte) Math.min(127, a.over));
                    at.putFloat("ot", (float) a.overT);
                }
                if (a.good != 0) at.putInt("g", a.good);
                if (a.bad != 0) at.putInt("bd", a.bad);
                st.add(at);
            }
            t.put("stims", st);
        }
        if (m.neckTourniquet != BodyPartState.Tourniquet.NONE) {
            t.putByte("neckTq", (byte) m.neckTourniquet.ordinal());
            t.putFloat("neckTqSec", (float) m.neckTourniquetSeconds);
        }
        if (!m.doses.isEmpty()) {
            CompoundTag doses = new CompoundTag();
            for (var e : m.doses.entrySet()) {
                ListTag l = new ListTag();
                for (double v : e.getValue()) l.add(FloatTag.valueOf((float) v));
                doses.put(e.getKey(), l);
            }
            t.put("doses", doses);
        }
        if (!m.effects.isEmpty()) {
            ListTag effects = new ListTag();
            for (var e : m.effects.entrySet()) {
                CompoundTag et = new CompoundTag();
                et.putByte("e", (byte) e.getKey().ordinal());
                et.putFloat("s", (float) e.getValue().strength);
                putIf(et, "d", e.getValue().delay);
                et.putFloat("t", (float) e.getValue().seconds);
                effects.add(et);
            }
            t.put("effects", effects);
        }

        if (!m.drugLevels.isEmpty()) {
            ListTag lv = new ListTag();
            for (var l : m.drugLevels.values()) {
                CompoundTag lt = new CompoundTag();
                lt.putString("id", l.id);
                lt.putFloat("p", (float) l.plasma);
                putIf(lt, "d", l.depot);
                putIf(lt, "a", l.absorbSeconds);
                if (l.overdosed) lt.putBoolean("o", true);
                lv.add(lt);
            }
            t.put("levels", lv);
        }
    }

    /** Части тела: пишутся только нездоровые и те, у которых есть след травм. */
    private static void writeParts(MedicalState m, CompoundTag t) {
        ListTag parts = new ListTag();
        for (BodyPartState ps : m.parts) {
            if (ps.isHealthy() && !ps.hasHistory()) continue;
            CompoundTag p = new CompoundTag();
            p.putByte("p", (byte) ps.part.ordinal());
            ListTag ws = new ListTag();
            for (Wound w : ps.wounds) {
                CompoundTag wt = new CompoundTag();
                wt.putByte("t", (byte) w.type.ordinal());
                wt.putFloat("s", (float) w.severity);
                wt.putFloat("peak", (float) w.peakSeverity);
                if (w.dressing != Dressing.NONE) {
                    wt.putByte("d", (byte) w.dressing.ordinal());
                    wt.putFloat("dq", (float) w.dressingQuality);
                    wt.putFloat("da", (float) w.dressingAge);
                }
                putIf(wt, "clot", w.clot);
                if (w.bandageBoost) wt.putBoolean("boost", true);
                if (w.infectionStage != Wound.Infection.NEW) wt.putByte("inf", (byte) w.infectionStage.ordinal());
                putIf(wt, "infT", w.infectionTimer);
                putIf(wt, "infV", w.infection);
                putIf(wt, "imm", w.immuneProgress);
                if (w.infectionRisk != 1.0) wt.putFloat("risk", (float) w.infectionRisk);
                if (w.sutured) wt.putFloat("sut", (float) w.sutureQuality);
                if (w.surgical) wt.putBoolean("surg", true);
                if (w.wasInfected) wt.putBoolean("wasInf", true);
                if (w.cooled) wt.putBoolean("cool", true);
                if (w.entries > 0) wt.putByte("in", (byte) Math.min(127, w.entries));
                if (w.exits > 0) wt.putByte("out", (byte) Math.min(127, w.exits));
                ws.add(wt);
            }
            if (!ws.isEmpty()) p.put("w", ws);
            if (ps.fracture != BodyPartState.Fracture.NONE) p.putByte("fr", (byte) ps.fracture.ordinal());
            if (ps.splint) {
                p.putBoolean("splint", true);
                p.putFloat("splintQ", (float) ps.splintQuality);
            }
            putIf(p, "frHeal", ps.fractureHeal);
            if (ps.bullets > 0) p.putByte("bullets", (byte) Math.min(127, ps.bullets));
            if (ps.fragments > 0) p.putByte("frags", (byte) Math.min(127, ps.fragments));
            putIf(p, "fbSec", ps.foreignBodySeconds);
            if (ps.arterial) p.putBoolean("art", true);
            putIf(p, "internal", ps.internalBleed);
            if (ps.tourniquet != BodyPartState.Tourniquet.NONE) {
                p.putByte("tq", (byte) ps.tourniquet.ordinal());
                p.putFloat("tqSec", (float) ps.tourniquetSeconds);
            }
            putIf(p, "isch", ps.ischemia);
            if (ps.occlusive) p.putBoolean("occl", true);
            if (ps.dislocated) p.putBoolean("disl", true);
            if (ps.muscle > 0) {
                p.putInt("mus", ps.muscle);
                p.putDouble("musT", ps.muscleSeconds);
                if (ps.muscleWarmed) p.putBoolean("musW", true);
            }
            if (ps.localAnesthesiaSeconds > 0) p.putFloat("local", (float) ps.localAnesthesiaSeconds);
            if (ps.surgery != BodyPartState.SurgeryStage.NONE) {
                p.putByte("surg", (byte) ps.surgery.ordinal());
                p.putFloat("surgSec", (float) ps.surgeryOpenSeconds);
                p.putFloat("surgChk", (float) ps.surgeryCheckSeconds);
                p.putFloat("surgDirt", (float) ps.surgeryContamination);
                if (ps.skullClosed) p.putBoolean("skullShut", true);
            }
            if (ps.fixated) p.putBoolean("fix", true);
            putIf(p, "necro", ps.necrosis);
            if (ps.missing) p.putBoolean("miss", true);
            if (ps.prosthesis != BodyPartState.Prosthesis.NONE) {
                p.putByte("prost", (byte) ps.prosthesis.ordinal());
                p.putFloat("prostDur", (float) ps.prosthesisDurability);
                if (ps.prosthesisCovered) p.putBoolean("prostCov", true);
                if (ps.prosthesisSleeve) p.putBoolean("prostSlv", true);
            }
            // Следы травм (П11).
            putIf(p, "trauma", ps.trauma);
            if (ps.scars > 0) p.putInt("scars", ps.scars);
            if (ps.fracturesHealed > 0) p.putInt("frHealed", ps.fracturesHealed);
            if (ps.dislocations > 0) p.putInt("dislN", ps.dislocations);
            parts.add(p);
        }
        if (!parts.isEmpty()) t.put("parts", parts);
    }

    /** Органы. */
    private static void readOrgans(MedicalState m, CompoundTag t) {
        Arrays.fill(m.organs, 0);
        ListTag ol = t.getList("organs", Tag.TAG_FLOAT);
        for (int i = 0; i < Math.min(ol.size(), Organ.COUNT); i++) m.organs[i] = ol.getFloat(i);
        m.organsMissing = t.getByte("orgMiss") & 0xFF;
        m.organRejection = t.getByte("orgRej") & 0xFF;
    }

    /** Вещества и лекарства в крови; старый формат времени с последней дозы переводится в RP-время. */
    private static void readSubstancesAndDrugs(MedicalState m, CompoundTag t, MedicalSettings s) {
        if (t.contains("subst")) {
            var sub = t.getCompound("subst");
            for (var x : Substance.VALUES) {
                m.tolerance[x.ordinal()] = sub.getFloat("tol_" + x.id);
                // До 0.10.0 — реальные секунды в сети: в RP при 3-часовых сутках (×8).
                m.sinceDose[x.ordinal()] = sub.contains("rp_since_" + x.id) ? sub.getFloat("rp_since_" + x.id) : sub.getFloat("since_" + x.id) * RpCoreAPI.rpPerReal();
            }
            m.dependence = sub.getInt("dep");
            m.substancePerk = sub.getInt("perk");
            m.substanceTrace = sub.getInt("trace");
            m.intoxication = sub.getFloat("intox");
            m.stimulantSeconds = sub.getFloat("stim");
            m.seizureSeconds = sub.getFloat("seiz");
        }
        if (t.contains("sugar")) m.bloodSugar = t.getFloat("sugar");
        m.cyanideSeconds = t.contains("cyanide") ? t.getFloat("cyanide") : -1;
        m.doomSeconds = t.contains("doom") ? t.getFloat("doom") : -1;
        m.doomOnset = t.getFloat("doomAt");
        m.stims.clear();
        ListTag st = t.getList("stims", Tag.TAG_COMPOUND);
        for (int i = 0; i < st.size(); i++) {
            CompoundTag at = st.getCompound(i);
            var a = new Stims.Active(at.getString("id"));
            a.t = at.getFloat("t");
            a.base = at.getFloat("b");
            a.extra = at.getFloat("x");
            a.scale = at.contains("k") ? at.getFloat("k") : 1;
            a.comedown = at.getFloat("c");
            a.heartLoad = at.getFloat("h");
            a.over = at.getByte("o");
            a.overT = at.contains("ot") ? at.getFloat("ot") : -1;
            a.good = at.getInt("g");
            a.bad = at.getInt("bd");
            m.stims.put(a.id, a);
        }
        m.neckTourniquet = BodyPartState.Tourniquet.byOrdinal(t.getByte("neckTq"));
        m.neckTourniquetSeconds = t.getFloat("neckTqSec");
        CompoundTag doses = t.getCompound("doses");
        for (String k : doses.getAllKeys()) {
            ListTag l = doses.getList(k, Tag.TAG_FLOAT);
            List<Double> list = new ArrayList<>();
            for (int i = 0; i < l.size(); i++) list.add((double) l.getFloat(i));
            if (!list.isEmpty()) m.doses.put(k, list);
        }
        ListTag lv = t.getList("levels", Tag.TAG_COMPOUND);
        for (int i = 0; i < lv.size(); i++) {
            CompoundTag lt = lv.getCompound(i);
            var l = new DrugLevels.Level(lt.getString("id"));
            l.plasma = lt.getFloat("p");
            l.depot = lt.getFloat("d");
            l.absorbSeconds = lt.getFloat("a");
            l.overdosed = lt.getBoolean("o");
            m.drugLevels.put(l.id, l);
        }
        ListTag effects = t.getList("effects", Tag.TAG_COMPOUND);
        for (int i = 0; i < effects.size(); i++) {
            CompoundTag et = effects.getCompound(i);
            m.effects.put(DrugEffect.byOrdinal(et.getByte("e")), new DrugEffect.Active(et.getFloat("s"), et.getFloat("d"), et.getFloat("t")));
        }
    }

    /** Части тела: раны, переломы, жгуты, протезы, следы травм. */
    private static void readParts(MedicalState m, CompoundTag t, MedicalSettings s) {
        ListTag parts = t.getList("parts", Tag.TAG_COMPOUND);
        for (int i = 0; i < parts.size(); i++) {
            CompoundTag p = parts.getCompound(i);
            BodyPartState ps = m.part(BodyPart.byOrdinal(p.getByte("p")));
            ListTag ws = p.getList("w", Tag.TAG_COMPOUND);
            for (int j = 0; j < ws.size(); j++) {
                CompoundTag wt = ws.getCompound(j);
                Wound w = new Wound(WoundType.byOrdinal(wt.getByte("t")), wt.getFloat("s"));
                w.peakSeverity = wt.contains("peak") ? wt.getFloat("peak") : w.severity;
                w.dressing = Dressing.byOrdinal(wt.getByte("d"));
                w.dressingQuality = wt.contains("dq") ? wt.getFloat("dq") : 1.0;
                w.dressingAge = wt.getFloat("da");
                w.clot = wt.getFloat("clot");
                w.bandageBoost = wt.getBoolean("boost");
                w.infectionStage = Wound.Infection.byOrdinal(wt.getByte("inf"));
                w.infectionTimer = wt.getFloat("infT");
                w.infection = wt.getFloat("infV");
                w.immuneProgress = wt.getFloat("imm");
                w.infectionRisk = wt.contains("risk") ? wt.getFloat("risk") : 1.0;
                w.sutured = wt.contains("sut");
                w.sutureQuality = w.sutured ? wt.getFloat("sut") : 1.0;
                w.surgical = wt.getBoolean("surg");
                w.wasInfected = wt.getBoolean("wasInf");
                w.cooled = wt.getBoolean("cool");
                w.entries = wt.getByte("in");
                w.exits = wt.getByte("out");
                if (w.severity > 0 && ps.wounds.size() < 16) ps.wounds.add(w);
            }
            ps.fracture = BodyPartState.Fracture.byOrdinal(p.getByte("fr"));
            ps.splint = p.getBoolean("splint");
            ps.splintQuality = p.contains("splintQ") ? p.getFloat("splintQ") : 1.0;
            ps.fractureHeal = p.getFloat("frHeal");
            ps.bullets = p.getByte("bullets");
            ps.fragments = p.getByte("frags");
            ps.foreignBodySeconds = p.getFloat("fbSec");
            ps.arterial = p.getBoolean("art");
            ps.internalBleed = p.getFloat("internal");
            ps.tourniquet = BodyPartState.Tourniquet.byOrdinal(p.getByte("tq"));
            ps.tourniquetSeconds = p.getFloat("tqSec");
            ps.ischemia = p.getFloat("isch");
            ps.occlusive = p.getBoolean("occl");
            ps.dislocated = p.getBoolean("disl");
            ps.muscle = p.getInt("mus");
            ps.muscleSeconds = p.getDouble("musT");
            ps.muscleWarmed = p.getBoolean("musW");
            ps.localAnesthesiaSeconds = p.getFloat("local");
            ps.surgery = BodyPartState.SurgeryStage.byOrdinal(p.getByte("surg"));
            ps.surgeryOpenSeconds = p.getFloat("surgSec");
            ps.surgeryCheckSeconds = p.getFloat("surgChk");
            ps.surgeryContamination = p.contains("surgDirt") ? p.getFloat("surgDirt") : 1.0;
            ps.skullClosed = p.getBoolean("skullShut");
            ps.fixated = p.getBoolean("fix");
            ps.necrosis = p.getFloat("necro");
            ps.missing = p.getBoolean("miss");
            ps.prosthesis = BodyPartState.Prosthesis.byOrdinal(p.getByte("prost"));
            ps.prosthesisDurability = p.contains("prostDur") ? p.getFloat("prostDur") : 100.0;
            ps.prosthesisCovered = p.getBoolean("prostCov");
            ps.prosthesisSleeve = p.getBoolean("prostSlv");
            ps.trauma = p.getFloat("trauma");
            ps.scars = p.getInt("scars");
            ps.fracturesHealed = p.getInt("frHealed");
            ps.dislocations = p.getInt("dislN");
        }
        if (t.getInt("v") < 3) Limbs.splitOldLimbs(m);
    }

    private static void putIf(CompoundTag t, String key, double v) {
        if (v != 0) t.putFloat(key, (float) v);
    }
}
