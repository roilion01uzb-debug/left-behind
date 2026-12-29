package dev.leftbehind.command;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import dev.leftbehind.story.Show;
import dev.leftbehind.story.StoryDirector;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.jspecify.annotations.Nullable;

/** {@code /leftbehind show}: everything Herobrine can do, or one thing of it, played for whoever asks (see {@link Show}). */
final class ShowCommand {
    private ShowCommand() {}

    static LiteralArgumentBuilder<CommandSourceStack> node() {
        return Commands.literal("show").executes(ctx -> start(ctx.getSource(), null))
                .then(Commands.literal("next").executes(ctx -> playing(ctx.getSource(), Show.next())))
                .then(Commands.literal("stop").executes(ctx -> playing(ctx.getSource(), Show.stop())))
                .then(Commands.argument("effect", StringArgumentType.word())
                        .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(Show.names(), builder))
                        .executes(ctx -> start(ctx.getSource(), StringArgumentType.getString(ctx, "effect"))));
    }

    private static int start(CommandSourceStack source, @Nullable String effect) {
        ServerPlayer player = source.getPlayer() != null ? source.getPlayer() : StoryDirector.randomPlayer(source.getServer().overworld());
        if (player == null) return 0;
        String wrong = Show.start(player, effect);
        if (wrong != null) source.sendFailure(Component.literal(wrong));
        return wrong == null ? 1 : 0;
    }

    private static int playing(CommandSourceStack source, boolean was) {
        if (!was) source.sendFailure(Component.literal("Nothing is playing. Start it with /leftbehind show"));
        return was ? 1 : 0;
    }
}
