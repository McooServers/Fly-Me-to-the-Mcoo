package dev.flymetothemcoo.adapter262.client.render.bbmodel;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

public class BBMeta {
    public final String formatVersion;
    public final String modelFormat;
    public final boolean boxUv;
    public final boolean hideInFirstPerson;

    public BBMeta(JsonElement element) {
        JsonObject object = element.getAsJsonObject();
        this.formatVersion = object.get("format_version").getAsString();
        this.modelFormat = object.get("model_format").getAsString();
        this.boxUv = object.get("box_uv").getAsBoolean();
        JsonElement hide = object.get("fly_hide_in_first_person");
        this.hideInFirstPerson = hide != null && hide.isJsonPrimitive()
                && hide.getAsJsonPrimitive().isBoolean() && hide.getAsBoolean();
    }
}
