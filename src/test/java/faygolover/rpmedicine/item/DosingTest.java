package faygolover.rpmedicine.item;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** Объёмы ручек и флаконов (решение 26.11): этикетка = мг на дозу из данных / мл на дозу. */
class DosingTest {
    private static final Path RES = Path.of("src", "main", "resources");

    private static JsonObject json(Path p) throws IOException {
        return JsonParser.parseString(Files.readString(p, StandardCharsets.UTF_8)).getAsJsonObject();
    }

    @Test
    void labelsMatchDrugData() throws IOException {
        JsonObject en = json(RES.resolve("assets/rpmedicine/lang/en_us.json"));
        int checked = 0;
        for (Map.Entry<String, Dosing.Spec> e : Dosing.SPECS.entrySet()) {
            Path drug = RES.resolve("data/rpmedicine/rpmedicine/drugs/" + e.getKey() + ".json");
            String key = "item.rpmedicine." + e.getKey() + ".label";
            if (!Files.exists(drug) || !en.has(key)) continue;
            JsonObject kin = json(drug).getAsJsonObject("kinetics");
            if (kin == null || !kin.has("mg_per_dose")) continue;
            double perMl = kin.get("mg_per_dose").getAsDouble() / e.getValue().mlPerDose();
            String num = perMl == Math.rint(perMl) ? String.valueOf((long) perMl) : String.format(Locale.ROOT, "%s", perMl);
            assertTrue(en.get(key).getAsString().startsWith(num + " "), e.getKey() + ": этикетка " + en.get(key) + ", а по данным " + num);
            checked++;
        }
        assertTrue(checked >= 10, "проверено " + checked);
    }

    @Test
    void volumes() {
        assertEquals(10, Dosing.spec("rpmedicine:morphine").volumeMl());
        assertEquals(2.0, Dosing.mlPerDose("morphine"));
        assertFalse(Dosing.spec("naloxone").choose());
        assertFalse(Dosing.spec("naloxone").migrates());
        assertEquals(20, Dosing.spec("ketamine").volumeMl());
        assertEquals(1.0, Dosing.mlPerDose("iv_glucose"));
        assertEquals(1.0, Dosing.mlPerDose("bandage"));
        // Ручка — 5 стандартных доз, флакон препарата — 10, как и было.
        assertEquals(5.0, Dosing.spec("ketorolac").volumeMl() / Dosing.spec("ketorolac").mlPerDose());
        assertEquals(10.0, Dosing.spec("ketamine").volumeMl() / Dosing.spec("ketamine").mlPerDose());
    }
}
