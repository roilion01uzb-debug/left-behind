package dev.dread;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import dev.dread.api.Command;
import dev.dread.api.Dread;
import dev.dread.net.DreadPayload;
import java.util.Comparator;
import java.util.Locale;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Registers Dread's one packet and its test command. Everything else happens when a mod calls {@link Dread}. */
public final class DreadMod implements ModInitializer {
    public static final String MOD_ID = "dread";
    public static final Logger LOG = LoggerFactory.getLogger("Dread");

    @Override
    public void onInitialize() {
        DreadSounds.init();
        Removals.init();
        Casting.init();
        BehindYou.init();
        PayloadTypeRegistry.clientboundPlay().register(DreadPayload.TYPE, DreadPayload.CODEC);
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> register(dispatcher));
    }

    /** /dread ... for trying the effects by hand (operators only). */
    private static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("dread")
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("stare")
                        .executes(c -> stare(c, null, 0))
                        .then(Commands.argument("who", EntityArgument.entity())
                                .executes(c -> stare(c, EntityArgument.getEntity(c, "who"), 0))
                                .then(Commands.argument("ticks", IntegerArgumentType.integer(0, Dread.STARE_MAX))
                                        .executes(c -> stare(c, EntityArgument.getEntity(c, "who"), IntegerArgumentType.getInteger(c, "ticks"))))))
                .then(Commands.literal("presence")
                        .then(Commands.argument("level", FloatArgumentType.floatArg(0, 1))
                                .executes(c -> {
                                    ServerPlayer p = c.getSource().getPlayerOrException();
                                    Vec3 ahead = p.getEyePosition().add(p.getLookAngle().scale(14));
                                    Dread.presence(p, FloatArgumentType.getFloat(c, "level"), ahead);
                                    return ok(c, "presence");
                                })))
                .then(Commands.literal("bolt").executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    Dread.bolt(p, p.position().add(p.getLookAngle().multiply(1, 0, 1).normalize().scale(10)), true);
                    return ok(c, "bolt");
                }))
                .then(Commands.literal("frames").executes(c -> {
                    Dread.frames(c.getSource().getPlayerOrException(), 14);
                    return ok(c, "frames");
                }))
                .then(Commands.literal("sky").executes(c -> {
                    Dread.sky(c.getSource().getPlayerOrException(), 130, null);
                    return ok(c, "sky");
                }))
                .then(Commands.literal("glass").executes(c -> {
                    Dread.glass(c.getSource().getPlayerOrException(), 1.0F);
                    return ok(c, "glass");
                }))
                .then(Commands.literal("watched").executes(c -> {
                    Dread.watched(c.getSource().getPlayerOrException(), 215, 16);
                    return ok(c, "watched");
                }))
                .then(Commands.literal("through")
                        .then(Commands.argument("who", EntityArgument.entity())
                                .executes(c -> {
                                    Dread.through(EntityArgument.getEntity(c, "who"), c.getSource().getPlayerOrException(), null);
                                    return ok(c, "through");
                                })))
                .then(Commands.literal("behind")
                        .then(Commands.argument("who", EntityArgument.entity())
                                .executes(c -> {
                                    Dread.behindYou(c.getSource().getPlayerOrException(), EntityArgument.getEntity(c, "who"), null);
                                    return ok(c, "behind");
                                })))
                .then(Commands.literal("stop").executes(c -> {
                    Dread.stop(c.getSource().getPlayerOrException());
                    return ok(c, "stop");
                }))
                .then(Commands.literal("animate")
                        .then(Commands.argument("who", EntityArgument.entity())
                                .then(Commands.argument("name", StringArgumentType.word())
                                        .executes(c -> {
                                            Dread.animate(EntityArgument.getEntity(c, "who"), StringArgumentType.getString(c, "name"));
                                            return ok(c, "animate");
                                        }))))
                .then(commands())
                .then(Commands.literal("whisper")
                        .then(Commands.argument("phrase", StringArgumentType.word())
                                .executes(c -> {
                                    Dread.whisper(c.getSource().getPlayerOrException(), StringArgumentType.getString(c, "phrase"));
                                    return ok(c, "whisper");
                                })))
                .then(Commands.literal("shatter")
                        .then(Commands.argument("who", EntityArgument.entity())
                                .executes(c -> {
                                    Dread.shatter(EntityArgument.getEntity(c, "who"));
                                    return ok(c, "shatter");
                                })))
                .then(Commands.literal("vanish")
                        .then(Commands.argument("who", EntityArgument.entity())
                                .executes(c -> {
                                    Dread.vanish(EntityArgument.getEntity(c, "who"));
                                    return ok(c, "vanish");
                                })))
                .then(Commands.literal("shadow")
                        .then(Commands.argument("who", EntityArgument.entity())
                                .then(Commands.argument("ticks", IntegerArgumentType.integer(0, 12000))
                                        .executes(c -> {
                                            Dread.shadow(EntityArgument.getEntity(c, "who"), IntegerArgumentType.getInteger(c, "ticks"));
                                            return ok(c, "shadow");
                                        })))));
    }

    /** /dread command strike [who]: he writes it and runs it, on you. */
    private static LiteralArgumentBuilder<CommandSourceStack> commands() {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("command");
        for (Command command : Command.values()) {
            root.then(Commands.literal(command.name().toLowerCase(Locale.ROOT))
                    .executes(c -> command(c, nearest(c), command))
                    .then(Commands.argument("who", EntityArgument.entity()).executes(c -> command(c, EntityArgument.getEntity(c, "who"), command))));
        }
        return root;
    }

    private static int command(CommandContext<CommandSourceStack> c, Entity who, Command command) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        if (who == null) return 0;
        return Math.max(1, Dread.command(c.getSource().getPlayerOrException(), who, command));
    }

    private static Entity nearest(CommandContext<CommandSourceStack> c) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        Entity who = p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(48), e -> e != p).stream()
                .min(Comparator.comparingDouble(e -> e.distanceToSqr(p))).orElse(null);
        if (who == null) c.getSource().sendFailure(Component.literal("There is nobody near you."));
        return who;
    }

    private static int stare(CommandContext<CommandSourceStack> c, Entity who, int ticks) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        if (who == null) who = nearest(c);
        if (who == null) return 0;
        int length = Dread.stare(p, who, ticks);
        c.getSource().sendSuccess(() -> Component.literal("Stare: " + length + " ticks"), false);
        return length;
    }

    private static int ok(CommandContext<CommandSourceStack> c, String what) {
        c.getSource().sendSuccess(() -> Component.literal("Dread: " + what), false);
        return 1;
    }
}
