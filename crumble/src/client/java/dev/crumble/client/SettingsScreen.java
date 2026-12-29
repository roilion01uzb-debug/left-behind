package dev.crumble.client;

import dev.crumble.Config;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/** Every part of Crumble with its own switch. */
public final class SettingsScreen extends OptionsSubScreen {
    public SettingsScreen(@Nullable Screen last) {
        super(last, Minecraft.getInstance().options, Component.translatable("crumble.settings"));
    }

    private static AbstractWidget onOff(String name, boolean now, Consumer<Boolean> set) {
        return CycleButton.onOffBuilder(now).withTooltip(v -> Tooltip.create(Component.translatable("crumble." + name + ".about")))
                .create(0, 0, 150, 20, Component.translatable("crumble." + name), (button, v) -> set.accept(v));
    }

    @Override
    protected void addOptions() {
        list.addHeader(Component.translatable("crumble.main"));
        list.addSmall(List.of(onOff("treesFall", Config.treesFall, v -> Config.treesFall = v), onOff("leaves", Config.leaves, v -> Config.leaves = v), onOff("glass", Config.glass, v -> Config.glass = v)));
        list.addHeader(Component.translatable("crumble.rest"));
        list.addSmall(List.of(onOff("others", Config.others, v -> Config.others = v), onOff("looseGround", Config.looseGround, v -> Config.looseGround = v)));
        list.addHeader(Component.translatable("crumble.look"));
        AbstractWidget amount = CycleButton.<Integer>builder(v -> Component.translatable("crumble.amount." + v), Config.amount).withValues(0, 1, 2)
                .withTooltip(v -> Tooltip.create(Component.translatable("crumble.amount.about"))).create(0, 0, 150, 20, Component.translatable("crumble.amount"), (button, v) -> Config.amount = v);
        list.addSmall(List.of(onOff("pieces", Config.pieces, v -> Config.pieces = v), amount, onOff("chips", Config.chips, v -> Config.chips = v), onOff("dust", Config.dust, v -> Config.dust = v),
                onOff("landingSounds", Config.landingSounds, v -> Config.landingSounds = v)));
    }

    @Override
    public void removed() {
        Config.save();
    }
}
