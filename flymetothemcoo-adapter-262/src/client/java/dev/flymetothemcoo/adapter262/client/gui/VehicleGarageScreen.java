package dev.flymetothemcoo.adapter262.client.gui;

import dev.flymetothemcoo.adapter262.DevHooks;
import dev.flymetothemcoo.adapter262.client.config.ClientSettings;
import dev.flymetothemcoo.adapter262.client.gui.preview.FlyMeModelPreviewRenderer;
import dev.flymetothemcoo.adapter262.client.net.ClientGuiState;
import dev.flymetothemcoo.adapter262.gui.GarageViewLogic;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.DefView;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.FuelView;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.GuiStatePayload;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.InstView;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.MatView;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.StatsView;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.ToggleView;
import dev.flymetothemcoo.core.ResultCode;
import dev.flymetothemcoo.core.VehicleToggle;
import dev.hiore.adapter262.HiOreHost;
import dev.hiore.api.FitPolicy;
import dev.hiore.components.ComponentContext;
import dev.hiore.components.OreButton;
import dev.hiore.components.OreIconButton;
import dev.hiore.components.OreIcons;
import dev.hiore.components.OreSurface;
import dev.hiore.components.OreWidget;
import dev.hiore.components.OverlayManager;
import dev.hiore.components.SurfaceVariant;
import dev.hiore.components.platform.IRenderContext;
import dev.hiore.components.scene.SceneBuilder;
import dev.hiore.components.scene.SceneModel;
import dev.hiore.layout.LayoutStyle;
import dev.hiore.theme.Space;
import dev.hiore.theme.TypeRole;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Eight-screen garage shell: 800×450 CONTAIN scene, shared title/tab strip, three tab pages and
 * the modal stack (list → unlock L2, maintenance, stats) plus the HiOre cross-mod drawer.
 *
 * <p>State refreshes call {@link #updateState(GuiStatePayload)} in place; the screen and any open
 * modal are never rebuilt, so search text, selection and the overlay stack survive every response
 * from the server.</p>
 */
public final class VehicleGarageScreen extends Screen {
    private static final String MOD_SWITCHER_ID = "flymetothemcoo:garage";

    private static volatile VehicleGarageScreen last;

    private GuiStatePayload state;
    private int tab;
    private HiOreHost host;
    private GarageContext garageContext;
    private OreWidget root;
    private GarageTabBar tabBar;
    private OreWidget activePage;
    private GarageFeedbackBar feedbackBar;
    private final Map<Integer, OreWidget> pages = new HashMap<>();
    private String selectedDefId = "";
    private String selectedInstanceId = "";
    private boolean showNextResult;
    private int feedbackTicks;
    private boolean uiBuilt;

    private VehicleListModal listModal;
    private VehicleUnlockModal unlockModal;
    private VehicleMaintenanceModal maintenanceModal;
    private VehicleStatsModal statsModal;

    public VehicleGarageScreen(GuiStatePayload state, int tab) {
        super(Component.literal("Fly Me to the Mcoo"));
        this.state = state;
        this.tab = Math.max(0, Math.min(2, tab));
        ensureSelection();
    }

    public static VehicleGarageScreen demo() {
        List<DefView> defs = List.of(
                new DefView("flymetothemcoo:bamboo_hopper", "竹跃机", "AIR", 3, true, true,
                        List.of(new MatView("minecraft:bamboo", 64, 64, 0),
                                new MatView("#minecraft:planks", 8, 8, 0)),
                        List.of(new MatView("minecraft:iron_ingot", 4, 4, 0)),
                        List.of(new FuelView("minecraft:coal", 1, 4, 80f),
                                new FuelView("#minecraft:coals", 1, 4, 80f)),
                        false, "竹林里蹦出来的轻型飞行器，轻巧、灵便，适合短途巡航。",
                        12.5f, 256, 100f, 2, true),
                new DefView("flymetothemcoo:biplane", "双翼机", "AIR", 5, true, false,
                        List.of(new MatView("minecraft:bamboo", 128, 64, 0),
                                new MatView("#minecraft:planks", 16, 16, 0)),
                        List.of(new MatView("minecraft:iron_ingot", 4, 2, 0)),
                        List.of(new FuelView("minecraft:coal", 1, 0, 80f),
                                new FuelView("#minecraft:coals", 1, 0, 80f)),
                        false, "经典的双翼机，拥有更高的速度与更敏捷的俯仰响应。",
                        13.75f, 320, 120f, 1, true),
                new DefView("flymetothemcoo:glow_glider", "武装滑翔机", "AIR", 8, false, false,
                        List.of(new MatView("minecraft:glowstone_dust", 8, 8, 0),
                                new MatView("minecraft:phantom_membrane", 2, 0, 0)),
                        List.of(new MatView("minecraft:phantom_membrane", 2, 0, 0)),
                        List.of(new FuelView("minecraft:glowstone_dust", 1, 8, 40f)),
                        false, "在夜色中散发着柔和荧光的滑翔载具，等待被解锁。",
                        9.0f, 180, 80f, 1, false));
        List<InstView> instances = List.of(
                new InstView("demo-instance-bamboo", "flymetothemcoo:bamboo_hopper", "竹跃机",
                        62f, 100f, 35f, 100f, "ACTIVE",
                        new ToggleView(false, true, true, true),
                        new StatsView(1284.5, 62.0, 3L, 2, 5, 1),
                        System.currentTimeMillis() - 60_000L));
        int selectedTab = DevHooks.intValue("flymetothemcoo.garage.demo.tab", 0);
        return new VehicleGarageScreen(new GuiStatePayload("demo-0", 12, ResultCode.OK,
                "演示数据（本地）", defs, instances, List.of("flymetothemcoo:bamboo_hopper")),
                selectedTab);
    }

    public static VehicleGarageScreen last() {
        return last;
    }

    @Override
    protected void init() {
        garageContext = garageContext == null ? new GarageContext() : garageContext;
        ScreenEvents.beforeExtract(this).register((screen, extractor, mouseX, mouseY, tickDelta) ->
                garageContext.bindExtractor(extractor, tickDelta));
        SceneModel scene = SceneBuilder.create(800f, 450f)
                .padding(Space.NONE)
                .gap(Space.NONE)
                .fitPolicy(FitPolicy.CONTAIN)
                .minFitScale(0.25f)
                .maxFitScale(1.0f)
                .fitMargin(0f)
                .build();
        host = HiOreHost.mount(this, scene, garageContext.theme(),
                new FlyMeModelPreviewRenderer());
        if (!uiBuilt) {
            root = host.scene().root();
            if (root instanceof OreSurface surface) {
                surface.setVariant(SurfaceVariant.CARD);
            }
            root.style().padding(new dev.hiore.core.geom.Insets(0f, 0f, 0f, 0f)).gap(0f);
            buildUi();
            uiBuilt = true;
        }
        last = this;
    }

    private void buildUi() {
        root.addChild(new GarageChrome(garageContext.context(), "Fly Me to the Mcoo!", true));

        tabBar = new GarageTabBar(garageContext.context(), tab);
        tabBar.setOnSelect(this::switchTab);
        root.addChild(tabBar);

        activePage = buildPage(tab);
        root.addChild(activePage);

        OreIconButton menu = new OreIconButton(garageContext.context(), OreIcons.MENU, 12,
                this::openModSwitcher);
        menu.setHitPadding(2f);
        menu.style().position(LayoutStyle.Position.ABSOLUTE)
                .left(7f).top(4f).width(12f).height(12f);
        root.addChild(menu);

        OreIconButton close = new OreIconButton(garageContext.context(), OreIcons.CLOSE, 14,
                this::onClose);
        close.setHitPadding(2f);
        close.style().position(LayoutStyle.Position.ABSOLUTE)
                .left(783f).top(3f).width(14f).height(14f);
        root.addChild(close);

        feedbackBar = new GarageFeedbackBar(garageContext.context());
        feedbackBar.style().position(LayoutStyle.Position.ABSOLUTE)
                .left(280f).top(398f).width(240f).height(22f);
        root.addChild(feedbackBar);
    }

    private OreWidget buildPage(int index) {
        ComponentContext context = garageContext.context();
        return switch (index) {
            case 1 -> {
                SettingsTabBuilder settings = new SettingsTabBuilder(this, context);
                settingsPollTarget = settings;
                yield settings.page();
            }
            case 2 -> new AboutTabBuilder(context).page();
            default -> new WarehouseTabBuilder(this, context).page();
        };
    }

    private void switchTab(int next) {
        int target = Math.max(0, Math.min(2, next));
        if (root == null) {
            tab = target;
            return;
        }
        if (activePage != null) {
            root.removeChild(activePage);
        }
        pages.remove(target);
        activePage = buildPage(target);
        root.addChild(activePage);
        promoteFeedback();
        tab = target;
        tabBar.setCurrent(target);
        ClientGuiState.setTab(target);
    }

    private void promoteFeedback() {
        if (feedbackBar == null) {
            return;
        }
        root.removeChild(feedbackBar);
        root.addChild(feedbackBar);
    }

    /** Rebuilds the current tab page after a local setting change (e.g. HUD corner). */
    void refreshCurrentPage() {
        refreshPage();
    }

    /** Rebuilds only the active page; the screen, selection and modals stay untouched. */
    private void refreshPage() {
        if (root == null) {
            return;
        }
        if (activePage != null) {
            root.removeChild(activePage);
        }
        pages.clear();
        activePage = buildPage(tab);
        root.addChild(activePage);
        promoteFeedback();
    }

    public void updateState(GuiStatePayload payload) {
        if (payload == null) {
            return;
        }
        this.state = payload;
        ensureSelection();
        if (root != null) {
            refreshPage();
            if (tabBar != null) {
                tabBar.setCurrent(tab);
            }
        }
        if (listModal != null && listModal.isOpen()) {
            listModal.update(payload);
        }
        if (unlockModal != null && unlockModal.modal().isOpen()) {
            unlockModal.update(payload);
        }
        if (maintenanceModal != null && maintenanceModal.modal().isOpen()) {
            maintenanceModal.update(payload);
        }
        if (statsModal != null && statsModal.modal().isOpen()) {
            statsModal.update(payload);
        }
        if (showNextResult) {
            showNextResult = false;
            showResult(payload);
        }
    }

    private void showResult(GuiStatePayload payload) {
        if (!ClientSettings.get().actionFeedbackVisible()) {
            return;
        }
        String text = GarageTexts.tr(payload.messageKey(), payload.message());
        showFeedback(text, payload.resultCode() != ResultCode.OK);
    }

    public void showFeedback(String text, boolean error) {
        if (feedbackBar == null || text == null || text.isBlank()) {
            return;
        }
        feedbackBar.show(text, error);
        feedbackTicks = 80;
    }

    @Override
    public void tick() {
        super.tick();
        if (feedbackTicks > 0) {
            feedbackTicks--;
            if (feedbackTicks == 0 && feedbackBar != null) {
                feedbackBar.hide();
            }
        }
        if (listModal != null && listModal.isOpen()) {
            listModal.poll();
        }
        if (tab == 1) {
            // The segmented control has no callback; poll its selection for the HUD corner.
            SettingsTabBuilder builder = settingsPollTarget;
            if (builder != null) {
                builder.poll();
            }
        }
    }

    private SettingsTabBuilder settingsPollTarget;

    private void ensureSelection() {
        if (GarageViewLogic.findDef(state.defs(), selectedDefId) == null) {
            InstView first = state.instances().isEmpty() ? null : state.instances().get(0);
            selectedDefId = first != null ? first.defId()
                    : (state.defs().isEmpty() ? "" : state.defs().get(0).id());
            selectedInstanceId = first != null ? first.instanceId() : "";
        }
        InstView instance = GarageViewLogic.findInstance(state.instances(), selectedInstanceId);
        if (instance == null || !instance.defId().equals(selectedDefId)) {
            InstView match = GarageViewLogic.firstInstance(state.instances(), selectedDefId);
            selectedInstanceId = match == null ? "" : match.instanceId();
        }
    }

    public GuiStatePayload state() {
        return state;
    }

    public int experienceLevel() {
        return state.experienceLevel();
    }

    public List<String> favorites() {
        return state.favorites();
    }

    public DefView selectedDef() {
        return GarageViewLogic.findDef(state.defs(), selectedDefId);
    }

    public InstView selectedInstance() {
        InstView instance = GarageViewLogic.findInstance(state.instances(), selectedInstanceId);
        if (instance != null && instance.defId().equals(selectedDefId)) {
            return instance;
        }
        return GarageViewLogic.firstInstance(state.instances(), selectedDefId);
    }

    public OverlayManager overlayManager() {
        return host.scene().tree().overlayManager();
    }

    public void sendAction(int action, String defId, String instanceId, String itemId) {
        if (action != VehicleProtocol.ACTION_OPEN) {
            showNextResult = true;
        }
        ClientGuiState.send(action, defId == null ? "" : defId,
                instanceId == null ? "" : instanceId, itemId == null ? "" : itemId);
    }

    public void sendToggle(String instanceId, VehicleToggle toggle, boolean value) {
        showNextResult = true;
        ClientGuiState.setToggle(instanceId, toggle, value);
    }

    public void toggleFavorite(String defId) {
        if (defId == null || defId.isBlank()) {
            return;
        }
        showNextResult = true;
        ClientGuiState.setFavorite(defId, !GarageViewLogic.isFavorite(state.favorites(), defId));
    }

    public void summonSelected() {
        InstView instance = selectedInstance();
        if (instance != null) {
            sendAction(VehicleProtocol.ACTION_SUMMON, instance.defId(), instance.instanceId(), "");
        }
    }

    public void storeSelected() {
        InstView instance = selectedInstance();
        if (instance != null) {
            sendAction(VehicleProtocol.ACTION_STORE, instance.defId(), instance.instanceId(), "");
        }
    }

    public void showDefinition(String defId, String instanceId) {
        selectedDefId = defId == null ? "" : defId;
        selectedInstanceId = instanceId == null ? "" : instanceId;
        if (tab != 0) {
            tab = 0;
            ClientGuiState.setTab(0);
        }
        if (root != null) {
            refreshPage();
            tabBar.setCurrent(0);
        }
    }

    public void onListClosed() {
        // Keep the reference so a later payload can update a re-opened list, but release the
        // strongly-held card widgets through the modal's own lifecycle.
    }

    public void openAllVehicles() {
        openList(false);
    }

    public void openFavorites() {
        openList(true);
    }

    private void openList(boolean favoritesOnly) {
        listModal = new VehicleListModal(this, garageContext.context(), favoritesOnly);
        listModal.open();
    }

    public void openUnlock(DefView def) {
        if (def == null) {
            return;
        }
        if (listModal != null) {
            listModal.clearFocus();
        }
        unlockModal = new VehicleUnlockModal(this, garageContext.context(), def);
        unlockModal.open();
    }

    public void openMaintenance() {
        InstView instance = selectedInstance();
        DefView def = selectedDef();
        if (instance == null || def == null) {
            return;
        }
        maintenanceModal = new VehicleMaintenanceModal(this, garageContext.context(), def,
                instance);
        maintenanceModal.open();
    }

    public void openStats() {
        InstView instance = selectedInstance();
        DefView def = selectedDef();
        if (instance == null || def == null) {
            return;
        }
        statsModal = new VehicleStatsModal(this, garageContext.context(), def, instance);
        statsModal.open();
    }

    public void openModSwitcher() {
        if (host != null) {
            host.openModSwitcher(MOD_SWITCHER_ID);
        }
    }

    public void openModSwitcherForCapture() {
        openModSwitcher();
    }

    public void openAllVehiclesForCapture() {
        openAllVehicles();
    }

    public void openUnlockForCapture(int defIndex) {
        List<DefView> defs = GarageViewLogic.filterDefs(state.defs(), "", GarageViewLogic.FILTER_ALL);
        if (defIndex >= 0 && defIndex < defs.size()) {
            openUnlock(defs.get(defIndex));
        }
    }

    public void openMaintenanceForCapture() {
        openMaintenance();
    }

    public void openStatsForCapture() {
        openStats();
    }

    public void openFavoritesForCapture() {
        openFavorites();
    }

    public void selectTabForCapture(int index) {
        switchTab(index);
    }

    public void closeTopModalForCapture() {
        OverlayManager overlays = overlayManager();
        overlays.closeTop();
    }

    public List<OreButton> buttons() {
        List<OreButton> result = new ArrayList<>();
        if (host == null) {
            return result;
        }
        List<OreWidget> all = new ArrayList<>();
        collect(host.scene().root(), all);
        for (OreWidget overlay : overlayManager().overlays()) {
            collect(overlay, all);
        }
        for (OreWidget widget : all) {
            if (widget instanceof OreButton button) {
                result.add(button);
            }
        }
        return result;
    }

    public String clickButton(int index) {
        List<OreButton> list = buttons();
        if (index < 0 || index >= list.size()) {
            return "no-button(size=" + list.size() + ")";
        }
        OreButton button = list.get(index);
        var rect = button.bounds();
        int cx = (int) (rect.x() + rect.width() / 2f);
        int cy = (int) (rect.y() + rect.height() / 2f);
        boolean down = button.pointerDown(cx, cy);
        boolean up = down && button.pointerUp(cx, cy);
        String bounds = "[" + (int) rect.x() + "," + (int) rect.y() + ","
                + (int) rect.width() + "," + (int) rect.height() + "]";
        if (down && up) {
            return "pointer ok @[" + cx + "," + cy + "] bounds=" + bounds
                    + " enabled=" + button.isEnabled();
        }
        boolean key = button.isEnabled()
                && button.keyPressed(dev.hiore.components.KeyCodes.ENTER, 0);
        return "pointer down=" + down + " up=" + up + " bounds=" + bounds + " enabled="
                + button.isEnabled() + " -> keyactivate=" + key;
    }

    private static void collect(OreWidget widget, List<OreWidget> out) {
        out.add(widget);
        for (OreWidget child : widget.children()) {
            collect(child, out);
        }
    }

    @Override
    public void removed() {
        if (garageContext != null) {
            garageContext.unbindExtractor();
        }
        if (last == this) {
            last = null;
        }
        super.removed();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** Bottom-centre transient result banner; never steals pointer input. */
    private static final class GarageFeedbackBar extends GarageWidget {
        private String text = "";
        private boolean error;

        private GarageFeedbackBar(ComponentContext context) {
            super(context);
        }

        private void show(String text, boolean error) {
            this.text = text == null ? "" : text;
            this.error = error;
        }

        private void hide() {
            text = "";
        }

        @Override
        public boolean contains(float x, float y) {
            return false;
        }

        @Override
        public void renderBackground(IRenderContext ctx) {
            if (text == null || text.isBlank()) {
                return;
            }
            float x = bounds().x();
            float y = bounds().y();
            rect(ctx, x, y, bounds().width(), bounds().height(), 0xE0141415);
            outline(ctx, x, y, bounds().width(), bounds().height(), 1f,
                    error ? 0xFFC33636 : 0xFF3C8527);
            textCentered(ctx, text, x + bounds().width() * 0.5f, y + 5f, TypeRole.BODY,
                    error ? 0xFFFF8A8A : 0xFFE6E6E6);
        }
    }
}