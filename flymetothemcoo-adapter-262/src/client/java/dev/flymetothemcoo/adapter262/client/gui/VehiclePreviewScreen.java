package dev.flymetothemcoo.adapter262.client.gui;


import dev.flymetothemcoo.core.ProxyTags;
import dev.hiore.adapter262.Fabric26EntityHandle;
import dev.hiore.adapter262.HiOreHost;
import dev.hiore.api.SceneSize;
import dev.hiore.components.OreEntityPreview;
import dev.hiore.components.OreTabs;
import dev.hiore.components.OreWidget;

import dev.hiore.components.platform.IGameObjectRenderer.IEntityHandle;
import dev.hiore.components.scene.SceneBuilder;
import dev.hiore.components.scene.SceneModel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.happyghast.HappyGhast;

import java.util.ArrayList;
import java.util.List;

/**
 * G3 vehicle preview screen built from HiOre scenes. It uses the existing OreEntityPreview and a
 * client-side proxy entity handle, so the same ProxyModelRenderer/PIP path is exercised in GUI.
 */
public final class VehiclePreviewScreen extends Screen {
    private HiOreHost host;

    public VehiclePreviewScreen() {
        super(Component.literal("Fly Me to the Mcoo"));
    }

    @Override
    protected void init() {
        if (host != null) {
            return;
        }

        host = HiOreHost.mount(this, scene());
        attachHandles(host.scene().root());
    }

    private static SceneModel scene() {
        return SceneBuilder.create(SceneSize.MEDIUM)
                .label("Fly Me to the Mcoo")
                .tabView(OreTabs.TabPlacement.TOP,
                        List.of("Bamboo Hopper", "Biplane"),
                        List.of(
                                SceneBuilder.column()
                                        .label("Bamboo Hopper")
                                        .entityPreview()
                                        .label("Drag to rotate"),
                                SceneBuilder.column()
                                        .label("Biplane")
                                        .entityPreview()
                                        .label("Drag to rotate")))
                .build();
    }

    private void attachHandles(OreWidget root) {
        List<OreEntityPreview> previews = new ArrayList<>();
        collect(root, previews);
        if (previews.isEmpty()) {
            return;
        }
        IEntityHandle air = createHandle(true);
        IEntityHandle ground = createHandle(false);
        if (air != null) {
            previews.get(0).setEntity(air);
        }
        if (ground != null && previews.size() > 1) {
            previews.get(1).setEntity(ground);
        }
    }

    private static void collect(OreWidget widget, List<OreEntityPreview> previews) {
        if (widget instanceof OreEntityPreview preview) {
            previews.add(preview);
        }
        for (OreWidget child : widget.children()) {
            collect(child, previews);
        }
    }

    private static IEntityHandle createHandle(boolean air) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            return null;
        }
        Entity entity = air
                ? EntityTypes.HAPPY_GHAST.create(minecraft.level, EntitySpawnReason.COMMAND)
                : EntityTypes.MINECART.create(minecraft.level, EntitySpawnReason.COMMAND);
        if (entity == null) {
            return null;
        }
        if (entity instanceof HappyGhast ghast) {
            ghast.setBaby(true);
        }
        entity.setCustomName(Component.literal(ProxyTags.PROXY));
        entity.setCustomNameVisible(false);
        return new Fabric26EntityHandle(entity);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}