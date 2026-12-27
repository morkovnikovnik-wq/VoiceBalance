package ru.don4ara.voicewheel;

import de.maxhenkel.voicechat.api.VoicechatApi;
import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.events.ClientReceiveSoundEvent;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.atomic.AtomicBoolean;

/** Registers the per-speaker PCM receive hook exposed by Simple Voice Chat. */
public final class VoiceWheelVoicechatPlugin implements VoicechatPlugin {
    private static final Logger LOGGER = LoggerFactory.getLogger("voicewheel");
    private static final AtomicBoolean ERROR_REPORTED = new AtomicBoolean();

    @Override
    public String getPluginId() {
        return "voicewheel";
    }

    @Override
    public void initialize(VoicechatApi api) {
        LOGGER.info("SimpleVoiceChatScroll audio plugin initialized; per-speaker dBFS processing is available.");
    }

    @Override
    public void registerEvents(EventRegistration registration) {
        LOGGER.info("Registering Simple Voice Chat ClientReceiveSoundEvent.EntitySound handler for automatic leveling.");
        registration.registerEvent(
                ClientReceiveSoundEvent.EntitySound.class,
                event -> {
                    try {
                        VoiceWheelAutoLevel.onReceive(event);
                    } catch (RuntimeException | LinkageError exception) {
                        if (ERROR_REPORTED.compareAndSet(false, true)) {
                            LOGGER.error("Automatic dBFS voice leveling failed while processing an audio frame. The original frame is left as-is where possible.", exception);
                        }
                    }
                },
                100
        );
    }
}
