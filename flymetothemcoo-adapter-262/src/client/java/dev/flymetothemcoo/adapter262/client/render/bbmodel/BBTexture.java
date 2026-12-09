package dev.flymetothemcoo.adapter262.client.render.bbmodel;

import com.google.gson.JsonObject;
import dev.flymetothemcoo.adapter262.client.render.bbmodel.BbUtil;
import dev.flymetothemcoo.core.pack.PackSecurity;
import java.util.function.Function;
import net.minecraft.resources.Identifier;

public class BBTexture {
    public static final BBTexture MISSING = new BBTexture();
    private static volatile Function<String, Identifier> dynamicTextureResolver = name -> null;

    public final String uuid;
    public final String id;
    public final String name;
    public final int width;
    public final int height;
    public final int uvWidth;
    public final int uvHeight;

    public final Identifier location;

    public BBTexture() {
        this.uuid = "";
        this.id = "";
        this.name = "";
        this.width = 16;
        this.height = 16;
        this.uvWidth = 16;
        this.uvHeight = 16;

        this.location = Identifier.withDefaultNamespace("missing");
    }

    public BBTexture(JsonObject element, Identifier identifier) {
        this.uuid = element.getAsJsonPrimitive("uuid").getAsString();
        this.id = element.getAsJsonPrimitive("id").getAsString();
        this.name = element.getAsJsonPrimitive("name").getAsString();
        this.width = BbUtil.getIntElement(element, "width", 16);
        this.height = BbUtil.getIntElement(element, "height", 16);
        this.uvWidth = BbUtil.getIntElement(element, "uv_width", 16);
        this.uvHeight = BbUtil.getIntElement(element, "uv_height", 16);

        if (this.name.contains(":")) {
            this.location = Identifier.parse(this.name);
        } else {
            this.location = Identifier.fromNamespaceAndPath(identifier.getNamespace(), "textures/entity/" + this.name);
        }
    }

    public static void setDynamicTextureResolver(Function<String, Identifier> resolver) {
        dynamicTextureResolver = resolver == null ? name -> null : resolver;
    }

    public Identifier resolveLocation() {
        if (this.name != null && !this.name.isBlank() && !this.name.contains(":")) {
            try {
                Identifier dynamic = dynamicTextureResolver.apply(PackSecurity.sanitizeFileName(this.name));
                if (dynamic != null) {
                    return dynamic;
                }
            } catch (IllegalArgumentException ignored) {
            }
        }
        return this.location;
    }
}
