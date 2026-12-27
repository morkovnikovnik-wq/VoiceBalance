package ru.don4ara.voicewheel.mixin;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.options.controls.KeyBindsList;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import ru.don4ara.voicewheel.VoiceWheelFabric;

@Mixin(value = KeyBindsList.KeyEntry.class, remap = false)
public abstract class KeyEntryMarqueeMixin {
    @Shadow @Final private KeyMapping key;
    @Shadow @Final private Button changeButton;

    @Redirect(
            method = "extractContent",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;III)V"
            ),
            require = 0,
            remap = false
    )
    private void voicewheel$drawMarqueeLabel(
            GuiGraphicsExtractor graphics,
            Font font,
            Component text,
            int x,
            int y,
            int color
    ) {
        if (key != VoiceWheelFabric.getModifierKey() || changeButton == null || text == null) {
            graphics.text(font, text, x, y, color);
            return;
        }

        int left = x;
        int right = changeButton.getX() - 6;
        int availableWidth = right - left;
        if (availableWidth <= 0 || font.width(text) <= availableWidth) {
            graphics.text(font, text, x, y, color);
            return;
        }

        // The text is clipped strictly to its own column, never over the key button.
        String fullText = text.getString();
        int fullWidth = font.width(fullText);
        int gap = Math.max(24, font.width("   "));
        long now = System.currentTimeMillis();
        long pauseMs = 900L;
        long speedMsPerPixel = 38L;
        long travel = (long) fullWidth + gap;
        long cycle = pauseMs + travel * speedMsPerPixel;
        long phase = Math.floorMod(now, cycle);
        int offset = phase <= pauseMs ? 0 : (int) ((phase - pauseMs) / speedMsPerPixel);

        graphics.enableScissor(left, y - 1, right, y + font.lineHeight + 1);
        try {
            int drawX = left - offset;
            graphics.text(font, fullText, drawX, y, color);
            graphics.text(font, fullText, drawX + fullWidth + gap, y, color);
        } finally {
            graphics.disableScissor();
        }
    }
}
