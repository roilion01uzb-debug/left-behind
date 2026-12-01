package dev.leftbehind.entity.dream;

import dev.leftbehind.LeftBehind;
import dev.leftbehind.fx.Fx;
import dev.leftbehind.memory.SteveMemory;
import dev.leftbehind.registry.ModSounds;
import dev.leftbehind.story.Journal;
import dev.leftbehind.story.SteveVoice;
import dev.leftbehind.story.StoryDirector;
import dev.leftbehind.entity.OriginalSteve;
import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Stoneback: a slow tortoise wearing layers of cobblestone, with a fern growing out of its shell. Neutral. It
 * settles near old buildings and, as it shuffles about, turns up things that were buried there. Steve and Rana
 * used to feed them. When he is near, or when something hurts it, it pulls everything into its shell and waits.
 */
public class Stoneback extends PathfinderMob implements DreamCreature {
    public static final int CALM = 0;
    public static final int HIDING = 1;
    public static final int DIGGING = 2;
    public static final ResourceKey<LootTable> DIG = ResourceKey.create(Registries.LOOT_TABLE,
            net.minecraft.resources.Identifier.fromNamespaceAndPath(LeftBehind.MOD_ID, "gameplay/stoneback_dig"));
    private static final EntityDataAccessor<Integer> DATA_MODE = SynchedEntityData.defineId(Stoneback.class, EntityDataSerializers.INT);

    private final Clock clock = new Clock();
    private @Nullable Vec3 threat;
    private int hideFor;
    private int nextDig = 1200;

    public Stoneback(EntityType<? extends Stoneback> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 30.0).add(Attributes.MOVEMENT_SPEED, 0.12)
                .add(Attributes.ARMOR, 8.0).add(Attributes.KNOCKBACK_RESISTANCE, 0.8);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_MODE, CALM);
    }

    @Override
    public int mode() {
        return entityData.get(DATA_MODE);
    }

    @Override
    public int modeTicks() {
        return clock.ticks();
    }

    private void setMode(int mode) {
        entityData.set(DATA_MODE, mode);
    }

    public boolean hiding() {
        return mode() == HIDING;
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new HideGoal());
        goalSelector.addGoal(3, new DigGoal());
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 1.0));
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 6.0F));
        goalSelector.addGoal(7, new RandomLookAroundGoal(this));
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide()) {
            clock.tick(mode());
            return;
        }
        if (tickCount % 10 == 0) threat = Creatures.threat(this, 32);
        if (hideFor > 0) hideFor--;
        if (nextDig > 0) nextDig--;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        hideFor = 160;
        // In its shell it takes very little.
        if (hiding() && !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_ARMOR)) damage *= 0.2F;
        return super.hurtServer(level, source, damage);
    }

    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!food(stack) || hiding()) return super.mobInteract(player, hand);
        if (level() instanceof ServerLevel level) {
            stack.consume(1, player);
            Fx.sound(this, ModSounds.STONEBACK_AMBIENT, SoundSource.NEUTRAL, 1.0f, 1.3f);
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER, getX(), getY() + 0.8, getZ(), 6, 0.4, 0.3, 0.4, 0.0);
            heal(4);
            nextDig = Math.min(nextDig, 100);
            OriginalSteve steve = StoryDirector.findSteve(level);
            SteveMemory memory = SteveMemory.get(level.getServer());
            if (steve != null && steve.distanceTo(this) < 16 && memory.cooldown("stoneback_fed", level.getGameTime(), 6000)) {
                if (memory.flag("stoneback_memory")) {
                    SteveVoice.steve(steve, steve.getRandom(), "They always liked the apples best.", "Slowly. They don't like being rushed.");
                } else {
                    memory.setFlag("stoneback_memory");
                    memory.addSanity(4f);
                    Fx.memoryDust(steve, 10);
                    SteveVoice.steve(steve, "Rana used to feed them by hand. She gave every one of them a name. ...I can't remember a single one.");
                    Journal.unlock(level.getServer(), "mem_stoneback");
                }
            }
        }
        return InteractionResult.SUCCESS;
    }

    private static boolean food(ItemStack stack) {
        return stack.is(Items.APPLE) || stack.is(Items.MELON_SLICE) || stack.is(Items.SWEET_BERRIES) || stack.is(Items.CARROT)
                || stack.is(Items.BEETROOT);
    }

    @Override
    public int getAmbientSoundInterval() {
        return 600;
    }

    @Override
    protected @Nullable SoundEvent getAmbientSound() {
        return threat != null || hiding() ? null : ModSounds.STONEBACK_AMBIENT.value();
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return ModSounds.STONEBACK_HURT.value();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ModSounds.STONEBACK_DEATH.value();
    }

    @Override
    public boolean removeWhenFarAway(double distSqr) {
        return false;
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("next_dig", nextDig);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        nextDig = input.getIntOr("next_dig", 1200);
    }

    private final class HideGoal extends Goal {
        HideGoal() {
            setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK, Goal.Flag.JUMP));
        }

        @Override
        public boolean canUse() {
            return threat != null || hideFor > 0;
        }

        @Override
        public void start() {
            getNavigation().stop();
            setMode(HIDING);
            Fx.sound(Stoneback.this, ModSounds.STONEBACK_HIDE, SoundSource.NEUTRAL, 0.8f, 1.0f);
        }

        @Override
        public void tick() {
            getNavigation().stop();
        }

        @Override
        public void stop() {
            setMode(CALM);
        }
    }

    /** Scratching at soft ground near old stones, and now and then something comes up. */
    private final class DigGoal extends Goal {
        private int time;

        DigGoal() {
            setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            return nextDig <= 0 && threat == null && onGround() && Creatures.soft(level().getBlockState(blockPosition().below()));
        }

        @Override
        public void start() {
            time = 50;
            getNavigation().stop();
            setMode(DIGGING);
        }

        @Override
        public boolean canContinueToUse() {
            return time > 0 && threat == null;
        }

        @Override
        public void tick() {
            time--;
            if (!(level() instanceof ServerLevel level)) return;
            BlockPos below = blockPosition().below();
            BlockState ground = level.getBlockState(below);
            if (time % 8 == 0) {
                Vec3 front = position().add(Vec3.directionFromRotation(0, getYRot()).scale(0.8));
                level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ground), front.x, getY() + 0.1, front.z, 6, 0.2, 0.05, 0.2, 0.1);
                Fx.sound(Stoneback.this, ModSounds.STONEBACK_DIG, SoundSource.NEUTRAL, 0.6f, 0.9f + getRandom().nextFloat() * 0.2f);
            }
            if (time == 1) {
                LootTable table = level.getServer().reloadableRegistries().getLootTable(DIG);
                LootParams params = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, position())
                        .withParameter(LootContextParams.THIS_ENTITY, Stoneback.this).create(LootContextParamSets.GIFT);
                for (ItemStack stack : table.getRandomItems(params)) spawnAtLocation(level, stack);
            }
        }

        @Override
        public void stop() {
            nextDig = 2400 + getRandom().nextInt(3600);
            if (mode() == DIGGING) setMode(CALM);
        }
    }
}
