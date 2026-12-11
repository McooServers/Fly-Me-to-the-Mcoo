package dev.flymetothemcoo.adapter262.client.gui;

import dev.flymetothemcoo.adapter262.client.net.ClientPackLangOverlay;
import dev.flymetothemcoo.adapter262.gui.GarageViewLogic;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.DefView;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.GuiStatePayload;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.InstView;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.MatView;
import dev.hiore.components.ComponentContext;
import dev.hiore.components.ControlSize;
import dev.hiore.components.LabelOverflow;
import dev.hiore.components.LiteralText;
import dev.hiore.components.OreButton;
import dev.hiore.components.OreItemSlot;
import dev.hiore.components.OreLabel;
import dev.hiore.components.OreModal;
import dev.hiore.components.OreWidget;
import dev.hiore.components.OverlayManager;
import dev.hiore.components.TextAlign;
import dev.hiore.layout.LayoutStyle;
import dev.hiore.theme.ButtonVariant;
import dev.hiore.theme.ControlState;
import dev.hiore.theme.TypeRole;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.item.ItemStack;

/** 320×180 unlock modal (L2, stacked on top of the vehicle list). */
final class VehicleUnlockModal {
    private static final float WIDTH = 320f;
    private static final float HEIGHT = 180f;
    static final float MATERIAL_LEFT = 8f;
    static final float MATERIAL_TOP = 78f;
    static final float MATERIAL_PITCH = 29f;
    static final float MATERIAL_SIZE = 22f;
    static final float MATERIAL_LABEL_TOP = 60f;
    static final float UNLOCK_BUTTON_TOP = 107f;
    static final int MAX_SINGLE_ROW_MATERIALS = 10;

    private final VehicleGarageScreen screen;
    private final ComponentContext context;
    private final OreModal modal;
    private final dev.hiore.components.OreBox content;
    private final List<OreWidget> built = new ArrayList<>();
    private final List<OreItemSlot> materialSlots = new ArrayList<>();
    private final List<ItemStack> materialStacks = new ArrayList<>();
    private DefView def;

    VehicleUnlockModal(VehicleGarageScreen screen, ComponentContext context, DefView def) {
        this.screen = screen;
        this.context = context;
        this.def = def;
        this.content = new dev.hiore.components.OreBox(context);
        this.modal = new OreModal(context,
                new LiteralText(GarageTexts.tr("flymetothemcoo.gui.unlock.title", "载具解锁")),
                content, WIDTH, HEIGHT);
        modal.setCloseOnBackdropClick(true);
        modal.setOnClose(screen::onModalClosed);
        rebuild();
    }

    OreModal modal() {
        return modal;
    }

    void open() {
        modal.setViewport(new dev.hiore.core.geom.Rect2f(0f, 0f, 800f, 450f));
        modal.setOpen(true);
        modal.layoutContent();
        screen.overlayManager().push(modal, OverlayManager.Layer.MODAL);
    }

    void close() {
        modal.setOpen(false);
        screen.overlayManager().remove(modal);
    }

    void update(GuiStatePayload state) {
        DefView next = GarageViewLogic.findDef(state.defs(), def == null ? "" : def.id());
        if (next == null) {
            close();
            return;
        }
        def = next;
        rebuild();
    }

    private void rebuild() {
        for (OreWidget widget : built) {
            content.removeChild(widget);
        }
        built.clear();
        materialSlots.clear();
        materialStacks.clear();
        if (def == null) {
            return;
        }
        GarageHeading heading = new GarageHeading(context,
                ClientPackLangOverlay.resolve(def.nameKey(), def.name()), 0xFFFFFFFF);
        place(heading, 8f, 6f, 304f, 20f);
        content.addChild(heading);
        built.add(heading);
        String description = ClientPackLangOverlay.resolve(def.description());
        if (description == null || description.isBlank()) {
            description = GarageTexts.tr("flymetothemcoo.gui.no_description", "暂无简介");
        }
        wrapLabel(description, 8f, 36f, 304f, TypeRole.BODY, 2);
        add(label(GarageTexts.tr("flymetothemcoo.gui.unlock.required_materials", "所需材料："),
                8f, MATERIAL_LABEL_TOP, 120f, TypeRole.LABEL));

        // One row holds up to 10 slots; packs are rejected above that limit server-side. Never
        // wrap at five slots: the second row would be covered by the unlock button at y=107.
        int materialCount = Math.min(def.craftMaterials().size(), MAX_SINGLE_ROW_MATERIALS);
        for (int index = 0; index < materialCount; index++) {
            MatView material = def.craftMaterials().get(index);
            OreItemSlot slot = new OreItemSlot(context, dev.hiore.components.SlotStyle.STANDARD_18);
            slot.setItem(GuiItemHelper.handleFor(material.itemOrTag(), material.required()));
            slot.setShowSingleCount(true);
            slot.setCountArgb(GarageViewLogic.slotCountColor(material));
            place(slot, MATERIAL_LEFT + index * MATERIAL_PITCH, MATERIAL_TOP,
                    MATERIAL_SIZE, MATERIAL_SIZE);
            content.addChild(slot);
            built.add(slot);
            materialSlots.add(slot);
            materialStacks.add(GuiItemHelper.stackFor(material.itemOrTag()));
        }

        int experience = screen.experienceLevel();
        boolean unlocked = def.unlocked();
        OreButton unlock = new OreButton(context, ButtonVariant.SECONDARY, ControlSize.MD,
                new LiteralText(unlocked
                        ? GarageTexts.tr("flymetothemcoo.gui.unlock.unlocked", "已解锁")
                        : GarageTexts.tr("flymetothemcoo.gui.unlock.unlock", "扣除 %s 等级解锁载具")
                                .replace("%s", Integer.toString(def.researchLevels()))),
                () -> screen.sendAction(dev.flymetothemcoo.adapter262.net.VehicleProtocol.ACTION_RESEARCH,
                        def.id(), "", ""));
        unlock.setEnabled(GarageViewLogic.canUnlock(def, experience));
        GaragePlacement.button(unlock, 8f, 107f, 305f, 20f);
        content.addChild(unlock);
        built.add(unlock);

        OreButton submit = new OreButton(context, ButtonVariant.PRIMARY, ControlSize.MD,
                new LiteralText(def.submitted()
                        ? GarageTexts.tr("flymetothemcoo.gui.unlock.submitted", "材料已提交")
                        : GarageTexts.tr("flymetothemcoo.gui.unlock.submit", "提交材料")),
                () -> screen.sendAction(
                        dev.flymetothemcoo.adapter262.net.VehicleProtocol.ACTION_SUBMIT_MATERIALS,
                        def.id(), "", ""));
        submit.setEnabled(GarageViewLogic.canSubmit(def));
        GaragePlacement.button(submit, 8f, 134f, 148f, 20f);
        content.addChild(submit);
        built.add(submit);

        OreButton craft = new OreButton(context, ButtonVariant.PRIMARY, ControlSize.MD,
                new LiteralText(GarageTexts.tr("flymetothemcoo.gui.unlock.craft", "制造载具")),
                () -> screen.sendAction(
                        dev.flymetothemcoo.adapter262.net.VehicleProtocol.ACTION_CRAFT,
                        def.id(), "", ""));
        craft.setEnabled(GarageViewLogic.canCraft(def));
        GaragePlacement.button(craft, 165f, 134f, 148f, 20f);
        content.addChild(craft);
        built.add(craft);
    }

    /** Native item tooltip source for the material row; null when the pointer is elsewhere. */
    ItemStack hoveredMaterial() {
        for (int i = 0; i < materialSlots.size(); i++) {
            if (materialSlots.get(i).state() == ControlState.HOVER) {
                return materialStacks.get(i);
            }
        }
        return null;
    }

    private OreLabel label(String text, float x, float y, float width, TypeRole role) {
        OreLabel label = new OreLabel(context, new LiteralText(text), role,
                LabelOverflow.ELLIPSIS, Math.max(1, Math.round(width)));
        place(label, x, y, width, role.lineHeight());
        content.addChild(label);
        built.add(label);
        return label;
    }

    private void wrapLabel(String text, float x, float y, float width, TypeRole role,
                           int maxLines) {
        OreLabel label = new OreLabel(context, new LiteralText(text), role,
                LabelOverflow.WRAP, Math.max(1, Math.round(width)), maxLines, TextAlign.START);
        place(label, x, y, width, role.lineHeight() * maxLines);
        content.addChild(label);
        built.add(label);
    }

    private void add(OreWidget widget) {
        // label() already adds to the tree; this keeps the call site readable.
    }

    private static void place(OreWidget widget, float x, float y, float w, float h) {
        widget.style().position(LayoutStyle.Position.ABSOLUTE)
                .left(x).top(y).width(w).height(h);
    }

    /** Right edge of the last slot in the single material row. */
    static float materialSlotRightEdge(int count) {
        return MATERIAL_LEFT + Math.max(0, count - 1) * MATERIAL_PITCH + MATERIAL_SIZE;
    }

    /** Bottom edge shared by every material slot. */
    static float materialSlotBottomEdge() {
        return MATERIAL_TOP + MATERIAL_SIZE;
    }

}
