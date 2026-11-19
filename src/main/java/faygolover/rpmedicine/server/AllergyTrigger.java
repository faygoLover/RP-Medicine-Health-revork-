package faygolover.rpmedicine.server;

import faygolover.rpmedicine.core.Diseases;
import faygolover.rpmedicine.core.Drug;
import faygolover.rpmedicine.core.MedicalSettings;
import faygolover.rpmedicine.core.MedicalState;
import faygolover.rpmedicine.core.Treatments;
import faygolover.rpmedicine.medcard.Medcard;
import faygolover.rpmedicine.medcard.MedcardStore;
import net.minecraft.server.level.ServerPlayer;

import java.util.Locale;

/**
 * Анафилаксия от препарата, на который у пациента указана аллергия в медкарте (docs/18_diseases.md, группа F).
 * Совпадение — по слову в поле «аллергии»: id препарата или id предмета (например {@code ceftriaxone}).
 */
public final class AllergyTrigger {
    private AllergyTrigger() {}

    /** Вызывается после удачного применения лечения к игроку. */
    public static void after(ServerPlayer target, Treatments.Extra extra, String itemId) {
        Drug drug = extra instanceof Drug d ? d : extra instanceof Treatments.Dosed dd ? dd.drug() : null;
        if (drug == null) return;
        Medcard card = MedcardStore.get(target.server, target.getUUID());
        if (card == null || card.allergies == null || card.allergies.isBlank()) return;
        if (!matches(card.allergies, drug.id(), itemId)) return;
        MedicalState m = Medical.state(target);
        if (m == null) return;
        Diseases.start(m, "anaphylaxis", 20, 60, MedicalSettings.get());
        Medical.changed(target);
    }

    /** Слова поля аллергий (через запятую, точку с запятой, пробел) против id препарата и предмета. */
    static boolean matches(String allergies, String drugId, String itemId) {
        String d = drugId == null ? "" : drugId.toLowerCase(Locale.ROOT);
        String i = itemId == null ? "" : itemId.toLowerCase(Locale.ROOT);
        for (String w : allergies.toLowerCase(Locale.ROOT).split("[,;\s]+")) {
            if (w.length() < 4) continue;
            if (d.contains(w) || w.equals(d) || i.endsWith(":" + w) || i.contains(w)) return true;
        }
        return false;
    }
}
