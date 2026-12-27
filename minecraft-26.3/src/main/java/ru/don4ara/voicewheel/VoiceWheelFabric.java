package ru.don4ara.voicewheel;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.Identifier;
import org.joml.Vector2i;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * User-configurable modifier key for adjusting an individual Simple Voice Chat
 * player's volume with the mouse wheel.
 */
public final class VoiceWheelFabric implements ClientModInitializer {
    private static final Logger LOGGER = LoggerFactory.getLogger("voicewheel");

    private static final KeyMapping.Category CATEGORY =
            KeyMapping.Category.register(Identifier.fromNamespaceAndPath("voicewheel", "controls"));

    private static KeyMapping modifierKey;

    @Override
    public void onInitializeClient() {
        VoiceWheelConfig.load();
        ClientTickEvents.END_CLIENT_TICK.register(client -> VoiceWheelAutoLevel.tick());
        modifierKey = KeyMappingHelper.registerKeyMapping(
                new KeyMapping(
                        "key.voicewheel.modifier",
                        InputConstants.Type.KEYBOARD,
                        InputConstants.KEY_LALT,
                        CATEGORY
                )
        );
        LOGGER.info("SimpleVoiceChatScroll 0.2.1 initialized. Configurable keyboard modifier registered in Controls (default: Left Alt).");
    }

    public static KeyMapping getModifierKey() {
        return modifierKey;
    }

    /**
     * The wheel event is intercepted only after the configured modifier is
     * down, the client is in a grabbed in-game view, a different player is
     * targeted, and Simple Voice Chat successfully updates that player's volume.
     *
     * @return true only when the volume change was applied and the vanilla
     * mouse-wheel event should therefore be cancelled.
     */
    public static boolean handleScroll(Vector2i scroll) {
        if (scroll == null || modifierKey == null || !modifierKey.isDown()) {
            return false;
        }

        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null || client.level == null) {
            return false;
        }

        // Mouse must be captured by gameplay. Menus, chat, inventory and the
        // title screen keep their regular wheel behavior.
        if (client.mouseHandler == null || !client.mouseHandler.isMouseGrabbed()) {
            return false;
        }

        if (!(client.crosshairPickEntity instanceof AbstractClientPlayer target)
                || target == client.player) {
            return false;
        }

        double amount = scroll.y != 0 ? scroll.y : -scroll.x;
        if (amount == 0.0) {
            return false;
        }

        try {
            // VoiceWheelCore writes the user's manual volume to Simple Voice Chat.
            // When automatic leveling is active, update its remembered baseline
            // so the next audio frame preserves the manual adjustment.
            boolean changed = VoiceWheelCore.handleScroll(amount);
            if (changed) {
                VoiceWheelAutoLevel.onManualVolumeChanged(target.getUUID());
            }
            return changed;
        } catch (RuntimeException | LinkageError error) {
            // Never crash Minecraft from a mouse-wheel callback. Leave the
            // original event untouched when volume adjustment could not run.
            LOGGER.error("Could not adjust Simple Voice Chat player volume; keeping vanilla scroll.", error);
            return false;
        }
    }
}
