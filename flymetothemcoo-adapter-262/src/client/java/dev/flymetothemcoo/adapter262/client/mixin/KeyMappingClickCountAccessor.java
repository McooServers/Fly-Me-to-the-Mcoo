package dev.flymetothemcoo.adapter262.client.mixin;

import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(KeyMapping.class)
public interface KeyMappingClickCountAccessor {
    @Accessor("clickCount")
    int flymetothemcoo$clickCount();

    @Accessor("clickCount")
    void flymetothemcoo$clickCount(int count);
}
