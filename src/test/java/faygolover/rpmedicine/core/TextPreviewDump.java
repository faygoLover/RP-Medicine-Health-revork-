package faygolover.rpmedicine.core;

import faygolover.rpmedicine.core.BodyPartState.Fracture;
import faygolover.rpmedicine.core.MedicalState.Pneumo;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

import static faygolover.rpmedicine.core.TestUtil.*;

/**
 * Выгрузка строк осмотра для превью текстов (scripts/text_preview.py): несколько примерных пациентов, уровни 0–10.
 * Пишет build/text_preview/exam.json (ключи строк и аргументы); ничего не проверяет.
 */
class TextPreviewDump {

    private static final Map<String, Consumer<MedicalState>> CASES = new LinkedHashMap<>();

    static {
        CASES.put("Огнестрел в бедро, сильное кровотечение", m -> {
            Injuries.mergeWound(m.part(BodyPart.LEFT_THIGH), WoundType.GUNSHOT, 45, settings());
            m.bloodVolume = m.normalBlood(settings()) * 0.78;
        });
        CASES.put("Закрытый перелом руки, порез", m -> {
            m.part(BodyPart.RIGHT_UPPER_ARM).fracture = Fracture.CLOSED;
            Injuries.mergeWound(m.part(BodyPart.RIGHT_UPPER_ARM), WoundType.CUT, 20, settings());
        });
        CASES.put("Без сознания, кровопотеря 35%", m -> {
            Injuries.mergeWound(m.part(BodyPart.ABDOMEN), WoundType.STAB, 50, settings());
            m.bloodVolume = m.normalBlood(settings()) * 0.65;
            m.down = MedicalState.Down.KNOCKDOWN;
        });
        CASES.put("Клиническая смерть", m -> {
            m.bloodVolume = m.normalBlood(settings()) * 0.45;
            Physiology.enterClinical(m);
            m.spo2 = 0;
        });
        CASES.put("Напряжённый пневмоторакс", m -> {
            Injuries.mergeWound(m.part(BodyPart.CHEST), WoundType.STAB, 35, settings());
            m.pneumo = Pneumo.TENSION;
            m.tensionProgress = 0.7;
        });
        CASES.put("Ожог и обморожение", m -> {
            Injuries.mergeWound(m.part(BodyPart.LEFT_UPPER_ARM), WoundType.BURN, 30, settings());
            Injuries.mergeWound(m.part(BodyPart.RIGHT_FOOT), WoundType.FROSTBITE, 25, settings());
        });
        CASES.put("Здоров", m -> { });
    }

    private static String q(String s) {
        return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    private static void lines(StringBuilder b, java.util.List<Examination.Line> ls) {
        b.append('[');
        for (int i = 0; i < ls.size(); i++) {
            Examination.Line l = ls.get(i);
            if (i > 0) b.append(',');
            b.append("{\"k\":").append(q(l.key())).append(",\"a\":[");
            for (int j = 0; j < l.args().length; j++) b.append(j > 0 ? "," : "").append(l.args()[j]);
            b.append("]}");
        }
        b.append(']');
    }

    @Test
    void dump() throws IOException {
        MedicalSettings s = settings();
        StringBuilder b = new StringBuilder("{\"wounds\":[");
        for (WoundType w : WoundType.values()) b.append(w.ordinal() > 0 ? "," : "").append(q(w.translationKey()));
        b.append("],\"substances\":[");
        for (Substance x : Substance.VALUES) b.append(x.ordinal() > 0 ? "," : "").append(q(x.translationKey()));
        b.append("],\"organs\":[");
        for (Organ o : Organ.VALUES) b.append(o.ordinal() > 0 ? "," : "").append(q(o.translationKey()));
        b.append("],\"parts\":[");
        for (BodyPart p : BodyPart.values()) b.append(p.ordinal() > 0 ? "," : "").append(q("rpmedicine.part." + p.id));
        b.append("],\"cases\":[");
        boolean first = true;
        for (Map.Entry<String, Consumer<MedicalState>> c : CASES.entrySet()) {
            MedicalState m = new MedicalState(s);
            c.getValue().accept(m);
            Physiology.step(m, input(1), s); // боль, давление, пульс по ранам
            c.getValue().accept(m);          // вернуть заданное (шаг мог сдвинуть)
            if (!first) b.append(',');
            first = false;
            b.append("{\"name\":").append(q(c.getKey())).append(",\"levels\":[");
            for (int lvl = 0; lvl <= 10; lvl++) {
                Examination.View v = Examination.examine(m, lvl, false, s);
                if (lvl > 0) b.append(',');
                b.append("{\"general\":");
                lines(b, v.general());
                b.append(",\"parts\":[");
                boolean fp = true;
                for (Examination.PartView pv : v.parts()) {
                    if (pv.lines().isEmpty()) continue;
                    if (!fp) b.append(',');
                    fp = false;
                    b.append("{\"part\":").append(pv.part().ordinal()).append(",\"lines\":");
                    lines(b, pv.lines());
                    b.append('}');
                }
                b.append("]}");
            }
            b.append("]}");
        }
        b.append("]}");
        Path out = Path.of("build", "text_preview", "exam.json");
        Files.createDirectories(out.getParent());
        Files.writeString(out, b.toString(), StandardCharsets.UTF_8);
    }
}
