package ru.don4ara.voicewheel;

import dev.isxander.yacl3.api.ConfigCategory;
import dev.isxander.yacl3.api.Option;
import dev.isxander.yacl3.api.OptionDescription;
import dev.isxander.yacl3.api.OptionGroup;
import dev.isxander.yacl3.api.YetAnotherConfigLib;
import dev.isxander.yacl3.api.controller.EnumControllerBuilder;
import dev.isxander.yacl3.api.controller.IntegerSliderControllerBuilder;
import dev.isxander.yacl3.api.controller.TickBoxControllerBuilder;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Builds the appearance settings shown by the Mod Menu gear button. */
public final class VoiceWheelConfigScreen {
    private VoiceWheelConfigScreen() {
    }

    public static Screen create(Screen parent) {
        Option<Integer> textSize = Option.<Integer>createBuilder()
                .name(Component.translatable("config.voicewheel.text_size"))
                .description(OptionDescription.of(Component.translatable("config.voicewheel.text_size.description")))
                .binding(20, VoiceWheelConfig::getTextSize, VoiceWheelConfig::setTextSize)
                .controller(option -> IntegerSliderControllerBuilder.create(option)
                        .range(0, 100)
                        .step(1)
                        .valueFormatter(value -> Component.literal(value + "/100")))
                .build();

        Option<VoiceWheelConfig.TextColor> textColor = Option.<VoiceWheelConfig.TextColor>createBuilder()
                .name(Component.translatable("config.voicewheel.text_color"))
                .binding(VoiceWheelConfig.TextColor.WHITE,
                        VoiceWheelConfig::getTextColor, VoiceWheelConfig::setTextColor)
                .controller(option -> EnumControllerBuilder.create(option)
                        .enumClass(VoiceWheelConfig.TextColor.class)
                        .valueFormatter(VoiceWheelConfig.TextColor::displayName))
                .build();

        Option<Integer> textOpacity = Option.<Integer>createBuilder()
                .name(Component.translatable("config.voicewheel.text_opacity"))
                .binding(100, VoiceWheelConfig::getTextOpacity, VoiceWheelConfig::setTextOpacity)
                .controller(option -> IntegerSliderControllerBuilder.create(option)
                        .range(0, 100)
                        .step(1)
                        .valueFormatter(value -> Component.literal(value + "%")))
                .build();

        Option<Boolean> backgroundEnabled = Option.<Boolean>createBuilder()
                .name(Component.translatable("config.voicewheel.background_enabled"))
                .binding(false, VoiceWheelConfig::isBackgroundEnabled, VoiceWheelConfig::setBackgroundEnabled)
                .controller(TickBoxControllerBuilder::create)
                .build();

        Option<VoiceWheelConfig.BackgroundColor> backgroundColor = Option.<VoiceWheelConfig.BackgroundColor>createBuilder()
                .name(Component.translatable("config.voicewheel.background_color"))
                .binding(VoiceWheelConfig.BackgroundColor.BLUE,
                        VoiceWheelConfig::getBackgroundColor, VoiceWheelConfig::setBackgroundColor)
                .controller(option -> EnumControllerBuilder.create(option)
                        .enumClass(VoiceWheelConfig.BackgroundColor.class)
                        .valueFormatter(VoiceWheelConfig.BackgroundColor::displayName))
                .build();

        Option<Integer> backgroundOpacity = Option.<Integer>createBuilder()
                .name(Component.translatable("config.voicewheel.background_opacity"))
                .binding(35, VoiceWheelConfig::getBackgroundOpacity, VoiceWheelConfig::setBackgroundOpacity)
                .controller(option -> IntegerSliderControllerBuilder.create(option)
                        .range(0, 100)
                        .step(1)
                        .valueFormatter(value -> Component.literal(value + "%")))
                .build();

        Option<Boolean> autoLevelEnabled = Option.<Boolean>createBuilder()
                .name(Component.translatable("config.voicewheel.auto.enabled"))
                .description(OptionDescription.of(Component.translatable("config.voicewheel.auto.enabled.description")))
                .binding(false, VoiceWheelConfig::isAutoLevelEnabled, VoiceWheelConfig::setAutoLevelEnabled)
                .controller(TickBoxControllerBuilder::create)
                .build();

        Option<Integer> autoTargetLevel = Option.<Integer>createBuilder()
                .name(Component.translatable("config.voicewheel.auto.target"))
                .description(OptionDescription.of(Component.translatable("config.voicewheel.auto.target.description")))
                .binding(50, VoiceWheelConfig::getAutoTargetLevel, VoiceWheelConfig::setAutoTargetLevel)
                .controller(option -> IntegerSliderControllerBuilder.create(option)
                        .range(0, 100)
                        .step(1)
                        .valueFormatter(value -> Component.literal(value + "/100")))
                .build();

        Option<Boolean> showAutoVolumeIndicator = Option.<Boolean>createBuilder()
                .name(Component.translatable("config.voicewheel.auto.show_indicator"))
                .description(OptionDescription.of(Component.translatable("config.voicewheel.auto.show_indicator.description")))
                .binding(true, VoiceWheelConfig::isShowAutoVolumeIndicator, VoiceWheelConfig::setShowAutoVolumeIndicator)
                .controller(TickBoxControllerBuilder::create)
                .build();

        OptionGroup appearance = OptionGroup.createBuilder()
                .name(Component.translatable("config.voicewheel.category.appearance"))
                .collapsed(false)
                .option(textSize)
                .option(textColor)
                .option(textOpacity)
                .option(backgroundEnabled)
                .option(backgroundColor)
                .option(backgroundOpacity)
                .build();

        // The activation switch is the first control inside the auto-level
        // settings section, followed by its target and live indicator options.
        OptionGroup autoDetails = OptionGroup.createBuilder()
                .name(Component.translatable("config.voicewheel.auto.section"))
                .description(OptionDescription.of(Component.translatable("config.voicewheel.auto.details.description")))
                .collapsed(false)
                .option(autoLevelEnabled)
                .option(autoTargetLevel)
                .option(showAutoVolumeIndicator)
                .build();

        // Keep the appearance controls first, then the auto-level section.
        ConfigCategory category = ConfigCategory.createBuilder()
                .name(Component.translatable("config.voicewheel.category.main"))
                .group(appearance)
                .group(autoDetails)
                .build();

        return YetAnotherConfigLib.createBuilder()
                .title(Component.translatable("config.voicewheel.title"))
                .category(category)
                .screenInit(screen -> ScreenEvents.afterExtract(screen).register((renderedScreen, graphics) -> {
                    if (renderedScreen != screen) return;
                    VoiceWheelPreview.render(
                            screen,
                            graphics,
                            textSize.pendingValue(),
                            textColor.pendingValue(),
                            textOpacity.pendingValue(),
                            backgroundEnabled.pendingValue(),
                            backgroundColor.pendingValue(),
                            backgroundOpacity.pendingValue()
                    );
                }))
                .save(VoiceWheelConfig::save)
                .build()
                .generateScreen(parent);
    }
}
