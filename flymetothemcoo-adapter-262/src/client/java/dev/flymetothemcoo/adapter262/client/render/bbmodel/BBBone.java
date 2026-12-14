package dev.flymetothemcoo.adapter262.client.render.bbmodel;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.flymetothemcoo.adapter262.client.render.bbmodel.BbUtil;

import java.util.LinkedList;
import java.util.List;

public class BBBone extends BBObject {
    public final List<BBObject> children = new LinkedList<>();

    public final boolean globalRotation;

    public BBBone(JsonObject element, BBModel model) {
        super(element);

        this.globalRotation = BbUtil.getBooleanElement(element, "rotation_global", false);

        JsonElement childArray = element.get("children");
        if (childArray == null || !childArray.isJsonArray()) {
            return;
        }
        childArray.getAsJsonArray().forEach(child -> {
            if (child.isJsonObject()) {
                BBObject bone = model.resolveBone(child.getAsJsonObject());
                if (bone != null) {
                    this.children.add(bone);
                }
            } else if (child.isJsonPrimitive()) {
                BBObject object = model.resolveChildReference(child.getAsString());
                if (object != null) {
                    this.children.add(object);
                }
            }
        });
    }
}
