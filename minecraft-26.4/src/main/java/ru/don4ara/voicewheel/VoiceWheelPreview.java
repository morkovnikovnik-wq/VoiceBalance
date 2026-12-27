package ru.don4ara.voicewheel;

import dev.isxander.yacl3.gui.YACLScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.resources.Identifier;

/** Compact live Steve preview placed below YACL's description area. */
public final class VoiceWheelPreview {
    private static final Identifier STEVE_TEXTURE =
            Identifier.fromNamespaceAndPath("voicewheel", "textures/gui/steve_preview.png");
    private static final int STEVE_TEXTURE_WIDTH = 256;
    private static final int STEVE_TEXTURE_HEIGHT = 512;

    private VoiceWheelPreview() {
    }

    public static void render(
            YACLScreen screen,
            GuiGraphicsExtractor graphics,
            int textSize,
            VoiceWheelConfig.TextColor textColor,
            int textOpacity,
            boolean backgroundEnabled,
            VoiceWheelConfig.BackgroundColor backgroundColor,
            int backgroundOpacity
    ) {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.font == null || screen == null || graphics == null) return;

        int width = graphics.guiWidth();
        int height = graphics.guiHeight();
        int paneLeft = width * 2 / 3;
        int paneRight = width - 8;
        int paneWidth = paneRight - paneLeft;
        if (paneWidth < 220 || height < 420) return;

        // Leave the upper-right description/search text unobstructed.
        int panelTop = Math.max(150, height / 5);
        int safeBottom = height - 108; // YACL bottom action buttons stay clear.
        int panelWidth = Math.min(330, paneWidth - 36);
        int panelHeight = Math.min(420, safeBottom - panelTop);
        if (panelHeight < 250 || panelWidth < 200) return;

        int panelLeft = paneLeft + (paneWidth - panelWidth) / 2;
        int panelRight = panelLeft + panelWidth;
        int panelBottom = panelTop + panelHeight;
        int centerX = panelLeft + panelWidth / 2;
        Font font = client.font;

        // Small centered card rather than a full-height overlay.
        graphics.fill(panelLeft, panelTop, panelRight, panelBottom, 0xA9101118);
        graphics.fill(panelLeft, panelTop, panelRight, panelTop + 1, 0x664F596C);
        graphics.fill(panelLeft, panelBottom - 1, panelRight, panelBottom, 0x664F596C);
        graphics.fill(panelLeft, panelTop, panelLeft + 1, panelBottom, 0x664F596C);
        graphics.fill(panelRight - 1, panelTop, panelRight, panelBottom, 0x664F596C);

        // Clip the whole card so it cannot cover search text or bottom controls.
        graphics.enableScissor(panelLeft + 2, panelTop + 2, panelRight - 2, panelBottom - 2);
        try {
            graphics.centeredText(
                    font,
                    ComponentText.PREVIEW,
                    centerX,
                    panelTop + 10,
                    0xFFE6E8EF
            );

            float scale = 0.5f + (clamp(textSize, 0, 100) / 100.0f) * 2.5f;
            int textRgb = textColor == null ? 0xFFFFFF : textColor.rgb();
            int textAlpha = Math.round(255.0f * clamp(textOpacity, 0, 100) / 100.0f);
            int textArgb = (textAlpha << 24) | (textRgb & 0x00FFFFFF);

            boolean showBackground = backgroundEnabled && backgroundOpacity > 0;
            int backgroundRgb = backgroundColor == null ? 0x3366CC : backgroundColor.rgb();
            int backgroundAlpha = Math.round(255.0f * clamp(backgroundOpacity, 0, 100) / 100.0f);
            int backgroundArgb = (backgroundAlpha << 24) | (backgroundRgb & 0x00FFFFFF);

            // Sample label changes with the selected appearance settings only.
            String sample = "100%";
            int baseTextWidth = font.width(sample);
            int labelY = panelTop + 52;
            graphics.pose().pushMatrix();
            try {
                graphics.pose().translate((float) centerX, (float) labelY);
                graphics.pose().scale(scale, scale);
                if (showBackground) {
                    int half = baseTextWidth / 2 + 5;
                    graphics.fill(-half, -3, half, font.lineHeight + 3, backgroundArgb);
                }
                graphics.centeredText(font, sample, 0, 0, textArgb);
            } finally {
                graphics.pose().popMatrix();
            }

            // Nickname and model are fixed and do not move when the text-size slider changes.
            graphics.centeredText(font, "Steve", centerX, panelTop + 91, 0xFFFFFFFF);

            int avatarTop = panelTop + 124;
            int avatarMaxHeight = Math.min(236, panelBottom - avatarTop - 12);
            int avatarWidth = avatarMaxHeight / 2;
            if (avatarMaxHeight > 8 && avatarWidth > 8) {
                int drawLeft = centerX - avatarWidth / 2;
                graphics.blit(
                        GuiPipeline.TEXTURED,
                        STEVE_TEXTURE,
                        drawLeft,
                        avatarTop,
                        0.0F,
                        0.0F,
                        avatarWidth,
                        avatarMaxHeight,
                        STEVE_TEXTURE_WIDTH,
                        STEVE_TEXTURE_HEIGHT,
                        STEVE_TEXTURE_WIDTH,
                        STEVE_TEXTURE_HEIGHT
                );
            }
        } finally {
            graphics.disableScissor();
        }
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static final class ComponentText {
        private static final net.minecraft.network.chat.Component PREVIEW =
                net.minecraft.network.chat.Component.translatable("config.voicewheel.preview.title");
    }
}
