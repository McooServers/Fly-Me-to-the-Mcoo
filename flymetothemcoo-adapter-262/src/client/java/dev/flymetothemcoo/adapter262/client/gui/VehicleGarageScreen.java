package dev.flymetothemcoo.adapter262.client.gui;

import dev.flymetothemcoo.adapter262.DevHooks;
import dev.flymetothemcoo.adapter262.client.gui.preview.BbModelPreviewHandle;
import dev.flymetothemcoo.adapter262.client.gui.preview.FlyMeModelPreviewRenderer;
import dev.flymetothemcoo.adapter262.client.hud.VehicleHudState;
import dev.flymetothemcoo.adapter262.client.net.ClientGuiState;
import dev.flymetothemcoo.adapter262.client.net.ClientModelCache;
import dev.flymetothemcoo.adapter262.client.net.ClientPackLangOverlay;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.DefView;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.FuelView;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.GuiStatePayload;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.InstView;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.MatView;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.StatsView;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.ToggleView;
import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import dev.flymetothemcoo.core.ResultCode;
import dev.hiore.adapter262.HiOreHost;
import dev.hiore.api.SceneSize;
import dev.hiore.components.Orientation;
import dev.hiore.components.OreTabs;
import dev.hiore.components.OreTextField;
import dev.hiore.components.OreWidget;
import dev.hiore.components.scene.SceneBuilder;
import dev.hiore.components.scene.SceneModel;
import dev.hiore.components.ControlSize;
import dev.hiore.components.ProgressStyle;
import dev.hiore.theme.ButtonVariant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

public final class VehicleGarageScreen extends Screen {
    private static final String[] TAB_LABELS = {"仓库", "研发", "设置"};

    private final GuiStatePayload state;
    private final int tab;
    private HiOreHost host;
    private OreTextField searchField;

    public VehicleGarageScreen(GuiStatePayload state, int tab) {
        super(Component.literal("Fly Me to the Mcoo"));
        this.state = state;
        this.tab = tab < 0 || tab >= TAB_LABELS.length ? 0 : tab;
    }

    public static VehicleGarageScreen demo() {
        List<DefView> defs = List.of(
                new DefView("flymetothemcoo:bamboo_hopper", "Bamboo Hopper", "AIR", 3, false, false,
                        List.of(new MatView("minecraft:bamboo", 64, 0, 0)),
                        List.of(new MatView("minecraft:bamboo", 16, 0, 0)),
                        List.of(new FuelView("minecraft:coal", 1, 0, 80f)), false),
                new DefView("flymetothemcoo:biplane", "Biplane", "AIR", 5, true, true,
                        List.of(new MatView("minecraft:bamboo", 128, 128, 128),
                                new MatView("#minecraft:planks", 8, 8, 0)),
                        List.of(new MatView("minecraft:iron_ingot", 4, 4, 0)),
                        List.of(new FuelView("minecraft:coal", 1, 4, 80f),
                                new FuelView("#minecraft:coals", 1, 4, 80f)), true));
        List<InstView> instances = List.of(
                new InstView(java.util.UUID.randomUUID().toString(), "flymetothemcoo:bamboo_hopper",
                        "Bamboo Hopper", 80f, 100f, 40f, 100f, "ACTIVE",
                        new ToggleView(false, false, true, true),
                        new StatsView(0.0, 0.0, 0L, 0, 0, 0), 0L));
        int tab = DevHooks.intValue("flymetothemcoo.garage.demo.tab", 0);
        return new VehicleGarageScreen(new GuiStatePayload("demo-0", 12, ResultCode.OK,
                "演示数据（本地）", defs, instances, List.of()), tab);
    }

    private static volatile VehicleGarageScreen last;

    @Override
    protected void init() {
        if (host != null) {
            return;
        }
        host = HiOreHost.mount(this, buildScene(), new FlyMeModelPreviewRenderer());
        attach();
        last = this;
    }

    public static VehicleGarageScreen last() {
        return last;
    }

    public java.util.List<dev.hiore.components.OreButton> buttons() {
        java.util.List<dev.hiore.components.OreButton> out = new ArrayList<>();
        if (host == null) {
            return out;
        }
        java.util.List<OreWidget> all = new ArrayList<>();
        collect(host.scene().root(), all);
        for (OreWidget widget : all) {
            if (widget instanceof dev.hiore.components.OreButton button) {
                out.add(button);
            }
        }
        return out;
    }

    public String clickButton(int index) {
        java.util.List<dev.hiore.components.OreButton> list = buttons();
        if (index < 0 || index >= list.size()) {
            return "no-button(size=" + list.size() + ")";
        }
        dev.hiore.components.OreButton button = list.get(index);
        var rect = button.bounds();
        int cx = (int) (rect.x() + rect.width() / 2f);
        int cy = (int) (rect.y() + rect.height() / 2f);
        boolean down = button.pointerDown(cx, cy);
        boolean up = down && button.pointerUp(cx, cy);
        String bounds = "[" + (int) rect.x() + "," + (int) rect.y() + "," + (int) rect.width()
                + "," + (int) rect.height() + "]";
        if (down && up) {
            return "pointer ok @[" + cx + "," + cy + "] bounds=" + bounds + " enabled=" + button.isEnabled();
        }
        boolean key = button.isEnabled()
                && button.keyPressed(dev.hiore.components.KeyCodes.ENTER, 0);
        return "pointer down=" + down + " up=" + up + " bounds=" + bounds + " enabled="
                + button.isEnabled() + " -> keyactivate=" + key;
    }

    private SceneModel buildScene() {
        SceneBuilder root = SceneBuilder.create(SceneSize.MEDIUM);
        root.label("Fly Me to the Mcoo!");
        root.row(SceneBuilder.column()
                .button("关闭 ×", ButtonVariant.SECONDARY, ControlSize.SM, this::onClose));
        root.tabs(Orientation.HORIZONTAL, TAB_LABELS);
        switch (tab) {
            case 1 -> buildResearch(root);
            case 2 -> buildSettings(root);
            default -> buildWarehouse(root);
        }
        return root.build();
    }

    private void buildSearch(SceneBuilder root) {
        root.textField(ClientGuiState.search());
        root.row(SceneBuilder.column()
                .button("搜索", ButtonVariant.SECONDARY, ControlSize.SM, () -> {
                    if (searchField != null) {
                        ClientGuiState.setSearch(searchField.text());
                    }
                    rebuild(tab);
                }));
    }

    private void buildWarehouse(SceneBuilder root) {
        buildSearch(root);
        List<InstView> instances = filterInstances(state.instances());
        if (instances.isEmpty()) {
            root.label("暂无匹配载具。前往「研发」页解锁并制造。");
        } else {
            root.modelPreview(BbModelPreviewHandle.load(modelFor(instances.get(0).defId())), false);
            for (InstView instance : instances) {
                root.divider(Orientation.HORIZONTAL);
                root.label(ClientPackLangOverlay.resolve(instance.name()) + "  耐久 " + Math.round(instance.health()) + "/"
                        + Math.round(instance.maxHealth()) + "  燃料 " + Math.round(instance.fuel()) + "/"
                        + Math.round(instance.maxFuel()) + "  [" + instance.state() + "]");
                SceneBuilder actions = SceneBuilder.column();
                actions.button("维修", ButtonVariant.SECONDARY, ControlSize.SM, () ->
                        ClientGuiState.send(VehicleProtocol.ACTION_REPAIR, instance.defId(),
                                instance.instanceId(), ""));
                actions.button("召唤", ButtonVariant.PRIMARY, ControlSize.SM, () ->
                        ClientGuiState.send(VehicleProtocol.ACTION_SUMMON, instance.defId(),
                                instance.instanceId(), ""));
                actions.button("收纳", ButtonVariant.SECONDARY, ControlSize.SM, () ->
                        ClientGuiState.send(VehicleProtocol.ACTION_STORE, instance.defId(),
                                instance.instanceId(), ""));
                actions.button("加注燃料", ButtonVariant.SECONDARY, ControlSize.SM, () ->
                        ClientGuiState.send(VehicleProtocol.ACTION_REFUEL, instance.defId(),
                                instance.instanceId(), ""));
                root.row(actions);
            }
        }
    }

    private void buildResearch(SceneBuilder root) {
        buildSearch(root);
        root.label("经验等级：" + state.experienceLevel());
        List<DefView> defs = filterDefs(state.defs());
        if (defs.isEmpty()) {
            root.label("暂无匹配载具定义。");
        }
        for (DefView def : defs) {
            root.divider(Orientation.HORIZONTAL);
            root.label(ClientPackLangOverlay.resolve(def.name()) + "  [" + def.type() + "]");
            if (!def.unlocked()) {
                root.label("消耗 " + def.researchLevels() + " 等级解锁");
                root.button("解锁 " + ClientPackLangOverlay.resolve(def.name()), ButtonVariant.PRIMARY, ControlSize.SM, () ->
                        ClientGuiState.send(VehicleProtocol.ACTION_RESEARCH, def.id(), "", ""));
                continue;
            }
            for (MatView material : def.craftMaterials()) {
                int have = Math.min(material.required(), material.submitted() + material.available());
                root.label((material.satisfied() ? "✔ " : "✘ ") + shortId(material.itemOrTag())
                        + "  " + have + "/" + material.required()
                        + (material.submitted() > 0 ? "（已提交 " + material.submitted() + "）" : ""));
            }
            boolean canSubmit = !def.submitted() && def.materialsAvailable();
            root.button(def.submitted() ? "材料已提交" : "提交材料", canSubmit, () ->
                    ClientGuiState.send(VehicleProtocol.ACTION_SUBMIT_MATERIALS, def.id(), "", ""));
            root.progressBar(ProgressStyle.CONTINUOUS, craftProgress(def));
            root.button("制造 " + ClientPackLangOverlay.resolve(def.name())
                            + (def.craftable() ? "" : "（条件未满足）"),
                    def.craftable(), () -> ClientGuiState.send(VehicleProtocol.ACTION_CRAFT, def.id(), "", ""));
            if (!def.repairMaterials().isEmpty()) {
                root.label("维修材料：");
                for (MatView material : def.repairMaterials()) {
                    root.label((material.satisfied() ? "✔ " : "✘ ") + shortId(material.itemOrTag())
                            + "  " + material.available() + "/" + material.required());
                }
            }
            if (!def.fuels().isEmpty()) {
                root.label("燃料：");
                for (FuelView fuel : def.fuels()) {
                    String value = fuel.fuelValue() > 0f ? " +" + Math.round(fuel.fuelValue()) : "";
                    root.label((fuel.satisfied() ? "✔ " : "✘ ") + shortId(fuel.itemOrTag())
                            + "  " + fuel.available() + "/" + fuel.required() + value);
                }
            }
        }
    }

    private void buildSettings(SceneBuilder root) {
        root.label("HUD 四角位置");
        SceneBuilder hud = SceneBuilder.column();
        hud.button("左上", ButtonVariant.SECONDARY, ControlSize.SM,
                () -> VehicleHudState.setCorner(VehicleHudState.Corner.TOP_LEFT));
        hud.button("右上", ButtonVariant.SECONDARY, ControlSize.SM,
                () -> VehicleHudState.setCorner(VehicleHudState.Corner.TOP_RIGHT));
        hud.button("左下", ButtonVariant.SECONDARY, ControlSize.SM,
                () -> VehicleHudState.setCorner(VehicleHudState.Corner.BOTTOM_LEFT));
        hud.button("右下", ButtonVariant.SECONDARY, ControlSize.SM,
                () -> VehicleHudState.setCorner(VehicleHudState.Corner.BOTTOM_RIGHT));
        hud.button("关闭 HUD", ButtonVariant.SECONDARY, ControlSize.SM,
                () -> VehicleHudState.setCorner(VehicleHudState.Corner.OFF));
        root.row(hud);
        root.divider(Orientation.HORIZONTAL);
        root.label("协议版本：" + FlyMeToTheMcoo.PROTOCOL_VERSION);
        root.label("定义版本：" + ClientModelCache.version() + "  定义条目：" + ClientModelCache.size()
                + "  已缓存模型：" + ClientModelCache.modelCount());
        root.label("已拥有实例：" + state.instances().size() + "  经验等级：" + state.experienceLevel());
        root.label("最近结果：" + state.resultCode() + "  " + state.messageKey());
        if (state.message() != null && !state.message().isEmpty()) {
            root.label("最近操作：" + state.message());
        }
    }

    private void attach() {
        List<OreWidget> widgets = new ArrayList<>();
        collect(host.scene().root(), widgets);
        for (OreWidget widget : widgets) {
            if (widget instanceof OreTabs tabs) {
                tabs.setOnSelect(index -> {
                    ClientGuiState.setTab(index);
                    rebuild(index);
                });
            } else if (widget instanceof OreTextField field) {
                searchField = field;
            }
        }
    }

    private void rebuild(int nextTab) {
        Minecraft.getInstance().gui.setScreen(new VehicleGarageScreen(state, nextTab));
    }

    private List<InstView> filterInstances(List<InstView> instances) {
        String query = ClientGuiState.search().toLowerCase(Locale.ROOT);
        List<InstView> result = new ArrayList<>();
        for (InstView instance : instances) {
            if (query.isEmpty() || ClientPackLangOverlay.resolve(instance.name()).toLowerCase(Locale.ROOT).contains(query)) {
                result.add(instance);
            }
        }
        return result;
    }

    private List<DefView> filterDefs(List<DefView> defs) {
        String query = ClientGuiState.search().toLowerCase(Locale.ROOT);
        List<DefView> result = new ArrayList<>();
        for (DefView def : defs) {
            if (query.isEmpty() || ClientPackLangOverlay.resolve(def.name()).toLowerCase(Locale.ROOT).contains(query)) {
                result.add(def);
            }
        }
        return result;
    }

    private static float craftProgress(DefView def) {
        if (def.craftMaterials().isEmpty()) {
            return def.craftable() ? 1f : 0f;
        }
        int required = 0;
        int available = 0;
        for (MatView material : def.craftMaterials()) {
            required += material.required();
            available += Math.min(material.required(),
                    material.submitted() + material.available());
        }
        return required <= 0 ? 0f : Math.min(1f, (float) available / required);
    }

    private static Identifier modelFor(String definitionId) {
        String path = definitionId.contains(":") ? definitionId.substring(definitionId.indexOf(':') + 1)
                : definitionId;
        return Identifier.fromNamespaceAndPath(FlyMeToTheMcoo.MOD_ID, "objects/" + path + ".bbmodel");
    }

    private static String shortId(String itemId) {
        String bare = itemId.startsWith("#") ? itemId.substring(1) : itemId;
        return bare.contains(":") ? bare.substring(bare.indexOf(':') + 1) : bare;
    }

    private static void collect(OreWidget widget, List<OreWidget> out) {
        out.add(widget);
        for (OreWidget child : widget.children()) {
            collect(child, out);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}