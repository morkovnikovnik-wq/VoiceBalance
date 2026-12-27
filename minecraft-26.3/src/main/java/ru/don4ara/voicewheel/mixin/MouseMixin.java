package ru.don4ara.voicewheel.mixin;

import net.minecraft.client.MouseHandler;
import org.joml.Vector2i;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.don4ara.voicewheel.VoiceWheelFabric;

@Mixin(MouseHandler.class)
public abstract class MouseMixin {
    @Inject(method = "onScroll", at = @At("HEAD"), cancellable = true, remap = false)
    private void voicewheel$handleMouseScroll(long window, double horizontal, double vertical, CallbackInfo ci) {
        if (horizontal == 0.0 && vertical == 0.0) {
            return;
        }

        Vector2i scroll = new Vector2i(
                (int) Math.signum(horizontal),
                (int) Math.signum(vertical)
        );

        if (VoiceWheelFabric.handleScroll(scroll)) {
            ci.cancel();
        }
    }
}
