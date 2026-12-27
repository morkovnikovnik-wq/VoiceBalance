package ru.don4ara.voicewheel.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.don4ara.voicewheel.VoiceWheel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Mixin(AvatarRenderer.class)
public abstract class AvatarRendererMixin {
    private static final Logger VOICEWHEEL_LOGGER = LoggerFactory.getLogger("voicewheel");
    private static boolean voicewheel$renderWarningLogged;
    @Inject(method = "submitNameDisplay", at = @At("TAIL"), remap = false)
    private void voicewheel$renderVolumeIndicator(
            AvatarRenderState state,
            PoseStack poseStack,
            SubmitNodeCollector collector,
            CameraRenderState camera,
            CallbackInfo ci
    ) {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || client.player == null || state == null || camera == null) {
            return;
        }

        Entity entity = client.level.getEntity(state.id);
        if (!(entity instanceof AbstractClientPlayer target) || target == client.player) {
            return;
        }

        // The text is billboarded toward the camera and placed just above the player's head.
        double y = state.boundingBoxHeight;
        try {
            VoiceWheel.submitVolumeIndicator(
                    target.getUUID(),
                    poseStack,
                    collector,
                    camera.orientation,
                    0.0D,
                    y,
                    0.0D
            );
        } catch (RuntimeException | LinkageError error) {
            // A HUD rendering problem must never crash the client world renderer.
            if (!voicewheel$renderWarningLogged) {
                voicewheel$renderWarningLogged = true;
                VOICEWHEEL_LOGGER.error("Could not render the player volume indicator; wheel volume control remains available.", error);
            }
        }
    }
}
