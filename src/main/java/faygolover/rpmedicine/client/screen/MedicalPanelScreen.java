package faygolover.rpmedicine.client.screen;

import faygolover.rpmedicine.client.BodyPainter;
import faygolover.rpmedicine.client.ClientState;
import faygolover.rpmedicine.client.ExamText;
import faygolover.rpmedicine.client.ItemTooltips;
import faygolover.rpmedicine.client.MedicalHud;
import faygolover.rpmedicine.client.Silhouette;
import faygolover.rpmedicine.config.ClientConfig;
import faygolover.rpmedicine.core.BodyPart;
import faygolover.rpmedicine.core.Examination;
import faygolover.rpmedicine.core.Organ;
import faygolover.rpmedicine.item.MedicalContainerItem;
import faygolover.rpmedicine.menu.MedicalContainerMenu;
import faygolover.rpmedicine.network.ExamResultPacket;
import faygolover.rpmedicine.network.Network;
import faygolover.rpmedicine.network.PanelActionPacket;
import faygolover.rpmedicine.network.RequestExamPacket;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Панель осмотра (п. 7.1 ТЗ, вид по макету 07.12.2026): слева тело на всю высоту окна ({@link BodyFigure}) с вкладками
 * «Всё», «Кости», «Органы», посередине выбранная часть, справа общие признаки и «Мешает», снизу медицинские предметы
 * для перетаскивания. Пока предмет в руке, подсвечены места, куда он годится. Сообщения сервера («нужна пустая рука»
 * и т.п.) показываются прямо в панели.
 */
public class MedicalPanelScreen extends Screen {
    private static final int W = 432, H = 236;
    /** Колонки и ряд предметов внутри окна. */
    private static final int BODY_X = 8, BODY_Y = 20, DETAIL_X = 134, DETAIL_W = 150, GENERAL_X = 294, GENERAL_W = 130,
            COLUMN_Y = 22, COLUMN_BOTTOM = 198, HINT_Y = 201, ITEMS_Y = 213;
    private static final int LINE = 10, GREY = 0xA3ADB1, YELLOW = 0xE3D36A;

    private final int targetId;
    @Nullable
    private ExamResultPacket exam;
    @Nullable
    private BodyPart selected;
    @Nullable
    private Organ selectedOrgan;
    private BodyFigure.Tab tab = BodyFigure.Tab.ALL;
    /** Перетаскиваемый слот инвентаря (−1 — ничего). */
    private int dragSlot = -1;
    private final List<Button> removeButtons = new ArrayList<>();
    private Button palpateButton;
    private Button searchButton;
    private Button dripButton;
    private Button tubeButton;
    private Button airwayButton;
    private Button restrainButton;
    /** Ведущий: убрать тело, вторым нажатием. */
    private Button corpseButton;
    private boolean corpseSure;
    /** Прокрутка колонок, точек. */
    private final Scroll detail = new Scroll(), general = new Scroll();
    /** Панель уже открывалась и отписалась от осмотра (вернулись после мини-игры) — подписаться снова. */
    private boolean unsubscribed;

    private static final class Scroll {
        int at;
        int max;

        void by(double delta) {
            at = Math.max(0, Math.min(max, at - (int) Math.signum(delta) * LINE));
        }
    }

    /** Кусок колонки: строки одного цвета фона; у раны — карточка со значком. */
    private record Block(@Nullable Examination.Mark mark, List<FormattedCharSequence> rows, boolean rule) {
        int height() {
            return rows.size() * LINE + (mark != null ? 5 : 0) + (rule ? 6 : 0);
        }
    }

    public MedicalPanelScreen(int targetId) {
        super(Component.translatable("rpmedicine.panel.title"));
        this.targetId = targetId;
        this.exam = null;
    }

    public void onExam(ExamResultPacket p) {
        if ((targetId < 0 && p.self()) || p.targetId() == targetId) {
            boolean first = exam == null;
            this.exam = p;
            // Открывается сразу на самом плохом месте (незажившая культя тоже выбирается).
            if (first && selected == null) {
                int worst = 0;
                for (Examination.PartView v : p.view().parts()) {
                    if (v.color() == 5 || v.color() <= worst) continue;
                    worst = v.color();
                    selected = v.part();
                }
            }
            updateButtons();
        }
    }

    private int left() {
        return width / 2 - W / 2;
    }

    private int top() {
        return height / 2 - H / 2;
    }

    @Override
    protected void init() {
        if (unsubscribed) {
            Network.sendToServer(new RequestExamPacket(targetId, true, true));
            unsubscribed = false;
        }
        removeButtons.clear();
        String[] keys = {"remove_dressing", "remove_tourniquet", "remove_splint", "remove_occlusive", "reduce", "remove_prosthesis"};
        PanelActionPacket.Kind[] kinds = {PanelActionPacket.Kind.REMOVE_DRESSING, PanelActionPacket.Kind.REMOVE_TOURNIQUET,
                PanelActionPacket.Kind.REMOVE_SPLINT, PanelActionPacket.Kind.REMOVE_OCCLUSIVE, PanelActionPacket.Kind.REDUCE,
                PanelActionPacket.Kind.REMOVE_PROSTHESIS};
        for (int i = 0; i < kinds.length; i++) {
            PanelActionPacket.Kind kind = kinds[i];
            removeButtons.add(button(keys[i], () -> {
                if (selected != null) Network.sendToServer(new PanelActionPacket(targetId, kind, selected, -1));
            }));
        }
        palpateButton = button("palpate", () -> {
            if (selected != null) Network.sendToServer(new PanelActionPacket(targetId, PanelActionPacket.Kind.PALPATE, selected, -1));
        });
        searchButton = button("search", () -> {
            Network.sendToServer(new PanelActionPacket(targetId, PanelActionPacket.Kind.SEARCH, BodyPart.CHEST, -1));
            onClose();
        });
        dripButton = button("stop_drip", () -> Network.sendToServer(new PanelActionPacket(targetId, PanelActionPacket.Kind.STOP_DRIP, BodyPart.CHEST, -1)));
        tubeButton = button("remove_tube", () -> Network.sendToServer(new PanelActionPacket(targetId, PanelActionPacket.Kind.REMOVE_TUBE, BodyPart.HEAD, -1)));
        airwayButton = button("remove_airway", () -> Network.sendToServer(new PanelActionPacket(targetId, PanelActionPacket.Kind.REMOVE_AIRWAY, BodyPart.HEAD, -1)));
        restrainButton = button("restrain", () -> Network.sendToServer(new PanelActionPacket(targetId, PanelActionPacket.Kind.RESTRAIN, BodyPart.CHEST, -1)));
        corpseSure = false;
        corpseButton = button("remove_corpse", () -> {
            if (corpseSure) {
                Network.sendToServer(new PanelActionPacket(targetId, PanelActionPacket.Kind.REMOVE_CORPSE, BodyPart.CHEST, -1));
                onClose();
            }
            corpseSure = true;
            updateButtons();
        });
        if (ClientState.exam != null) onExam(ClientState.exam);
        updateButtons();
    }

    /** Место и ширину кнопке даёт {@link #flow}. */
    private Button button(String key, Runnable action) {
        return addRenderableWidget(Button.builder(Component.translatable("rpmedicine.panel." + key), b -> action.run()).bounds(0, 0, 60, 15).build());
    }

    private void updateButtons() {
        boolean partMode = exam != null && selected != null && selectedOrgan == null;
        int bits = partMode ? exam.removable()[selected.ordinal()] : 0;
        for (int i = 0; i < removeButtons.size(); i++) removeButtons.get(i).visible = (bits & (1 << i)) != 0;
        if (partMode && removeButtons.size() > 5) {
            Examination.PartView pv = exam.view().parts().get(selected.ordinal());
            removeButtons.get(5).setMessage(Component.translatable(
                    pv.has(Examination.PartView.PROSTHESIS_BROKEN) ? "rpmedicine.panel.remove_prosthesis_broken" : "rpmedicine.panel.remove_prosthesis"));
            if (palpateButton != null) {
                palpateButton.visible = !exam.self() && !pv.has(Examination.PartView.GONE)
                        && !pv.has(Examination.PartView.PALPATED) && !pv.has(Examination.PartView.SCANNED);
            }
        } else if (palpateButton != null) {
            palpateButton.visible = false;
        }
        if (searchButton == null) return;
        searchButton.visible = exam != null && !exam.self() && exam.downState() != 0;
        boolean drip = exam != null && exam.view().general().stream()
                .anyMatch(l -> l.key().equals("drip_blood") || l.key().equals("drip_saline"));
        boolean cath = exam != null && exam.view().general().stream().anyMatch(l -> l.key().startsWith("catheter_"));
        // Без капельницы та же кнопка вынимает катетер.
        dripButton.visible = drip || cath;
        dripButton.setMessage(Component.translatable(drip ? "rpmedicine.panel.stop_drip" : "rpmedicine.panel.remove_catheter"));
        tubeButton.visible = exam != null && (exam.general() & 1) != 0;
        airwayButton.visible = exam != null && (exam.general() & 2) != 0;
        restrainButton.visible = exam != null && (exam.general() & 12) != 0;
        restrainButton.setMessage(Component.translatable(exam != null && (exam.general() & 8) != 0 ? "rpmedicine.panel.release" : "rpmedicine.panel.restrain"));
        corpseButton.visible = exam != null && (exam.general() & 16) != 0;
        corpseButton.setMessage(Component.translatable(corpseSure ? "rpmedicine.panel.remove_corpse_sure" : "rpmedicine.panel.remove_corpse"));
    }

    /** Расставить видимые кнопки рядами по ширине надписей, прижав к низу колонки. Возвращает верх первого ряда. */
    private int flow(List<Button> buttons, int x, int w, int bottom) {
        List<List<Button>> rows = new ArrayList<>();
        int used = w + 1;
        for (Button b : buttons) {
            if (!b.visible) continue;
            b.setWidth(Math.min(w, font.width(b.getMessage()) + 12));
            if (used + b.getWidth() > w) {
                rows.add(new ArrayList<>());
                used = 0;
            }
            b.setX(x + used);
            used += b.getWidth() + 2;
            rows.get(rows.size() - 1).add(b);
        }
        int y = bottom - rows.size() * 17;
        for (int i = 0; i < rows.size(); i++) for (Button b : rows.get(i)) b.setY(y + i * 17 + 2);
        return y;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        renderBackground(g);
        int l = left(), t = top();
        g.fill(l, t, l + W, t + H, 0xF0101418);
        g.renderOutline(l, t, W, H, 0xFF505860);
        drawTabs(g, mx, my);
        int kdw = 0;
        // Таймер нокдауна — справа сверху.
        if (exam != null && exam.knockdownSeconds() >= 0) {
            Component kd = Component.translatable("rpmedicine.hud.knockdown", ExamText.time(exam.knockdownSeconds())).withStyle(ChatFormatting.RED, ChatFormatting.BOLD);
            kdw = font.width(kd) + 8;
            g.drawString(font, kd, l + W - kdw, t + 7, 0xFFFFFF);
        }
        Component name = exam != null ? exam.name() : Component.literal("…");
        Component title = Component.translatable(exam != null && exam.self() ? "rpmedicine.panel.self"
                : exam != null && exam.dead() ? "rpmedicine.panel.body" : "rpmedicine.panel.other", name);
        g.drawString(font, fit(title, W - DETAIL_X - kdw - 8), l + DETAIL_X, t + 7, 0xFFFFFF);

        BodyPart hover = partAt(mx, my);
        Organ hoverOrgan = tab == BodyFigure.Tab.ORGANS && exam != null ? organAt(mx, my) : null;
        ItemStack dragged = dragSlot >= 0 ? dragStack() : ItemStack.EMPTY;
        if (exam == null) g.drawString(font, Component.translatable("rpmedicine.panel.loading"), l + DETAIL_X, t + COLUMN_Y, GREY);
        else {
            BodyFigure.draw(g, l + BODY_X, t + BODY_Y, exam.view(), exam.scarMarks(), tab, selected, hover, selectedOrgan, hoverOrgan,
                    dragged.isEmpty() ? null : ItemTooltips.action(dragged));
            drawDetail(g);
            drawGeneral(g);
        }
        drawHint(g, dragged);
        drawItems(g);
        // Прогресс действия поверх панели (HUD рисуется под экраном).
        if (ClientState.progressActive() || ClientState.incomingActive()) {
            g.pose().pushPose();
            g.pose().translate(l + W - 110, t + HINT_Y - 36, 0);
            g.fill(-4, -4, 104, 35, 0xFF101418);
            MedicalHud.drawElement(g, font, ClientConfig.HudElement.PROGRESS, ClientState.self, false);
            g.pose().popPose();
        }
        super.render(g, mx, my, pt);
        if (!dragged.isEmpty()) g.renderItem(dragged, mx - 8, my - 8);
        int slot = dragSlot >= 0 ? -1 : itemAt(mx, my);
        if (slot >= 0) g.renderTooltip(font, stackOf(slot), mx, my);
        else {
            Organ ho = tab == BodyFigure.Tab.ORGANS && exam != null ? organAt(mx, my) : null;
            if (ho != null) g.renderTooltip(font, organTooltip(ho, exam.view().organs().get(ho.ordinal())), mx, my);
            else if (hover != null && hover != selected) g.renderTooltip(font, Component.translatable(hover.translationKey()), mx, my);
        }
    }

    private FormattedCharSequence fit(Component c, int w) {
        List<FormattedCharSequence> rows = font.split(c, Math.max(20, w));
        return rows.isEmpty() ? FormattedCharSequence.EMPTY : rows.get(0);
    }

    // ------------------------------------------------------------------ вкладки

    private static Component tabName(BodyFigure.Tab v) {
        return Component.translatable("rpmedicine.panel.tab_" + v.name().toLowerCase(java.util.Locale.ROOT));
    }

    private int tabX(int index) {
        int x = left() + BODY_X;
        for (int i = 0; i < index; i++) x += font.width(tabName(BodyFigure.Tab.values()[i])) + 10;
        return x;
    }

    private void drawTabs(GuiGraphics g, int mx, int my) {
        for (BodyFigure.Tab v : BodyFigure.Tab.values()) {
            int x = tabX(v.ordinal()), w = tabX(v.ordinal() + 1) - x - 2, y = top() + 5;
            if (v == tab) g.fill(x, y, x + w, y + 12, 0xFF2A3237);
            boolean over = mx >= x && mx < x + w && my >= y && my < y + 12;
            g.drawString(font, tabName(v), x + 4, y + 2, v == tab ? 0xFFFFFF : over ? 0xC8D0D4 : 0x8B969B);
        }
    }

    // ------------------------------------------------------------------ колонки

    /** Название, цифра справа и полоса; возвращает, где начинать список. */
    private int header(GuiGraphics g, int x, int w, Component name, String number, int value, int max, int color) {
        int y = top() + COLUMN_Y;
        g.drawString(font, fit(name, w - font.width(number) - 4), x, y, 0xFFFFFF);
        g.drawString(font, number, x + w - font.width(number), y, 0xFFFFFF);
        g.fill(x, y + 11, x + w, y + 15, 0xFF262D32);
        Silhouette.bar(g, x, y + 11, w, 4, value, max, Silhouette.color(color, false));
        return y + 19;
    }

    private void drawDetail(GuiGraphics g) {
        int x = left() + DETAIL_X;
        if (selectedOrgan != null && tab == BodyFigure.Tab.ORGANS) {
            drawOrganDetail(g, x, selectedOrgan);
            return;
        }
        if (selected == null) {
            int y = top() + COLUMN_Y;
            for (FormattedCharSequence r : font.split(Component.translatable("rpmedicine.panel.pick_part"), DETAIL_W)) {
                g.drawString(font, r, x, y, GREY);
                y += LINE;
            }
            return;
        }
        Examination.PartView p = exam.view().parts().get(selected.ordinal());
        int value = exam.bars()[selected.ordinal()];
        boolean showNum = exam.numbers() && (!p.has(Examination.PartView.GONE) || p.has(Examination.PartView.PROSTHESIS));
        int y = header(g, x, DETAIL_W, Component.translatable(selected.translationKey()), showNum ? String.valueOf(value) : "",
                value, p.color() == 5 ? 100 : exam.maxBars()[selected.ordinal()],
                p.has(Examination.PartView.PROSTHESIS_BROKEN) ? 4 : p.has(Examination.PartView.PROSTHESIS) ? 0 : p.color());
        List<Block> blocks = new ArrayList<>();
        if (tab == BodyFigure.Tab.ALL) {
            int wound = -1;
            for (Examination.Line line : p.lines()) {
                MutableComponent text = ExamText.format(line);
                ChatFormatting c = ExamText.color(line);
                if (Examination.PartView.startsWound(line.key()) && ++wound < p.marks().size()) {
                    blocks.add(new Block(p.marks().get(wound), new ArrayList<>(font.split(text.withStyle(c), DETAIL_W - 22)), false));
                    continue;
                }
                Block last = blocks.isEmpty() ? null : blocks.get(blocks.size() - 1);
                if (last != null && last.mark != null && Examination.PartView.belongsToWound(line.key())) {
                    last.rows.addAll(font.split(c == ChatFormatting.WHITE ? text.withStyle(s -> s.withColor(GREY)) : text.withStyle(c), DETAIL_W - 22));
                    continue;
                }
                blocks.add(new Block(null, font.split(text.withStyle(c), DETAIL_W - 4), line.key().equals("scan_title")));
            }
        } else {
            // В режимах «Кости» и «Органы» — только соответствующие внутренние состояния и снимки, без поверхностных ран и бинтов.
            if (tab == BodyFigure.Tab.ORGANS) {
                for (Organ o : Organ.VALUES) {
                    if (o.part != selected) continue;
                    int st = exam.view().organs().get(o.ordinal());
                    if (st < 0) continue;
                    blocks.add(new Block(null, font.split(organTooltip(o, st).copy().withStyle(organColorFmt(st)), DETAIL_W - 4), false));
                }
            }
            for (Examination.Line line : p.lines()) {
                if (!matchesTab(line.key(), tab)) continue;
                MutableComponent text = ExamText.format(line);
                ChatFormatting c = ExamText.color(line);
                blocks.add(new Block(null, font.split(text.withStyle(c), DETAIL_W - 4), line.key().equals("scan_title")));
            }
        }
        if (blocks.isEmpty()) blocks.add(new Block(null, font.split(Component.translatable("rpmedicine.exam.nothing_visible").withStyle(ChatFormatting.GRAY), DETAIL_W), false));
        List<Button> detailBtns = new ArrayList<>(removeButtons);
        if (palpateButton != null) detailBtns.add(palpateButton);
        list(g, blocks, detail, x, y, DETAIL_W, flow(detailBtns, x, DETAIL_W, top() + COLUMN_BOTTOM));
    }

    private void drawOrganDetail(GuiGraphics g, int x, Organ o) {
        int st = exam.view().organs().get(o.ordinal());
        int bar = o.ordinal() < exam.organBars().length ? exam.organBars()[o.ordinal()] : -1;
        int col = st < 0 ? 5 : st;
        int y = header(g, x, DETAIL_W, Component.translatable(o.translationKey()),
                exam.numbers() && bar >= 0 && st != 5 ? bar + "%" : "",
                bar >= 0 ? bar : 100, 100, col);
        List<Block> blocks = new ArrayList<>();
        blocks.add(new Block(null, font.split(organTooltip(o, st).copy().withStyle(organColorFmt(st)), DETAIL_W - 4), false));
        Examination.PartView pv = exam.view().parts().get(o.part.ordinal());
        for (Examination.Line line : pv.lines()) {
            String k = line.key();
            boolean relevant = k.startsWith("surgery_") || k.startsWith("next_step_")
                    || k.equals("organ_rejection") && line.args().length > 0 && line.args()[0] == o.ordinal()
                    || o == Organ.LUNGS && (k.equals("suspect_pneumothorax") || k.equals("occlusive"))
                    || (o == Organ.LIVER || o == Organ.SPLEEN || o == Organ.INTESTINES || o == Organ.KIDNEYS) && k.equals("suspect_internal")
                    || k.startsWith("@rpmedicine.word.scan_" + o.id + "_");
            if (!relevant) continue;
            blocks.add(new Block(null, font.split(ExamText.format(line).withStyle(ExamText.color(line)), DETAIL_W - 4), false));
        }
        for (Examination.Line line : exam.view().general()) {
            String k = line.key();
            boolean relevant = o == Organ.LIVER && k.equals("jaundice")
                    || (o == Organ.HEART || o == Organ.KIDNEYS) && k.equals("edema")
                    || o == Organ.INTESTINES && k.equals("abdomen_tense")
                    || o == Organ.HEART && k.startsWith("pulse")
                    || o == Organ.LUNGS && k.startsWith("breathing");
            if (!relevant) continue;
            blocks.add(new Block(null, font.split(ExamText.format(line).withStyle(ExamText.color(line)), DETAIL_W - 4), false));
        }
        List<Button> detailBtns = new ArrayList<>(removeButtons);
        if (palpateButton != null) detailBtns.add(palpateButton);
        list(g, blocks, detail, x, y, DETAIL_W, flow(detailBtns, x, DETAIL_W, top() + COLUMN_BOTTOM));
    }

    private static ChatFormatting organColorFmt(int st) {
        return switch (st) {
            case 0 -> ChatFormatting.GREEN;
            case 1 -> ChatFormatting.YELLOW;
            case 3 -> ChatFormatting.GOLD;
            case 4 -> ChatFormatting.RED;
            case 5 -> ChatFormatting.DARK_GRAY;
            default -> ChatFormatting.GRAY;
        };
    }

    private static boolean matchesTab(String k, BodyFigure.Tab tab) {
        if (tab == BodyFigure.Tab.BONES) {
            return k.startsWith("fracture") || k.equals("broken") || k.equals("chest_pain_breathing")
                    || k.equals("splint") || k.equals("fixated") || k.startsWith("dislocation")
                    || k.equals("joint_deformed") || k.equals("old_fracture") || k.equals("old_dislocation")
                    || k.startsWith("surgery_") || k.startsWith("next_step_")
                    || k.startsWith("stump") || k.equals("part_gone") || k.startsWith("prosthesis_")
                    || k.equals("bullet_inside") || k.equals("fragments_inside")
                    || k.equals("scan_title") || k.startsWith("@rpmedicine.word.scan_fracture")
                    || k.equals("@rpmedicine.word.scan_rib_fracture") || k.equals("@rpmedicine.word.scan_no_fracture")
                    || k.equals("@rpmedicine.word.scan_dislocation") || k.startsWith("@rpmedicine.word.scan_bullets")
                    || k.startsWith("@rpmedicine.word.scan_fragments") || k.equals("@rpmedicine.word.scan_no_foreign");
        }
        if (tab == BodyFigure.Tab.ORGANS) {
            return k.startsWith("surgery_") || k.startsWith("next_step_")
                    || k.equals("organ_rejection") || k.equals("suspect_internal") || k.equals("suspect_pneumothorax")
                    || k.equals("occlusive") || k.equals("bullet_inside") || k.equals("fragments_inside")
                    || k.equals("scan_title") || k.equals("@rpmedicine.word.scan_internal_bleeding")
                    || k.equals("@rpmedicine.word.scan_no_internal") || k.equals("@rpmedicine.word.scan_organs_ok")
                    || k.startsWith("@rpmedicine.word.scan_heart") || k.startsWith("@rpmedicine.word.scan_lungs")
                    || k.startsWith("@rpmedicine.word.scan_liver") || k.startsWith("@rpmedicine.word.scan_kidneys")
                    || k.startsWith("@rpmedicine.word.scan_intestines") || k.startsWith("@rpmedicine.word.scan_spleen")
                    || k.startsWith("@rpmedicine.word.scan_brain") || k.startsWith("@rpmedicine.word.scan_bullets")
                    || k.startsWith("@rpmedicine.word.scan_fragments") || k.equals("@rpmedicine.word.scan_no_foreign");
        }
        return true;
    }

    private void drawGeneral(GuiGraphics g) {
        int x = left() + GENERAL_X;
        int value = exam.overall(), max = Math.max(1, exam.overallMax());
        // Цвет — от максимума: зажившее тело со шрамами зелёное (П11).
        int rel = value * 100 / max;
        int y = header(g, x, GENERAL_W, Component.translatable("rpmedicine.panel.general"), exam.numbers() ? value + "%" : "",
                value, max, rel >= 80 ? 0 : rel >= 60 ? 1 : rel >= 40 ? 2 : rel >= 20 ? 3 : 4);
        List<Block> blocks = new ArrayList<>();
        for (Examination.Line line : exam.view().general())
            blocks.add(new Block(null, font.split(ExamText.format(line).withStyle(ExamText.color(line)), GENERAL_W - 4), line.key().equals("forensic_title")));
        if (blocks.isEmpty()) blocks.add(new Block(null, font.split(Component.translatable("rpmedicine.panel.nothing_wrong").withStyle(ChatFormatting.GRAY), GENERAL_W - 4), false));
        List<FormattedCharSequence> why = new ArrayList<>();
        why.addAll(causes("rpmedicine.panel.slows", exam.view().slow()));
        why.addAll(causes("rpmedicine.panel.spoils_aim", exam.view().aim()));
        if (!why.isEmpty()) {
            why.addAll(0, font.split(Component.translatable("rpmedicine.panel.hinders").withStyle(s -> s.withColor(YELLOW)), GENERAL_W - 4));
            blocks.add(new Block(null, why, true));
        }
        list(g, blocks, general, x, y, GENERAL_W, flow(List.of(searchButton, dripButton, tubeButton, airwayButton, restrainButton, corpseButton), x, GENERAL_W, top() + COLUMN_BOTTOM));
    }

    /** «Замедляет: перелом правой ноги, боль». */
    private List<FormattedCharSequence> causes(String title, List<String> keys) {
        if (keys.isEmpty()) return List.of();
        MutableComponent c = Component.empty();
        for (int i = 0; i < keys.size(); i++) {
            if (i > 0) c.append(", ");
            c.append(Component.translatable("rpmedicine.hinder." + keys.get(i)));
        }
        return font.split(Component.translatable(title, c.withStyle(s -> s.withColor(GREY))), GENERAL_W - 4);
    }

    private void list(GuiGraphics g, List<Block> blocks, Scroll scroll, int x, int y, int w, int bottom) {
        int total = 0;
        for (Block b : blocks) total += b.height();
        int h = bottom - y;
        scroll.max = Math.max(0, total - h);
        scroll.at = Math.min(scroll.at, scroll.max);
        g.enableScissor(x, y, x + w, bottom);
        int cy = y - scroll.at;
        for (Block b : blocks) {
            int bh = b.height();
            if (cy + bh > y && cy < bottom) {
                int ty = cy, tx = x;
                if (b.mark != null) {
                    g.fill(x, cy, x + w - 4, cy + bh - 2, 0xFF1B2227);
                    BodyFigure.icon(g, b.mark, x + 8, cy + 7);
                    tx = x + 17;
                    ty += 2;
                }
                if (b.rule) {
                    g.fill(x, cy + 2, x + w - 4, cy + 3, 0xFF2A3237);
                    ty += 6;
                }
                for (FormattedCharSequence r : b.rows) {
                    g.drawString(font, r, tx, ty, 0xFFFFFF);
                    ty += LINE;
                }
            }
            cy += bh;
        }
        g.disableScissor();
        // Не влезло — полоска у края: листает колёсико мыши.
        if (scroll.max > 0) {
            int bar = Math.max(8, h * h / total), by = y + (h - bar) * scroll.at / scroll.max;
            g.fill(x + w - 2, y, x + w, bottom, 0xFF1B2227);
            g.fill(x + w - 2, by, x + w, by + bar, 0xFF6A747A);
        }
    }

    // ------------------------------------------------------------------ подсказка и предметы

    /** Строка над предметами: сообщение сервера, что перетаскивается или подсказка. */
    private void drawHint(GuiGraphics g, ItemStack dragged) {
        int x = left() + DETAIL_X, y = top() + HINT_Y, w = W - DETAIL_X - 8;
        Component msg = ClientState.recentOverlay();
        if (msg != null) {
            List<FormattedCharSequence> rows = font.split(msg, w);
            // Длинное сообщение растёт вверх поверх колонок.
            if (rows.size() > 1) g.fill(x - 2, y - (rows.size() - 1) * LINE - 2, x + w + 2, y + LINE, 0xFF101418);
            for (int i = 0; i < rows.size(); i++) g.drawString(font, rows.get(i), x, y - (rows.size() - 1 - i) * LINE, 0xFFFF55);
        } else if (!dragged.isEmpty()) {
            g.drawString(font, fit(dragged.getHoverName(), w), x, y, 0xC8D0D4);
        } else if (!medicalItems().isEmpty()) {
            g.drawString(font, fit(Component.translatable("rpmedicine.panel.drag_hint"), w), x, y, 0x7B868B);
        }
    }

    @Nullable
    private BodyPart partAt(double mx, double my) {
        double x = mx - left() - BODY_X, y = my - top() - BODY_Y;
        return x < 0 || y < 0 || x >= BodyFigure.W || y >= BodyFigure.H ? null : BodyPainter.partAt(x, y);
    }

    @Nullable
    private Organ organAt(double mx, double my) {
        double x = mx - left() - BODY_X, y = my - top() - BODY_Y;
        return x < 0 || y < 0 || x >= BodyFigure.W || y >= BodyFigure.H ? null : BodyPainter.organAt(x, y);
    }

    private static Component organTooltip(Organ o, int state) {
        String key = switch (state) {
            case 0 -> "rpmedicine.panel.organ_ok";
            case 1 -> "rpmedicine.panel.organ_bruise";
            case 3 -> "rpmedicine.panel.organ_damage";
            case 4 -> "rpmedicine.panel.organ_severe";
            case 5 -> "rpmedicine.panel.organ_missing";
            default -> "rpmedicine.panel.organ_unknown";
        };
        return Component.translatable(key, Component.translatable(o.translationKey()));
    }

    /**
     * Медпредмет в панели: одна ячейка на одинаковые предметы с общим количеством (замечание 46),
     * включая содержимое аптечек и подсумков (замечание 47). {@code ref} — слот инвентаря или
     * {@link #CONTAINER_REF} + слот_контейнера × 100 + ячейка внутри.
     */
    private record PanelItem(ItemStack stack, int count, int ref) {}

    public static final int CONTAINER_REF = 10000;

    private List<PanelItem> medicalItems() {
        List<PanelItem> out = new ArrayList<>();
        Inventory inv = minecraft.player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (s.isEmpty()) continue;
            if (s.getItem() instanceof MedicalContainerItem) {
                var tag = s.getTag();
                if (tag != null && tag.contains("Inventory")) {
                    var items = tag.getCompound("Inventory").getList("Items", Tag.TAG_COMPOUND);
                    for (int k = 0; k < items.size(); k++) {
                        var it = items.getCompound(k);
                        ItemStack inner = ItemStack.of(it);
                        if (!inner.isEmpty()) add(out, inner, CONTAINER_REF + i * 100 + it.getInt("Slot"));
                    }
                }
                continue;
            }
            if (s.is(MedicalContainerMenu.MEDICAL_ITEMS)) add(out, s, i);
        }
        return out;
    }

    private static void add(List<PanelItem> out, ItemStack s, int ref) {
        for (int k = 0; k < out.size(); k++) {
            PanelItem e = out.get(k);
            if (ItemStack.isSameItemSameTags(e.stack(), s)) {
                // Предпочитаем слот инвентаря: из него быстрее.
                int r = e.ref() < CONTAINER_REF ? e.ref() : ref;
                out.set(k, new PanelItem(e.stack(), e.count() + s.getCount(), r));
                return;
            }
        }
        out.add(new PanelItem(s.copy(), s.getCount(), ref));
    }

    private ItemStack stackOf(int ref) {
        for (PanelItem it : medicalItems()) if (it.ref() == ref) return it.stack();
        return ItemStack.EMPTY;
    }

    private int itemsX() {
        return left() + DETAIL_X + 1;
    }

    private int itemsY() {
        return top() + ITEMS_Y;
    }

    private static final int MAX_ITEMS = 15;
    /** Прокрутка ряда предметов колёсиком (замечание 45). */
    private int itemScroll;

    private void drawItems(GuiGraphics g) {
        List<PanelItem> items = medicalItems();
        itemScroll = Math.max(0, Math.min(itemScroll, items.size() - MAX_ITEMS));
        int x = itemsX();
        for (int i = 0; i < MAX_ITEMS && i + itemScroll < items.size(); i++) {
            PanelItem it = items.get(i + itemScroll);
            int sx = x + i * 19;
            g.fill(sx - 1, itemsY() - 1, sx + 17, itemsY() + 17, it.ref() == dragSlot ? 0xFF62758A : it.ref() >= CONTAINER_REF ? 0xFF403828 : 0xFF303840);
            if (it.ref() != dragSlot) {
                g.renderItem(it.stack(), sx, itemsY());
                g.renderItemDecorations(font, it.stack(), sx, itemsY(), it.count() > 1 ? String.valueOf(it.count()) : null);
            }
        }
        // Стрелки прокрутки.
        if (itemScroll > 0) g.drawString(font, "◀", x - 9, itemsY() + 4, 0xC0C0C0);
        if (itemScroll + MAX_ITEMS < items.size()) g.drawString(font, "▶", x + MAX_ITEMS * 19, itemsY() + 4, 0xC0C0C0);
    }

    private int itemAt(double mx, double my) {
        List<PanelItem> items = medicalItems();
        for (int i = 0; i < MAX_ITEMS && i + itemScroll < items.size(); i++) {
            int sx = itemsX() + i * 19;
            if (mx >= sx && mx < sx + 16 && my >= itemsY() && my < itemsY() + 16) return items.get(i + itemScroll).ref();
        }
        return -1;
    }

    /** Предмет под курсором при перетаскивании (для иконки у мыши). */
    private ItemStack dragStack() {
        return stackOf(dragSlot);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        double x = mx - left(), y = my - top();
        if (y >= ITEMS_Y - 2 && y < ITEMS_Y + 18) {
            itemScroll = Math.max(0, itemScroll - (int) Math.signum(delta));
            return true;
        }
        if (y >= COLUMN_Y && y < COLUMN_BOTTOM && x >= DETAIL_X && x < W) {
            (x < GENERAL_X - 4 ? detail : general).by(delta);
            return true;
        }
        return super.mouseScrolled(mx, my, delta);
    }

    private void select(BodyPart p) {
        if (p != selected || selectedOrgan != null) detail.at = 0;
        selected = p;
        selectedOrgan = null;
        updateButtons();
    }

    private void selectOrgan(Organ o) {
        if (o != selectedOrgan) detail.at = 0;
        selectedOrgan = o;
        selected = o.part;
        updateButtons();
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) return true;
        if (button != 0) return false;
        if (my >= top() + 5 && my < top() + 17)
            for (BodyFigure.Tab v : BodyFigure.Tab.values())
                if (mx >= tabX(v.ordinal()) && mx < tabX(v.ordinal() + 1) - 2) {
                    tab = v;
                    if (tab != BodyFigure.Tab.ORGANS && selectedOrgan != null) {
                        selectedOrgan = null;
                        detail.at = 0;
                        updateButtons();
                    }
                    return true;
                }
        if (tab == BodyFigure.Tab.ORGANS) {
            Organ o = organAt(mx, my);
            if (o != null) {
                selectOrgan(o);
                return true;
            }
        }
        BodyPart p = partAt(mx, my);
        if (p != null) {
            select(p);
            return true;
        }
        int slot = itemAt(mx, my);
        if (slot < 0) return false;
        dragSlot = slot;
        return true;
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (dragSlot >= 0 && button == 0) {
            // На вкладке «Органы» предмет, брошенный на орган, идёт в его часть тела.
            Organ o = tab == BodyFigure.Tab.ORGANS ? organAt(mx, my) : null;
            BodyPart p = o != null ? o.part : partAt(mx, my);
            if (p != null) {
                Network.sendToServer(new PanelActionPacket(targetId, PanelActionPacket.Kind.APPLY_ITEM, p, dragSlot));
                select(p);
            }
            dragSlot = -1;
            return true;
        }
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public void removed() {
        Network.sendToServer(new RequestExamPacket(targetId, false, false));
        unsubscribed = true;
        super.removed();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
