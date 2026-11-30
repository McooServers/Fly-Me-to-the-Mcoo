package dev.flymetothemcoo.adapter262.client.gui.preview;

import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 26.2 keeps the PIP submission point on a private {@code GuiGraphicsExtractor} field. HiOre
 * already relies on the same reflective access pattern for its float/string render state; this
 * accessor is the only reflective bridge in the FlyMe adapter and fails closed (no preview) when
 * the field layout changes.
 */
final class GuiRenderStateAccess {
    private static final Logger LOGGER =
            LoggerFactory.getLogger(FlyMeToTheMcoo.MOD_ID + "/model-preview");
    private static final AtomicBoolean FAILURE_LOGGED = new AtomicBoolean();

    private static Field renderStateField;
    private static Field scissorStackField;
    private static Method peekMethod;
    private static boolean resolved;

    private GuiRenderStateAccess() {
    }

    static GuiRenderState renderState(GuiGraphicsExtractor extractor) {
        resolve();
        if (renderStateField == null) {
            return null;
        }
        try {
            return (GuiRenderState) renderStateField.get(extractor);
        } catch (IllegalAccessException exception) {
            fail(exception);
            return null;
        }
    }

    static ScreenRectangle scissorArea(GuiGraphicsExtractor extractor) {
        resolve();
        if (scissorStackField == null || peekMethod == null) {
            return null;
        }
        try {
            Object stack = scissorStackField.get(extractor);
            if (stack == null) {
                return null;
            }
            return (ScreenRectangle) peekMethod.invoke(stack);
        } catch (ReflectiveOperationException exception) {
            fail(exception);
            return null;
        }
    }

    private static void resolve() {
        if (resolved) {
            return;
        }
        resolved = true;
        try {
            renderStateField = GuiGraphicsExtractor.class.getDeclaredField("guiRenderState");
            renderStateField.setAccessible(true);
        } catch (NoSuchFieldException exception) {
            fail(exception);
        }
        try {
            scissorStackField = GuiGraphicsExtractor.class.getDeclaredField("scissorStack");
            scissorStackField.setAccessible(true);
            peekMethod = scissorStackField.getType().getMethod("peek");
        } catch (NoSuchFieldException | NoSuchMethodException exception) {
            fail(exception);
        }
    }

    private static void fail(ReflectiveOperationException exception) {
        if (FAILURE_LOGGED.compareAndSet(false, true)) {
            LOGGER.warn("Could not access the 26.2 GUI render state; model previews use the placeholder",
                    exception);
        }
    }
}