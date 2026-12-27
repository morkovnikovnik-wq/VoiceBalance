package ru.don4ara.voicewheel;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

import java.util.UUID;

/** Renders the short-lived, configurable volume percentage above a player. */
public final class VoiceWheel {
    private VoiceWheel() {
    }

    public static int getActiveIndicatorWidth(UUID playerId) {
        Integer autoPercent = VoiceWheelAutoLevel.getDisplayPercent(playerId);
        if (autoPercent != null) {
            Minecraft client = Minecraft.getInstance();
            return client == null || client.font == null ? 0 : client.font.width(Component.literal(autoPercent + "%"));
        }
        return VoiceWheelCore.getActiveIndicatorWidth(playerId);
    }

    public static float getActiveIndicatorNameTagLift(UUID playerId) {
        if (VoiceWheelAutoLevel.getDisplayPercent(playerId) != null) return 14.0f;
        return VoiceWheelCore.getActiveIndicatorNameTagLift(playerId);
    }

    public static void submitVolumeIndicator(
            UUID playerId,
            PoseStack poseStack,
            SubmitNodeCollector collector,
            Quaternionf cameraRotation,
            double x,
            double y,
            double z
    ) {
        if (playerId == null || poseStack == null || collector == null || cameraRotation == null) return;
        if (VoiceWheelConfig.getTextOpacity() <= 0) return;

        Integer autoPercent = VoiceWheelAutoLevel.getDisplayPercent(playerId);
        Component label;
        float fade;
        if (autoPercent != null) {
            label = Component.literal(autoPercent + "%");
            fade = VoiceWheelAutoLevel.getDisplayOpacity(playerId);
        } else {
            VoiceWheelCore.VolumeMessage message = VoiceWheelCore.getMessage(playerId);
            if (message == null) return;

            long now = System.currentTimeMillis();
            fade = Math.max(0.0f, Math.min(1.0f, VoiceWheelCore.opacity(message, now)));
            if (fade <= 0.0f) return;

            String deltaText = message.text().getString().trim();
            if (deltaText.endsWith("%")) deltaText = deltaText.substring(0, deltaText.length() - 1).trim();

            final int delta;
            try {
                delta = Integer.parseInt(deltaText);
            } catch (NumberFormatException ignored) {
                return;
            }

            int percent = Math.max(0, Math.min(400, 100 + delta));
            label = Component.literal(percent + "%");
        }

        Minecraft client = Minecraft.getInstance();
        if (client == null || client.font == null) return;

        FormattedCharSequence visualText = label.getVisualOrderText();
        float centeredX = -client.font.width(visualText) / 2.0f;
        int textArgb = VoiceWheelConfig.getTextArgb(fade);
        int backgroundArgb = VoiceWheelConfig.getBackgroundArgb(fade);
        double verticalOffset = VoiceWheelCore.indicatorHeight(
                getActiveIndicatorNameTagLift(playerId) > 0.0f
        );
        float scale = 0.025f * VoiceWheelConfig.getTextScale();

        poseStack.pushPose();
        try {
            poseStack.translate(x, y + verticalOffset, z);
            // 26.3 PoseStack accepts a matrix transform rather than Quaternionf directly.
            poseStack.mulPose(new Matrix4f().rotation(cameraRotation));
            poseStack.scale(scale, -scale, scale);
            collector.submitText(
                    poseStack,
                    centeredX,
                    0.0f,
                    visualText,
                    false,
                    Font.DisplayMode.SEE_THROUGH,
                    15728880,
                    textArgb,
                    backgroundArgb,
                    0
            );
        } finally {
            poseStack.popPose();
        }
    }
}
