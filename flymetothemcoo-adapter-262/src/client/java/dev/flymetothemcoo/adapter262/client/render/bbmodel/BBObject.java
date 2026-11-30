package dev.flymetothemcoo.adapter262.client.render.bbmodel;

import com.google.gson.JsonObject;
import org.joml.Vector3f;
import dev.flymetothemcoo.adapter262.client.render.bbmodel.BbUtil;

public class BBObject {
    public final String uuid;
    public final String name;

    public final Vector3f origin;
    public final Vector3f rotation;

    public final int color;

    public final boolean export;
    public final boolean visibility;

    public BBObject(JsonObject element) {
        this.uuid = element.getAsJsonPrimitive("uuid").getAsString();
        this.name = element.has("name") ? element.getAsJsonPrimitive("name").getAsString() : this.uuid;

        this.origin = BbUtil.parseVector(element, "origin");
        this.origin.mul(1.0f / 16.0f);
        this.rotation = BbUtil.parseVector(element, "rotation");
        this.rotation.mul((float) (Math.PI / 180.0));

        this.color = BbUtil.getIntElement(element, "color");

        this.export = BbUtil.getBooleanElement(element, "export", true);
        this.visibility = BbUtil.getBooleanElement(element, "visibility", true);
    }

    public String getName() {
        return name;
    }

    public int getColor() {
        return color;
    }
}
