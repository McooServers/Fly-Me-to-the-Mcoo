package dev.flymetothemcoo.adapter262.client.gui;

import dev.flymetothemcoo.adapter262.client.net.ClientPackLangOverlay;
import dev.flymetothemcoo.adapter262.gui.GarageViewLogic;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.DefView;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.GuiStatePayload;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.InstView;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.StatsView;
import dev.hiore.components.ComponentContext;
import dev.hiore.components.LiteralText;
import dev.hiore.components.OreBox;
import dev.hiore.components.OreModal;
import dev.hiore.components.OverlayManager;
import dev.hiore.components.platform.IRenderContext;
import dev.hiore.layout.LayoutStyle;
import dev.hiore.theme.TypeRole;

/** 320×180 per-instance statistics modal. */
final class VehicleStatsModal {
    private static final float WIDTH = 320f;
    private static final float HEIGHT = 180f;

    private final VehicleGarageScreen screen;
    private final OreModal modal;
    private final OreBox content;
    private final StatsChrome chrome;
    private final String instanceId;
    private String defId;
    private DefView def;
    private InstView instance;

    VehicleStatsModal(VehicleGarageScreen screen, ComponentContext context, DefView def,
                      InstView instance) {
        this.screen = screen;
        this.def = def;
        this.instance = instance;
        this.defId = def == null ? "" : def.id();
        this.instanceId = instance == null ? "" : instance.instanceId();
        this.content = new OreBox(context);
        this.chrome = new StatsChrome(context);
        content.addChild(chrome);
        this.modal = new OreModal(context,
                new LiteralText(GarageTexts.tr("flymetothemcoo.gui.stats.title", "载具统计")),
                content, WIDTH, HEIGHT);
        modal.setCloseOnBackdropClick(true);
        modal.setOnClose(screen::onModalClosed);
        chrome.setData(def, instance);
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
        refreshDef(state);
        if (def == null) {
            chrome.setData(null, null);
            return;
        }
        if (instanceId.isBlank()) {
            chrome.setData(def, null);
            return;
        }
        InstView next = GarageViewLogic.findInstance(state.instances(), instanceId);
        if (next == null) {
            // Keep the modal open with zeroed stats instead of snapping it shut on a refresh.
            instance = null;
            chrome.setData(def, null);
            return;
        }
        instance = next;
        def = GarageViewLogic.findDef(state.defs(), next.defId());
        if (def == null) {
            refreshDef(state);
        }
        chrome.setData(def == null ? null : def, instance);
    }

    private void refreshDef(GuiStatePayload state) {
        if (def == null && !defId.isBlank()) {
            def = GarageViewLogic.findDef(state.defs(), defId);
        }
    }

    private static final class StatsChrome extends GarageWidget {
        private DefView def;
        private InstView instance;

        private StatsChrome(ComponentContext context) {
            super(context);
            style().position(LayoutStyle.Position.ABSOLUTE)
                    .left(0f).top(0f).width(WIDTH).height(HEIGHT - 20f);
        }

        private void setData(DefView def, InstView instance) {
            this.def = def;
            this.instance = instance;
        }

        @Override
        public boolean contains(float x, float y) {
            return false;
        }

        @Override
        public void renderBackground(IRenderContext ctx) {
            float x = bounds().x();
            float y = bounds().y();
            String name = def == null
                    ? GarageTexts.tr("flymetothemcoo.gui.stats.no_vehicle", "暂无载具")
                    : ClientPackLangOverlay.resolve(def.nameKey(), def.name());
            title(ctx, name, x + 8f, y + 8f, TEXT_PRIMARY);
            rect(ctx, x + 8f, y + 26f, 304f, 1f, 0xFF2A2B2C);
            StatsView stats = instance == null
                    ? new StatsView(0.0, 0.0, 0L, 0, 0, 0) : instance.stats();
            float rowY = 34f;
            row(ctx, GarageTexts.tr("flymetothemcoo.gui.stats.distance", "累计行驶里程"),
                    formatDistance(stats.distanceTraveled()), rowY);
            row(ctx, GarageTexts.tr("flymetothemcoo.gui.stats.fuel", "累计消耗燃料"),
                    formatNumber(stats.fuelConsumed()) + " "
                            + GarageTexts.tr("flymetothemcoo.gui.stats.points", "点"), rowY + 19f);
            row(ctx, GarageTexts.tr("flymetothemcoo.gui.stats.repair_materials", "累计维修材料"),
                    stats.repairMaterialsUsed() + " "
                            + GarageTexts.tr("flymetothemcoo.gui.stats.items", "件"), rowY + 38f);
            row(ctx, GarageTexts.tr("flymetothemcoo.gui.stats.refuels", "加注次数"),
                    stats.refuelCount() + " "
                            + GarageTexts.tr("flymetothemcoo.gui.stats.times", "次"), rowY + 57f);
            row(ctx, GarageTexts.tr("flymetothemcoo.gui.stats.summons", "召唤次数"),
                    stats.summonCount() + " "
                            + GarageTexts.tr("flymetothemcoo.gui.stats.times", "次"), rowY + 76f);
            row(ctx, GarageTexts.tr("flymetothemcoo.gui.stats.repairs", "维修次数"),
                    stats.repairCount() + " "
                            + GarageTexts.tr("flymetothemcoo.gui.stats.times", "次"), rowY + 95f);
        }

        private void row(IRenderContext ctx, String label, String value, float y) {
            text(ctx, label, bounds().x() + 10f, bounds().y() + y, TypeRole.LABEL,
                    0xFFA8ACB2);
            float width = textWidth(value, TypeRole.LABEL);
            text(ctx, value, bounds().x() + 310f - width, bounds().y() + y, TypeRole.LABEL,
                    TEXT_PRIMARY);
        }

        private static String formatDistance(double value) {
            return String.format(java.util.Locale.ROOT, "%.1f ", value)
                    + GarageTexts.tr("flymetothemcoo.gui.stats.blocks", "格");
        }

        private static String formatNumber(double value) {
            return String.format(java.util.Locale.ROOT, "%.1f", value);
        }
    }
}