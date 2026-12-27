package ru.don4ara.voicewheel;

import de.maxhenkel.voicechat.api.events.ClientReceiveSoundEvent.EntitySound;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Per-speaker automatic gain control connected to Simple Voice Chat's own
 * PlayerVolumeConfig. The audio event is used to measure RMS; the resulting
 * gain is written to the same per-player volume value adjusted by the SVC UI
 * and by the mouse-wheel function.
 */
public final class VoiceWheelAutoLevel {
    private static final Logger LOGGER = LoggerFactory.getLogger("voicewheel");

    private static final double ABSOLUTE_NOISE_FLOOR_DBFS = -60.0;
    private static final double DEAD_BAND_DB = 3.0;
    private static final double MAX_BOOST_DB = 18.0;
    private static final double MAX_ATTENUATION_DB = -30.0;
    private static final double ATTACK_SECONDS = 0.070;
    private static final double RELEASE_SECONDS = 0.500;
    private static final double FRAME_SECONDS = 0.020;
    private static final long STATE_TIMEOUT_MILLIS = 2_500L;
    private static final long DISPLAY_HOLD_MILLIS = 450L;
    private static final long DISPLAY_FADE_MILLIS = 250L;
    private static final long CLEANUP_INTERVAL_MILLIS = 1_000L;

    private static final ConcurrentMap<UUID, GainState> STATES = new ConcurrentHashMap<>();
    private static final ConcurrentMap<UUID, DisplayState> DISPLAYS = new ConcurrentHashMap<>();
    private static final AtomicLong NEXT_CLEANUP = new AtomicLong();
    private static final AtomicBoolean FIRST_AUDIO_FRAME_LOGGED = new AtomicBoolean();
    private static final AtomicBoolean FIRST_ACTIVE_FRAME_LOGGED = new AtomicBoolean();
    private static final AtomicBoolean BRIDGE_ERROR_LOGGED = new AtomicBoolean();
    private static volatile VolumeConfigBridge volumeConfig;

    private VoiceWheelAutoLevel() {
    }

    /** Called by Simple Voice Chat for each received player audio frame. */
    public static void onReceive(EntitySound event) {
        if (event == null) return;
        UUID speakerId = event.getEntityId();
        if (speakerId == null) return;

        short[] samples = event.getRawAudio();
        if (samples == null || samples.length == 0) {
            cleanupOccasionally(System.currentTimeMillis());
            return;
        }

        long now = System.currentTimeMillis();
        boolean autoEnabled = VoiceWheelConfig.isAutoLevelEnabled();
        boolean showIndicator = VoiceWheelConfig.isShowAutoVolumeIndicator();

        // The live percentage is independent of automatic leveling. Refresh it
        // on every incoming voice frame so it is visible while the player talks,
        // even when auto leveling is disabled.
        if (!autoEnabled) {
            restoreSpeaker(speakerId, true);
            if (showIndicator) {
                VolumeConfigBridge displayBridge = getVolumeConfig();
                if (displayBridge != null) {
                    try {
                        int percent = (int) Math.round(displayBridge.getVolume(speakerId) * 100.0);
                        DISPLAYS.put(speakerId, new DisplayState(percent, now));
                    } catch (RuntimeException exception) {
                        if (BRIDGE_ERROR_LOGGED.compareAndSet(false, true)) {
                            LOGGER.error("Could not read the current Simple Voice Chat player volume for the live indicator.", exception);
                        }
                    }
                }
            } else {
                DISPLAYS.remove(speakerId);
            }
            cleanupOccasionally(now);
            return;
        }

        if (!showIndicator) DISPLAYS.remove(speakerId);

        VolumeConfigBridge bridge = getVolumeConfig();
        if (bridge == null) {
            if (BRIDGE_ERROR_LOGGED.compareAndSet(false, true)) {
                LOGGER.error("Could not access Simple Voice Chat PlayerVolumeConfig. Automatic leveling is unavailable.");
            }
            return;
        }

        double sumSquares = 0.0;
        for (short sample : samples) {
            double normal = sample / 32768.0;
            sumSquares += normal * normal;
        }
        double rms = Math.sqrt(sumSquares / samples.length);
        double levelDbfs = rms <= 0.0 ? -120.0 : 20.0 * Math.log10(Math.max(rms, 1.0e-9));
        int targetLevel = VoiceWheelConfig.getAutoTargetLevel();
        int targetDbfs = VoiceWheelConfig.getAutoTargetDbfs();
        double desiredGainDb = 0.0;

        if (levelDbfs > ABSOLUTE_NOISE_FLOOR_DBFS) {
            if (levelDbfs < targetDbfs - DEAD_BAND_DB) {
                desiredGainDb = Math.min(MAX_BOOST_DB, targetDbfs - levelDbfs);
            } else if (levelDbfs > targetDbfs + DEAD_BAND_DB) {
                desiredGainDb = Math.max(MAX_ATTENUATION_DB, targetDbfs - levelDbfs);
            }
        }

        GainState state = STATES.computeIfAbsent(speakerId, id -> {
            double current = bridge.getVolume(id);
            return new GainState(current, current, 0.0, now);
        });

        synchronized (state) {
            double currentVolume = bridge.getVolume(speakerId);
            double previousMultiplier = Math.pow(10.0, state.gainDb / 20.0);
            if (Math.abs(currentVolume - state.lastAppliedVolume) > 0.015) {
                if (previousMultiplier < 0.0001) {
                    state.baseVolume = clampVolume(currentVolume);
                } else {
                    double manualDelta = currentVolume - state.lastAppliedVolume;
                    state.baseVolume = clampVolume(state.baseVolume + manualDelta / previousMultiplier);
                }
            }
            state.lastSeenMillis = now;

            if (targetLevel == 0) {
                state.gainDb = 0.0;
                if (state.lastAppliedVolume != 0.0) {
                    bridge.setVolume(speakerId, 0.0);
                    state.lastAppliedVolume = 0.0;
                }
                if (showIndicator) DISPLAYS.put(speakerId, new DisplayState(0, now));
                cleanupOccasionally(now);
                return;
            }

            double timeConstant = desiredGainDb < state.gainDb ? ATTACK_SECONDS : RELEASE_SECONDS;
            double alpha = 1.0 - Math.exp(-FRAME_SECONDS / timeConstant);
            state.gainDb += (desiredGainDb - state.gainDb) * alpha;

            double gainMultiplier = Math.pow(10.0, state.gainDb / 20.0);
            double effectiveVolume = clampVolume(state.baseVolume * gainMultiplier);
            if (Math.abs(effectiveVolume - state.lastAppliedVolume) >= 0.005) {
                bridge.setVolume(speakerId, effectiveVolume);
                state.lastAppliedVolume = effectiveVolume;
            }

            if (FIRST_ACTIVE_FRAME_LOGGED.compareAndSet(false, true)) {
                LOGGER.info("Auto leveling is connected to Simple Voice Chat player volume: measured {:.1f} dBFS, target {} dBFS, effective player volume {:.0f}%.",
                        levelDbfs, targetDbfs, effectiveVolume * 100.0);
            }

            // Refresh on every speech frame, not only when the gain changes.
            if (showIndicator) {
                DISPLAYS.put(speakerId, new DisplayState((int) Math.round(effectiveVolume * 100.0), now));
            }
        }
        cleanupOccasionally(now);
    }

    /** Keeps mouse-wheel changes as the user's manual baseline while auto gain is active. */
    public static void onManualVolumeChanged(UUID playerId) {
        if (playerId == null || !VoiceWheelConfig.isAutoLevelEnabled()) return;
        GainState state = STATES.get(playerId);
        VolumeConfigBridge bridge = getVolumeConfig();
        if (state == null || bridge == null) return;

        synchronized (state) {
            double current = bridge.getVolume(playerId);
            double manualDelta = current - state.lastAppliedVolume;
            double combinedMultiplier = Math.pow(10.0, state.gainDb / 20.0);
            if (combinedMultiplier < 0.0001) state.baseVolume = clampVolume(current);
            else state.baseVolume = clampVolume(state.baseVolume + manualDelta / combinedMultiplier);
            double gainMultiplier = Math.pow(10.0, state.gainDb / 20.0);
            double effectiveAfterManualChange = clampVolume(state.baseVolume * gainMultiplier);
            // Core's wheel handler saves the temporary effective value. Rewrite
            // the file with the new manual baseline and keep the adjusted value
            // in memory for Simple Voice Chat's live player-volume slider.
            persistBaselineAndRestoreApplied(bridge, playerId, state, effectiveAfterManualChange);
        }
    }

    /** Restores all remembered manual values when the feature is switched off. */
    public static void resetAll(boolean save) {
        VolumeConfigBridge bridge = getVolumeConfig();
        if (bridge != null) {
            for (var entry : STATES.entrySet()) {
                GainState state = entry.getValue();
                synchronized (state) {
                    double effective = clampVolume(state.baseVolume);
                    if (save) persistBaselineAndRestoreApplied(bridge, entry.getKey(), state, effective);
                    else {
                        bridge.setVolume(entry.getKey(), effective);
                        state.lastAppliedVolume = effective;
                    }
                    state.gainDb = 0.0;
                }
            }
        }
        STATES.clear();
        DISPLAYS.clear();
    }

    /** Returns the current effective Simple Voice Chat volume, e.g. 200 for 200%. */
    public static Integer getDisplayPercent(UUID playerId) {
        if (!VoiceWheelConfig.isShowAutoVolumeIndicator()) return null;
        DisplayState state = DISPLAYS.get(playerId);
        if (state == null) return null;
        long age = System.currentTimeMillis() - state.timestamp;
        if (age > DISPLAY_HOLD_MILLIS + DISPLAY_FADE_MILLIS) {
            DISPLAYS.remove(playerId, state);
            return null;
        }
        return state.percent;
    }

    public static float getDisplayOpacity(UUID playerId) {
        DisplayState state = DISPLAYS.get(playerId);
        if (state == null) return 0.0f;
        long age = System.currentTimeMillis() - state.timestamp;
        if (age <= DISPLAY_HOLD_MILLIS) return 1.0f;
        return Math.max(0.0f, 1.0f - (age - DISPLAY_HOLD_MILLIS) / (float) DISPLAY_FADE_MILLIS);
    }

    private static void updateGain(GainState state, UUID id, double desiredGainDb, long now, VolumeConfigBridge bridge) {
        synchronized (state) {
            state.lastSeenMillis = now;
            double timeConstant = desiredGainDb < state.gainDb ? ATTACK_SECONDS : RELEASE_SECONDS;
            double alpha = 1.0 - Math.exp(-FRAME_SECONDS / timeConstant);
            state.gainDb += (desiredGainDb - state.gainDb) * alpha;
            double effective = clampVolume(state.baseVolume * Math.pow(10.0, state.gainDb / 20.0));
            if (Math.abs(effective - state.lastAppliedVolume) >= 0.005) {
                bridge.setVolume(id, effective);
                state.lastAppliedVolume = effective;
            }
            if (Math.abs(state.gainDb) < 0.25) {
                bridge.setVolume(id, state.baseVolume);
                state.lastAppliedVolume = state.baseVolume;
                if (STATES.remove(id, state)) bridge.save();
            }
        }
    }

    private static void restoreSpeaker(UUID id, boolean keepDisplay) {
        GainState state = STATES.remove(id);
        VolumeConfigBridge bridge = getVolumeConfig();
        if (state != null && bridge != null) {
            synchronized (state) {
                bridge.setVolume(id, clampVolume(state.baseVolume));
            }
            bridge.save();
        }
        if (!keepDisplay) DISPLAYS.remove(id);
    }

    /** Called from the client tick so stale gains are restored even after everyone stops talking. */
    public static void tick() {
        cleanupOccasionally(System.currentTimeMillis());
    }

    private static void cleanupOccasionally(long now) {
        long next = NEXT_CLEANUP.get();
        if (now < next || !NEXT_CLEANUP.compareAndSet(next, now + CLEANUP_INTERVAL_MILLIS)) return;
        DISPLAYS.entrySet().removeIf(entry -> now - entry.getValue().timestamp > DISPLAY_HOLD_MILLIS + DISPLAY_FADE_MILLIS);
        if (STATES.isEmpty()) return;
        VolumeConfigBridge bridge = getVolumeConfig();
        if (bridge == null) return;
        boolean changed = false;
        for (var entry : STATES.entrySet()) {
            GainState state = entry.getValue();
            synchronized (state) {
                if (now - state.lastSeenMillis > STATE_TIMEOUT_MILLIS) {
                    double effective = clampVolume(state.baseVolume);
                    if (Math.abs(state.gainDb) > 0.01 || Math.abs(effective - state.lastAppliedVolume) > 0.005) {
                        state.gainDb = 0.0;
                        persistBaselineAndRestoreApplied(bridge, entry.getKey(), state, effective);
                        changed = true;
                    }
                    if (!VoiceWheelConfig.isAutoLevelEnabled()) {
                        STATES.remove(entry.getKey(), state);
                    } else {
                        state.lastSeenMillis = now;
                    }
                }
            }
        }
        // persistBaselineAndRestoreApplied already saves the unmodified per-player baseline.
    }

    private static void persistBaselineAndRestoreApplied(VolumeConfigBridge bridge, UUID id, GainState state, double liveVolume) {
        bridge.setVolume(id, state.baseVolume);
        bridge.save();
        bridge.setVolume(id, liveVolume);
        state.lastAppliedVolume = liveVolume;
    }

    private static VolumeConfigBridge getVolumeConfig() {
        VolumeConfigBridge current = volumeConfig;
        if (current != null) return current;
        synchronized (VoiceWheelAutoLevel.class) {
            if (volumeConfig != null) return volumeConfig;
            try {
                Class<?> clientClass = Class.forName("de.maxhenkel.voicechat.VoicechatClient");
                Field field = clientClass.getDeclaredField("PLAYER_VOLUME_CONFIG");
                field.setAccessible(true);
                Object config = field.get(null);
                if (config == null) return null;
                Method getVolume = config.getClass().getMethod("getVolume", Object.class);
                Method setVolume = config.getClass().getMethod("setVolume", Object.class, double.class, String[].class);
                Method save = config.getClass().getMethod("save");
                volumeConfig = new VolumeConfigBridge(config, getVolume, setVolume, save);
                LOGGER.info("Connected automatic leveling to Simple Voice Chat's per-player volume configuration.");
                return volumeConfig;
            } catch (ReflectiveOperationException | LinkageError exception) {
                if (BRIDGE_ERROR_LOGGED.compareAndSet(false, true)) {
                    LOGGER.error("Could not connect to Simple Voice Chat's per-player volume configuration.", exception);
                }
                return null;
            }
        }
    }

    private static double clampVolume(double volume) {
        if (!Double.isFinite(volume)) return 1.0;
        return Math.max(0.0, Math.min(4.0, volume));
    }

    private static final class GainState {
        private double baseVolume;
        private double lastAppliedVolume;
        private double gainDb;
        private volatile long lastSeenMillis;

        private GainState(double baseVolume, double lastAppliedVolume, double gainDb, long lastSeenMillis) {
            this.baseVolume = clampVolume(baseVolume);
            this.lastAppliedVolume = clampVolume(lastAppliedVolume);
            this.gainDb = gainDb;
            this.lastSeenMillis = lastSeenMillis;
        }
    }

    private record DisplayState(int percent, long timestamp) {
    }

    private static final class VolumeConfigBridge {
        private final Object config;
        private final Method getVolume;
        private final Method setVolume;
        private final Method save;

        private VolumeConfigBridge(Object config, Method getVolume, Method setVolume, Method save) {
            this.config = config;
            this.getVolume = getVolume;
            this.setVolume = setVolume;
            this.save = save;
        }

        synchronized double getVolume(UUID id) {
            try {
                return clampVolume(((Number) getVolume.invoke(config, id)).doubleValue());
            } catch (ReflectiveOperationException | ClassCastException exception) {
                throw new IllegalStateException("Could not read the Simple Voice Chat player volume", exception);
            }
        }

        synchronized void setVolume(UUID id, double value) {
            try {
                setVolume.invoke(config, id, clampVolume(value), new String[0]);
            } catch (ReflectiveOperationException exception) {
                throw new IllegalStateException("Could not update the Simple Voice Chat player volume", exception);
            }
        }

        synchronized void save() {
            try {
                save.invoke(config);
            } catch (ReflectiveOperationException exception) {
                throw new IllegalStateException("Could not save the Simple Voice Chat player-volume configuration", exception);
            }
        }
    }
}
