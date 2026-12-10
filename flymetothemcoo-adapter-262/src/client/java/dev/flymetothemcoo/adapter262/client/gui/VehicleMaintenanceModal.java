package dev.flymetothemcoo.adapter262.client.gui;

import dev.flymetothemcoo.adapter262.client.net.ClientPackLangOverlay;
import dev.flymetothemcoo.adapter262.gui.GarageViewLogic;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.DefView;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.FuelView;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.GuiStatePayload;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.InstView;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.MatView;
import dev.hiore.components.ComponentContext;
import dev.hiore.components.ControlSize;
import dev.hiore.components.LiteralText;
import dev.hiore.components.OreBox;
import dev.hiore.components.OreButton;
import dev.hiore.components.OreItemSlot;
import dev.hiore.components.OreModal;
import dev.hiore.components.OreWidget;
import dev.hiore.components.OverlayManager;
import dev.hiore.components.SlotStyle;
import dev.hiore.components.platform.IRenderContext;
import dev.hiore.layout.LayoutStyle;
import dev.hiore.theme.ButtonVariant;
import dev.hiore.theme.TypeRole;
import java.util.ArrayList;
import java.util.List;

/** 320×180 maintenance modal: repair the hull, then refuel with the pack's accepted fuels. */
final class VehicleMaintenanceModal {
    private static final float WIDTH = 320f;
    private static final float HEIGHT = 180f;

    private final VehicleGarageScreen screen;
    private final ComponentContext context;
    private final OreModal modal;
    private final OreBox content;
    private final MaintenanceChrome chrome;
    private final List<OreWidget> built = new ArrayList<>();
    private final String instanceId;
    private String defId;
    private DefView def;
    private InstView instance;

    VehicleMaintenanceModal(VehicleGarageScreen screen, ComponentContext context,
                            DefView def, InstView instance) {
        this.screen = screen;
        this.context = context;
        this.def = def;
        this.instance = instance;
        this.defId = def == null ? "" : def.id();
        this.instanceId = instance == null ? "" : instance.instanceId();
        this.content = new OreBox(context);
        this.chrome = new MaintenanceChrome(context);
        content.addChild(chrome);
        this.modal = new OreModal(context,
                new LiteralText(GarageTexts.tr("flymetothemcoo.gui.maintenance.title", "载具维护")),
                content, WIDTH, HEIGHT);
        modal.setCloseOnBackdropClick(true);
        rebuild();
    }

    OreModal modal() {
        return modal;
    }

    void open() {
        modal.setOpen(true);
        screen.overlayManager().push(modal, OverlayManager.Layer.MODAL);
    }

    void close() {
        modal.setOpen(false);
        screen.overlayManager().remove(modal);
    }

    void update(GuiStatePayload state) {
        if (def == null && !defId.isBlank()) {
            def = GarageViewLogic.findDef(state.defs(), defId);
        }
        if (instanceId.isBlank()) {
            instance = null;
            rebuild();
            return;
        }
        InstView next = GarageViewLogic.findInstance(state.instances(), instanceId);
        if (next == null) {
            // Keep the modal open; a transient store refresh must not snap maintenance shut.
            instance = null;
            rebuild();
            return;
        }
        instance = next;
        def = GarageViewLogic.findDef(state.defs(), next.defId());
        if (def == null) {
            defId = next.defId();
        } else {
            defId = def.id();
        }
        rebuild();
    }

    private void rebuild() {
        for (OreWidget widget : built) {
            content.removeChild(widget);
        }
        built.clear();
        if (def == null) {
            chrome.setData(null, null);
            return;
        }
        chrome.setData(def, instance);

        float slotY = 67f;
        float slotX = 8f;
        for (MatView material : def.repairMaterials()) {
            addSlot(material, slotX, slotY);
            slotX += 29f;
            if (slotX > 140f) {
                break;
            }
        }
        OreButton repair = new OreButton(context, ButtonVariant.PRIMARY, ControlSize.MD,
                new LiteralText(GarageTexts.tr("flymetothemcoo.gui.maintenance.repair", "修复载具")),
                () -> screen.sendAction(
                        dev.flymetothemcoo.adapter262.net.VehicleProtocol.ACTION_REPAIR,
                        def.id(), instance == null ? "" : instance.instanceId(), ""));
        repair.setEnabled(GarageViewLogic.canRepair(instance, def));
        GaragePlacement.button(repair, 165f, 68f, 148f, 20f);
        content.addChild(repair);
        built.add(repair);

        slotY = 133f;
        slotX = 8f;
        for (FuelView fuel : def.fuels()) {
            addFuelSlot(fuel, slotX, slotY);
            slotX += 29f;
            if (slotX > 140f) {
                break;
            }
        }
        OreButton refuel = new OreButton(context, ButtonVariant.PRIMARY, ControlSize.MD,
                new LiteralText(GarageTexts.tr("flymetothemcoo.gui.maintenance.refuel", "加注燃料")),
                () -> screen.sendAction(
                        dev.flymetothemcoo.adapter262.net.VehicleProtocol.ACTION_REFUEL,
                        def.id(), instance == null ? "" : instance.instanceId(), ""));
        refuel.setEnabled(GarageViewLogic.canRefuel(instance, def));
        GaragePlacement.button(refuel, 165f, 134f, 148f, 20f);
        content.addChild(refuel);
        built.add(refuel);
    }

    private void addSlot(MatView material, float x, float y) {
        OreItemSlot slot = new OreItemSlot(context, SlotStyle.STANDARD_18);
        slot.setItem(GuiItemHelper.handleFor(material.itemOrTag(), material.required()));
        slot.setShowSingleCount(true);
        slot.setCountArgb(GarageViewLogic.slotCountColor(material));
        place(slot, x, y, 22f, 22f);
        content.addChild(slot);
        built.add(slot);
    }

    private void addFuelSlot(FuelView fuel, float x, float y) {
        OreItemSlot slot = new OreItemSlot(context, SlotStyle.STANDARD_18);
        slot.setItem(GuiItemHelper.handleFor(fuel.itemOrTag(), fuel.required()));
        slot.setShowSingleCount(true);
        slot.setCountArgb(GarageViewLogic.slotCountColor(fuel));
        place(slot, x, y, 22f, 22f);
        content.addChild(slot);
        built.add(slot);
    }

    private static void place(OreWidget widget, float x, float y, float w, float h) {
        widget.style().position(LayoutStyle.Position.ABSOLUTE)
                .left(x).top(y).width(w).height(h);
    }

    private static final class MaintenanceChrome extends GarageWidget {
        private DefView def;
        private InstView instance;
        private final GarageBarWidget healthBar;
        private final GarageBarWidget fuelBar;

        private MaintenanceChrome(ComponentContext context) {
            super(context);
            style().position(LayoutStyle.Position.ABSOLUTE)
                    .left(0f).top(0f).width(WIDTH).height(HEIGHT - 20f);
            healthBar = new GarageBarWidget(context, 0xFF3C8527);
            place(healthBar, 59f, 36f, 200f, 5f);
            addChild(healthBar);
            fuelBar = new GarageBarWidget(context, 0xFFE0A020);
            place(fuelBar, 59f, 102f, 200f, 5f);
            addChild(fuelBar);
        }

        private void setData(DefView def, InstView instance) {
            this.def = def;
            this.instance = instance;
            healthBar.setRatio(instance == null ? 0f
                    : GarageViewLogic.ratio(instance.health(), instance.maxHealth()));
            fuelBar.setRatio(instance == null ? 0f
                    : GarageViewLogic.ratio(instance.fuel(), instance.maxFuel()));
        }

        @Override
        public boolean contains(float x, float y) {
            return false;
        }

        @Override
        public void renderBackground(IRenderContext ctx) {
            float x = bounds().x();
            float y = bounds().y();
            if (def == null) {
                title(ctx, GarageTexts.tr("flymetothemcoo.gui.stats.no_vehicle", "暂无载具"),
                        x + 8f, y + 8f, TEXT_PRIMARY);
                return;
            }
            super.renderBackground(ctx);
            title(ctx, ClientPackLangOverlay.resolve(def.nameKey(), def.name()), x + 8f, y + 8f,
                    TEXT_PRIMARY);
            float health = instance == null ? 0f : instance.health();
            float maxHealth = instance == null ? def.maxHealth() : instance.maxHealth();
            String healthText = Math.round(health) + " / " + Math.round(maxHealth);
            text(ctx, GarageTexts.tr("flymetothemcoo.gui.maintenance.remaining_health",
                    "剩余耐久："), x + 8f, y + 34f, TypeRole.LABEL, TEXT_SECONDARY);
            text(ctx, healthText, x + 313f - textWidth(healthText, TypeRole.CAPTION), y + 34f,
                    TypeRole.CAPTION, TEXT_SECONDARY);
            text(ctx, GarageTexts.tr("flymetothemcoo.gui.maintenance.required_materials",
                    "所需材料："), x + 8f, y + 49f, TypeRole.LABEL, TEXT_SECONDARY);
            float fuel = instance == null ? 0f : instance.fuel();
            float maxFuel = instance == null ? def.fuelCapacity() : instance.maxFuel();
            String fuelText = Math.round(fuel) + " / " + Math.round(maxFuel);
            text(ctx, GarageTexts.tr("flymetothemcoo.gui.maintenance.remaining_fuel",
                    "剩余燃料："), x + 8f, y + 100f, TypeRole.LABEL, TEXT_SECONDARY);
            text(ctx, fuelText, x + 313f - textWidth(fuelText, TypeRole.CAPTION), y + 100f,
                    TypeRole.CAPTION, TEXT_SECONDARY);
            text(ctx, GarageTexts.tr("flymetothemcoo.gui.maintenance.required_fuel",
                    "所需燃料："), x + 8f, y + 115f, TypeRole.LABEL, TEXT_SECONDARY);
        }
    }
}