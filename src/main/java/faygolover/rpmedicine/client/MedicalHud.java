package faygolover.rpmedicine.client;

import faygolover.rpmedicine.config.ClientConfig;
import faygolover.rpmedicine.config.ClientConfig.HudElement;
import faygolover.rpmedicine.core.BodyPart;
import faygolover.rpmedicine.core.Examination;
import faygolover.rpmedicine.network.MonitorPacket;
import faygolover.rpmedicine.network.SelfView;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraftforge.client.gui.overlay.ForgeGui;

import java.util.ArrayList;
import java.util.List;
import com.mojang.blaze3d.systems.RenderSystem;
import faygolover.rpcore.client.hud.Anchor;
import faygolover.rpcore.client.hud.HudRegistry;
import faygolover.rpmedicine.RpMedicine;
import faygolover.rpmedicine.hospital.IvStandBlock;
import faygolover.rpmedicine.hospital.IvStandBlockEntity;
import faygolover.rpmedicine.item.FilledSyringeItem;
import faygolover.rpmedicine.registry.ModBlocks;
import faygolover.rpmedicine.registry.ModItems;
import java.util.Locale;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * HUD (п. 7.4 ТЗ): мини-силуэт, значки состояний, прогресс-бар действия, таймер нокдауна, сводка при
 * наведении, ощущения текстом. Положение элементов — клиентский конфиг и редактор {@code /rphud}.
 */
public final class MedicalHud {
    private MedicalHud() {}

    /** Базовые размеры элементов (до масштаба). */
    public static int baseW(HudElement e) {
        return switch (e) {
            case SILHOUETTE -> 32;
            case STATUS -> 100;
            case PROGRESS -> 100;
            case KNOCKDOWN_TIMER -> 160;
            case HOVER -> 130;
            case MONITOR -> 110;
            case HEALTH -> 81;
        };
    }

    public static int baseH(HudElement e) {
        return switch (e) {
            case SILHOUETTE -> 60;
            case STATUS -> 40;
            case PROGRESS -> 24;
            case KNOCKDOWN_TIMER -> 26;
            case HOVER -> 50;
            case MONITOR -> 86;
            case HEALTH -> 9;
        };
    }

    /**
     * Элемент общего HUD RP Core: положение, масштаб и видимость хранит Core, двигать — в общем редакторе
     * ({@code /rphud}). Первое положение — из старого клиентского конфига мода.
     */
    public static final class CoreElement implements faygolover.rpcore.client.hud.HudElement {
        private final HudElement e;
        private final ResourceLocation id;

        public CoreElement(HudElement e) {
            this.e = e;
            this.id = new ResourceLocation(RpMedicine.MODID, e.id);
        }

        @Override
        public ResourceLocation id() {
            return id;
        }

        @Override
        public Component title() {
            return Component.translatable("rpmedicine.hud.element." + e.id);
        }

        @Override
        public int width() {
            return baseW(e);
        }

        @Override
        public int height() {
            return baseH(e);
        }

        @Override
        public Anchor defaultAnchor() {
            return Anchor.parse(ClientConfig.hud(e).anchor.get().name(), Anchor.TOP_LEFT);
        }

        @Override
        public int defaultX() {
            return ClientConfig.hud(e).offsetX.get();
        }

        @Override
        public int defaultY() {
            return ClientConfig.hud(e).offsetY.get();
        }

        @Override
        public double defaultScale() {
            return ClientConfig.hud(e).scale.get();
        }

        @Override
        public boolean defaultVisible() {
            return ClientConfig.hud(e).visible.get();
        }

        @Override
        public void render(GuiGraphics g, float partialTick, boolean preview) {
            Minecraft mc = Minecraft.getInstance();
            if (!preview && (mc.player == null || mc.player.isDeadOrDying())) return;
            drawElement(g, mc.font, e, ClientState.self, preview);
        }
    }

    /**
     * Ощущения тела текстом («Ноги устали», «Пальцы мёрзнут» и ощущения других модов семейства) — элемент общего HUD
     * (C1, 02.11): раньше рисовались слоем Medicine на жёстком месте и в {@code /rphud} не двигались. По умолчанию — там же,
     * над хотбаром (низ экрана −62).
     */
    public static final class SensationsElement implements faygolover.rpcore.client.hud.HudElement {
        private static final ResourceLocation ID =
                new ResourceLocation(RpMedicine.MODID, "sensations");

        @Override
        public ResourceLocation id() {
            return ID;
        }

        @Override
        public Component title() {
            return Component.translatable("rpmedicine.hud.element.sensations");
        }

        @Override
        public int width() {
            return 200;
        }

        @Override
        public int height() {
            return 10;
        }

        @Override
        public Anchor defaultAnchor() {
            return Anchor.BOTTOM_CENTER;
        }

        @Override
        public int defaultX() {
            return 0;
        }

        @Override
        public int defaultY() {
            return -53;
        }

        @Override
        public void render(GuiGraphics g, float partialTick, boolean preview) {
            Minecraft mc = Minecraft.getInstance();
            SelfView v = ClientState.self;
            Component t;
            if (preview) {
                t = Component.translatable("rpmedicine.exam.complaint_dizzy");
            } else {
                if (!ClientConfig.SENSATION_MESSAGES.get() || v.isDown() || v.sensations.isEmpty()) return;
                int idx = (int) ((System.currentTimeMillis() / 4000) % v.sensations.size());
                String key = v.sensations.get(idx);
                // «!» — ощущение другого мода семейства: полный ключ перевода.
                t = Component.translatable(key.startsWith("!") ? key.substring(1) : "rpmedicine.exam.complaint_" + key);
            }
            g.drawCenteredString(mc.font, t.copy().withStyle(ChatFormatting.ITALIC, ChatFormatting.GRAY), width() / 2, 1, 0xFFFFFF);
        }
    }

    /** Зарегистрировать элементы в общем HUD RP Core. */
    public static void registerCore() {
        for (HudElement e : HudElement.values()) HudRegistry.register(new CoreElement(e));
        HudRegistry.register(new SensationsElement());
    }

    /** Рисует элемент в локальных координатах (0,0 — левый верхний угол). {@code preview} — для редактора. */
    public static void drawElement(GuiGraphics g, Font font, HudElement e, SelfView v, boolean preview) {
        switch (e) {
            case SILHOUETTE -> {
                if (!preview && !anyColor(v) && !anyScar(v) && !v.isDown()) return;
                g.fill(-2, -2, 34, 62, 0x60000000);
                Silhouette.draw(g, 0, 0, 2, v.partColors, v.partScars, null, null);
            }
            case STATUS -> drawStatus(g, font, v, preview);
            case PROGRESS -> drawProgress(g, font, preview);
            case KNOCKDOWN_TIMER -> drawKnockdown(g, font, v, preview);
            case HOVER -> drawHover(g, font, preview);
            case MONITOR -> drawMonitor(g, font, preview);
            case HEALTH -> drawHealth(g, v, preview);
        }
    }

    private static boolean anyScar(SelfView v) {
        for (byte b : v.partScars) if (b > 0) return true;
        return false;
    }

    private static boolean anyColor(SelfView v) {
        for (byte b : v.partColors) if (b > 0) return true;
        return false;
    }

    /** Значки состояний 18×18 (текстуры textures/gui/status) — в ряд по {@link #ICONS_PER_ROW}. */
    public static final int ICONS_PER_ROW = 5;

    private static ResourceLocation icon(String name) {
        return new ResourceLocation(RpMedicine.MODID, "textures/gui/status/" + name + ".png");
    }

    /** Значок и подпись поверх (минуты жгута и т.п.). */
    private record Icon(String name, String label, int labelColor, boolean blink) {}

    private static List<Icon> statusIcons(SelfView v, boolean preview) {
        List<Icon> out = new ArrayList<>();
        if (v.bleed > 0 || preview) out.add(new Icon("bleed_" + Math.max(1, Math.min(4, (int) v.bleed)), "", 0, v.bleed >= 4));
        if (v.pain > 0 || preview) out.add(new Icon("pain", String.valueOf(Math.max(1, (int) v.pain)), v.pain >= 3 ? 0xFF5555 : 0xFFAA00, v.pain >= 3));
        if (v.fracture || preview) out.add(new Icon("fracture", "", 0, false));
        if (v.splint) out.add(new Icon("splint", "", 0, false));
        for (int[] t : v.tourniquets) out.add(new Icon("tourniquet", t[1] + "'", t[1] >= 15 ? 0xFF5555 : 0xFFFFFF, t[1] >= 15));
        if (preview && v.tourniquets.isEmpty()) out.add(new Icon("tourniquet", "3'", 0xFFFFFF, false));
        if (v.analgesia || preview) out.add(new Icon("analgesia", "", 0, false));
        if (v.dyspnea || preview) out.add(new Icon("dyspnea", "", 0, false));
        if (v.concussion) out.add(new Icon("concussion", "", 0, false));
        if (v.nausea) out.add(new Icon("nausea", "", 0, false));
        if (v.fever) out.add(new Icon("fever", "", 0, false));
        if (v.cold) out.add(new Icon("cold", "", 0, false));
        if (v.drip) out.add(new Icon("drip", "", 0, false));
        if (v.stabilized) out.add(new Icon("stabilized", "", 0, false));
        if (v.sedated) out.add(new Icon("sedated", "", 0, false));
        return out;
    }

    /** Общее состояние полоской (как в панели тела) и запас от поглощения — золотом поверх (замечания 60, 61). */
    private static void drawHealth(GuiGraphics g, SelfView v, boolean preview) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || (!preview && (mc.player.isCreative() || mc.player.isSpectator()))) return;
        int overall = preview ? 80 : Math.max(0, Math.min(100, v.overall));
        int overallMax = preview ? 90 : Math.max(1, Math.min(100, v.overallMax));
        // Цвет — от максимума: зажившее тело со шрамами зелёное, отнятое следами — серая штриховка (П11).
        int rel = overall * 100 / overallMax;
        int oc = rel >= 80 ? 0 : rel >= 60 ? 1 : rel >= 40 ? 2 : rel >= 20 ? 3 : 4;
        g.fill(0, 0, 81, 9, 0xA0000000);
        Silhouette.bar(g, 1, 1, 79, 7, overall, overallMax, Silhouette.color(oc, false));
        float abs = preview ? 4f : mc.player.getAbsorptionAmount();
        if (abs > 0) {
            int w = (int) Math.min(79, Math.round(abs * 5 * 79 / 100.0));
            g.fill(1, 1, 1 + w, 4, 0xFFE8C040);
        }
        g.renderOutline(0, 0, 81, 9, 0xC0303030);
    }

    private static void drawStatus(GuiGraphics g, Font font, SelfView v, boolean preview) {
        List<Icon> icons = statusIcons(v, preview);
        boolean blinkOff = (System.currentTimeMillis() / 400) % 2 == 0;
        for (int i = 0; i < icons.size(); i++) {
            Icon ic = icons.get(i);
            int x = (i % ICONS_PER_ROW) * 20;
            int y = (i / ICONS_PER_ROW) * 20;
            g.fill(x - 1, y - 1, x + 19, y + 19, 0x50000000);
            if (ic.blink() && blinkOff) RenderSystem.setShaderColor(1f, 0.6f, 0.6f, 1f);
            g.blit(icon(ic.name()), x, y, 0, 0, 18, 18, 18, 18);
            RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
            if (!ic.label().isEmpty()) {
                g.pose().pushPose();
                g.pose().translate(0, 0, 10);
                g.drawString(font, ic.label(), x + 19 - font.width(ic.label()), y + 11, ic.labelColor(), true);
                g.pose().popPose();
            }
        }
    }

    private static void drawProgress(GuiGraphics g, Font font, boolean preview) {
        boolean own = ClientState.progressActive();
        boolean incoming = !own && ClientState.incomingActive();
        if (!preview && !own && !incoming) return;
        // СЛР и Амбу — ритм вместо полосы.
        if (own && ClientState.progressTotal < 0 && Rhythm.active()) {
            Rhythm.draw(g, font);
            return;
        }
        float frac;
        Component label;
        Component sub;
        ItemStack icon;
        if (preview) {
            frac = 0.6f;
            label = Component.translatable("rpmedicine.hud.progress_preview");
            sub = Component.translatable("rpmedicine.progress.self");
            icon = new ItemStack(ModItems.BANDAGE.get());
        } else if (own) {
            label = Component.translatable(ClientState.progressLabel);
            sub = ClientState.progressSubtitle;
            icon = ClientState.progressIcon;
            if (ClientState.progressTotal < 0) {
                frac = (float) ((Math.sin(System.currentTimeMillis() / 300.0) + 1) / 2);
            } else {
                float ticks = ClientState.progressDone + (System.currentTimeMillis() - ClientState.progressStart) / 50f;
                frac = Math.min(1f, ticks / Math.max(1, ClientState.progressTotal));
            }
        } else {
            label = Component.translatable(ClientState.incomingLabel);
            sub = ClientState.incomingSubtitle;
            icon = ClientState.incomingIcon;
            float ticks = (System.currentTimeMillis() - ClientState.incomingStart) / 50f;
            frac = Math.min(1f, ticks / Math.max(1, ClientState.incomingTotal));
        }
        // Иконка предмета, название, на кого; полоса снизу.
        int textX = icon.isEmpty() ? 0 : 18;
        g.fill(-3, -3, 103, 24, 0x90000000);
        if (!icon.isEmpty()) g.renderItem(icon, -1, -1);
        g.drawString(font, label, textX, 0, incoming ? 0x9FE0FF : 0xFFFFFF, true);
        if (sub != null && !sub.getString().isEmpty())
            g.drawString(font, sub.copy().withStyle(ChatFormatting.GRAY), textX, 9, 0xAAAAAA, false);
        g.fill(0, 19, 100, 22, 0xA0000000);
        g.fill(0, 19, (int) (100 * frac), 22, incoming ? 0xFF5AA0D0 : 0xFF58B35A);
    }

    private static void drawKnockdown(GuiGraphics g, Font font, SelfView v, boolean preview) {
        if (!preview && v.down != 1 && v.down != 2) return;
        Component title;
        if (preview || v.down == 2) {
            int sec = preview ? 215 : v.knockdownSeconds;
            title = sec >= 0
                    ? Component.translatable("rpmedicine.hud.knockdown", ExamText.time(sec)).withStyle(ChatFormatting.RED)
                    : Component.translatable("rpmedicine.hud.unconscious").withStyle(ChatFormatting.GRAY);
        } else {
            title = Component.translatable("rpmedicine.hud.unconscious").withStyle(ChatFormatting.GRAY);
        }
        g.drawCenteredString(font, title, 80, 0, 0xFFFFFF);
        g.drawCenteredString(font, Component.translatable("rpmedicine.hud.downed_hint", ClientSetup.PANEL.getTranslatedKeyMessage())
                .withStyle(ChatFormatting.DARK_GRAY), 80, 12, 0xFFFFFF);
    }

    /** Цифры монитора, на который смотрит игрок (второй этап, п. 2.3). */
    private static void drawMonitor(GuiGraphics g, Font font, boolean preview) {
        if (!preview && drawStand(g, font)) return;
        MonitorPacket p = preview ? new MonitorPacket(BlockPos.ZERO, (byte) 0, (short) 88, (short) 118, (short) 77,
                (short) 97, (short) 16, (byte) 0) : ClientState.monitor;
        if (p == null || (!preview && !ClientState.monitorActive())) return;
        g.fill(-3, -3, 108, p.state() == 0 ? 84 : 22, 0xB0000000);
        g.drawString(font, Component.translatable("rpmedicine.monitor.title").withStyle(ChatFormatting.DARK_GREEN), 0, 0, 0xFFFFFF, false);
        if (p.state() != 0) {
            String key = p.state() == 1 ? "rpmedicine.monitor.empty" : "rpmedicine.monitor.locked";
            g.drawString(font, Component.translatable(key).withStyle(ChatFormatting.GRAY), 0, 10, 0xFFFFFF, false);
            return;
        }
        boolean alarm = MonitorPacket.lethal(p.rhythm());
        boolean warn = p.rhythm() == 4 || p.rhythm() == 5;
        g.drawString(font, Component.translatable("rpmedicine.monitor.hr", dash(p.hr(), alarm)), 0, 10, alarm ? 0xFF5555 : 0x55FF55, false);
        g.drawString(font, Component.translatable("rpmedicine.monitor.bp", dash(p.sys(), false), dash(p.dia(), false)), 0, 20, 0xFF7777, false);
        boolean low = p.spo2() >= 0 && p.spo2() < 90;
        g.drawString(font, Component.translatable("rpmedicine.monitor.spo2", p.spo2() < 0 ? "--" : String.valueOf(p.spo2())), 0, 30,
                p.spo2() < 0 || low ? 0xFF5555 : 0x55FFFF, false);
        g.drawString(font, Component.translatable("rpmedicine.monitor.rr", dash(p.rr(), false)), 0, 40, 0xFFFF55, false);
        g.drawString(font, Component.translatable("rpmedicine.monitor.rhythm_" + p.rhythm()), 0, 50,
                alarm ? 0xFF5555 : warn ? 0xFFDD55 : 0xAAAAAA, false);
        drawEcg(g, p.rhythm(), p.hr(), 0, 70, alarm ? 0xFFFF5555 : 0xFF55FF55);
    }

    /** Бегущая кривая ЭКГ 100×20 с центром на y0: вид зависит от ритма. */
    private static void drawEcg(GuiGraphics g, byte rhythm, int hr, int x0, int y0, int color) {
        double now = Util.getMillis() / 1000.0;
        int prev = Integer.MIN_VALUE;
        for (int i = 0; i < 100; i++) {
            double t = now - (100 - i) * 0.025; // 2,5 с на ширину
            double v = ecgValue(rhythm, hr, t);
            int y = y0 - (int) Math.round(v);
            if (prev == Integer.MIN_VALUE) prev = y;
            g.fill(x0 + i, Math.min(prev, y), x0 + i + 1, Math.max(prev, y) + 1, color);
            prev = y;
        }
    }

    /** Отклонение линии в пикселях (вверх — плюс). */
    private static double ecgValue(byte rhythm, int hr, double t) {
        switch (rhythm) {
            case 1, 3 -> {
                double a = rhythm == 1 ? 1.0 : 0.3;
                double v = Math.sin(t * 2 * Math.PI * 4.7) * 4 + Math.sin(t * 2 * Math.PI * 6.9 + 1.3) * 3
                        + Math.sin(t * 2 * Math.PI * 2.3 + 0.4) * 2;
                return v * a;
            }
            case 2 -> {
                return Math.sin(t * 2 * Math.PI * 0.3) * 0.4;
            }
            case 6 -> {
                // ПЭА: организованный ритм без пульса — комплексы есть, но слабые и редкие.
                double phase = (t * 40 / 60.0) % 1.0;
                return 0.45 * (bump(phase, 0.10, 0.03, 1.5) + bump(phase, 0.22, 0.012, 9) + bump(phase, 0.42, 0.05, 2.5));
            }
            case 7 -> {
                // ЖТ: частые широкие комплексы одной формы.
                double phase = (t * Math.max(120, hr) / 60.0) % 1.0;
                return bump(phase, 0.30, 0.16, 9) + bump(phase, 0.70, 0.12, -5);
            }
            default -> {
                double phase = (t * Math.max(20, hr) / 60.0) % 1.0;
                return bump(phase, 0.10, 0.03, 1.5)   // P
                        + bump(phase, 0.20, 0.008, -1.5) // Q
                        + bump(phase, 0.22, 0.010, 9)    // R
                        + bump(phase, 0.245, 0.010, -3)  // S
                        + bump(phase, 0.42, 0.05, 2.5);  // T
            }
        }
    }

    private static double bump(double x, double c, double w, double h) {
        double d = (x - c) / w;
        return h * Math.exp(-d * d);
    }

    /** Стойка капельницы под прицелом: что висит, сколько осталось, что капает (решения, п. 1.16). */
    private static boolean drawStand(GuiGraphics g, Font font) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || !(mc.hitResult instanceof BlockHitResult bhr)
                || bhr.getType() != HitResult.Type.BLOCK) return false;
        var pos = bhr.getBlockPos();
        var st = mc.level.getBlockState(pos);
        if (!st.is(ModBlocks.IV_STAND.get())) return false;
        if (st.getValue(IvStandBlock.UPPER)) pos = pos.below();
        if (!(mc.level.getBlockEntity(pos) instanceof IvStandBlockEntity be)) return false;
        List<Component> lines = new ArrayList<>();
        for (int i = 0; i < IvStandBlockEntity.HOOKS; i++) {
            byte k = be.clientKinds[i];
            if (k == 0) continue;
            boolean blood = k == IvStandBlockEntity.BLOOD || k == IvStandBlockEntity.EMPTY_BLOOD;
            var line = Component.translatable(blood ? "rpmedicine.stand.blood" : "rpmedicine.stand.saline",
                    Math.round(be.clientVolume[i]), Math.round(be.clientMax[i]));
            if (!be.clientAdd[i].isEmpty())
                line.append(Component.translatable("rpmedicine.stand.with", FilledSyringeItem.drugName(be.clientAdd[i]),
                        String.format(Locale.ROOT, "%.1f", be.clientAddDoses[i]
                                * faygolover.rpmedicine.item.Dosing.mlPerDose(be.clientAdd[i])).replace('.', ',')));
            ChatFormatting c = be.clientVolume[i] <= 0.5 ? ChatFormatting.DARK_GRAY : i == be.clientActive ? ChatFormatting.GREEN : ChatFormatting.WHITE;
            lines.add((i == be.clientActive ? Component.literal("▶ ") : Component.literal("  ")).append(line).withStyle(c));
        }
        if (lines.isEmpty()) lines.add(Component.translatable("rpmedicine.stand.empty").withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable(be.clientPatientId >= 0 ? "rpmedicine.stand.linked" : "rpmedicine.stand.not_linked")
                .withStyle(be.clientPatientId >= 0 ? ChatFormatting.AQUA : ChatFormatting.DARK_GRAY));
        int w = 108;
        for (Component l : lines) w = Math.max(w, font.width(l) + 6);
        g.fill(-3, -3, w, 10 + lines.size() * 10, 0xB0000000);
        g.drawString(font, Component.translatable("rpmedicine.stand.title").withStyle(ChatFormatting.DARK_GREEN), 0, 0, 0xFFFFFF, false);
        int y = 10;
        for (Component l : lines) {
            g.drawString(font, l, 0, y, 0xFFFFFF, false);
            y += 10;
        }
        return true;
    }

    private static String dash(int v, boolean force) {
        return force || v <= 0 ? "--" : String.valueOf(v);
    }

    private static void drawHover(GuiGraphics g, Font font, boolean preview) {
        List<Examination.Line> lines = ClientState.hoverLines;
        if (preview) {
            lines = List.of(new Examination.Line("hover_bleeding"), new Examination.Line("hover_unconscious"));
        } else if (ClientState.hoverTarget < 0 || lines.isEmpty() || ClientState.self.isDown()) {
            return;
        }
        int y = 0;
        for (Examination.Line l : lines) {
            g.drawString(font, ExamText.format(l).withStyle(ExamText.color(l)), 0, y, 0xFFFFFF, true);
            y += 10;
        }
    }
}
