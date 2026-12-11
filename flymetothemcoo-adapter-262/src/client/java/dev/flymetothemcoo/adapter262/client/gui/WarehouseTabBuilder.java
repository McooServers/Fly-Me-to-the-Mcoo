package dev.flymetothemcoo.adapter262.client.gui;

import dev.flymetothemcoo.adapter262.client.compat.McooFlightSimCompat;
import dev.flymetothemcoo.adapter262.client.config.ClientSettings;
import dev.flymetothemcoo.adapter262.client.gui.preview.GarageGameObjectRenderer;
import dev.flymetothemcoo.adapter262.gui.GarageViewLogic;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.DefView;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.InstView;
import dev.hiore.components.ComponentContext;
import dev.hiore.components.ControlSize;
import dev.hiore.components.LiteralText;
import dev.hiore.components.OreBox;
import dev.hiore.components.OreButton;
import dev.hiore.components.OreIconButton;
import dev.hiore.components.OreModelPreview;
import dev.hiore.components.OreToggle;
import dev.hiore.layout.LayoutStyle;
import dev.hiore.theme.ButtonVariant;
import net.minecraft.resources.Identifier;

/**
 * Warehouse tab: 550×398 borderless 3D preview, five floating actions on the right edge, the
 * 205-wide management column with instance toggles, and the summon/store action row.
 */
final class WarehouseTabBuilder {
    private final VehicleGarageScreen screen;
    private final ComponentContext context;
    private final OreBox page;

    WarehouseTabBuilder(VehicleGarageScreen screen, ComponentContext context) {
        this.screen = screen;
        this.context = context;
        this.page = new OreBox(context);
        page.style().position(LayoutStyle.Position.ABSOLUTE)
                .left(0f).top(41f).width(800f).height(409f);
        build();
    }

    OreBox page() {
        return page;
    }

    private void build() {
        DefView def = screen.selectedDef();
        InstView instance = screen.selectedInstance();
        boolean favorite = def != null && GarageViewLogic.isFavorite(screen.favorites(), def.id());

        OreModelPreview preview = new OreModelPreview(context);
        preview.setChromeVisible(false);
        preview.setInteractive(true);
        preview.setAutoRotate(ClientSettings.get().previewAutoRotate());
        preview.setZoom(1.0f);
        preview.setView(-35f, 20f);
        Identifier modelId = def == null ? null : GuiItemHelper.modelId(def.id());
        if (modelId != null) {
            preview.setModel(GarageGameObjectRenderer.handleFor(modelId));
        }
        preview.setPlaceholderText(new LiteralText(
                GarageTexts.tr("flymetothemcoo.gui.warehouse.empty", "前往右上角「全部载具」解锁或制造载具")));
        place(preview, 10f, 10f, 520f, 388f);
        page.addChild(preview);

        addFloating(11f, GarageTexture.ACTION_ALL_VEHICLES, true, screen::openAllVehicles);
        addFloating(34f, GarageTexture.ACTION_STATS, true, screen::openStats);
        addFloating(57f, GarageTexture.ACTION_FAVORITES, true, screen::openFavorites);
        addFloating(103f, GarageTexture.ACTION_MAINTENANCE, true, screen::openMaintenance);
        if (def != null) {
            addFloating(383f, favorite ? GarageTexture.STAR_ON : GarageTexture.STAR_OFF, true,
                    () -> screen.toggleFavorite(def.id()));
        }

        GarageStatusPanel status = new GarageStatusPanel(context);
        boolean flightSim = def != null && "AIR".equalsIgnoreCase(def.type())
                && McooFlightSimCompat.isInstalled();
        status.setState(def, instance, flightSim);
        page.addChild(status);

        for (GarageStatusPanel.ToggleRow row : status.rows()) {
            OreToggle toggle = new OreToggle(context);
            toggle.style().position(LayoutStyle.Position.ABSOLUTE)
                    .left(638f).top(row.y() + 6f).width(28f).height(15f);
            toggle.setOn(instance != null && switch (row.toggle()) {
                case AFTERBURNER -> instance.toggles().afterburner();
                case FLIGHT_SIMULATOR -> instance.toggles().flightSimulator();
                case LOW_FUEL_ALERT -> instance.toggles().lowFuelAlert();
                case LOW_HEALTH_ALERT -> instance.toggles().lowHealthAlert();
            });
            toggle.setEnabled(instance != null);
            toggle.setOnChanged(on -> {
                if (instance != null) {
                    screen.sendToggle(instance.instanceId(), row.toggle(), on);
                }
            });
            page.addChild(toggle);
        }

        boolean canSummon = instance != null && GarageViewLogic.canSummon(instance);
        boolean canStore = instance != null && GarageViewLogic.canStore(instance);
        OreButton summon = new OreButton(context, ButtonVariant.PRIMARY, ControlSize.MD,
                new LiteralText(GarageTexts.tr("flymetothemcoo.gui.summon", "召唤载具")),
                screen::summonSelected);
        summon.setEnabled(canSummon);
        GaragePlacement.button(summon, 574f, 379f, 95f, 20f);
        page.addChild(summon);

        OreButton store = new OreButton(context, ButtonVariant.DANGER, ControlSize.MD,
                new LiteralText(GarageTexts.tr("flymetothemcoo.gui.store", "收纳载具")),
                screen::storeSelected);
        store.setEnabled(canStore);
        GaragePlacement.button(store, 681f, 379f, 95f, 20f);
        page.addChild(store);
    }

    private void addFloating(float y, String texture, boolean enabled, Runnable action) {
        OreIconButton button = new OreIconButton(context, texture, 12, action);
        button.setHitPadding(2f);
        button.setEnabled(enabled);
        if (!enabled) {
            button.update(1.0f);
        }
        button.style().position(LayoutStyle.Position.ABSOLUTE)
                .left(540f).top(y).width(12f).height(12f);
        page.addChild(button);
    }

    private static void place(dev.hiore.components.OreWidget widget, float x, float y, float w,
                              float h) {
        GaragePlacement.place(widget, x, y, w, h);
    }
}