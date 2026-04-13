package dev.naina.railbed;

import dev.naina.railbed.entity.RailBedEntity;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityTypeBuilder;
import net.minecraft.block.BedBlock;
import net.minecraft.block.BlockState;
import net.minecraft.block.enums.BedPart;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.Optional;

public class RailBedMod implements ModInitializer {
    public static final String MOD_ID = "railbed";

    public static final EntityType<RailBedEntity> RAIL_BED_ENTITY = Registry.register(
        Registries.ENTITY_TYPE,
        id("rail_bed"),
        FabricEntityTypeBuilder.<RailBedEntity>create(SpawnGroup.MISC, RailBedEntity::new)
            .dimensions(EntityDimensions.fixed(1.95F, 0.85F))
            .trackRangeBlocks(12)
            .trackedUpdateRate(2)
            .forceTrackedVelocityUpdates(true)
            .build()
    );

    @Override
    public void onInitialize() {
        UseBlockCallback.EVENT.register(this::handleUseBlock);
    }

    public static Identifier id(String path) {
        return new Identifier(MOD_ID, path);
    }

    private ActionResult handleUseBlock(PlayerEntity player, World world, Hand hand, BlockHitResult hitResult) {
        if (hand != Hand.MAIN_HAND || !player.getStackInHand(hand).isEmpty()) {
            return ActionResult.PASS;
        }

        BlockPos clickedPos = hitResult.getBlockPos();
        BlockState clickedState = world.getBlockState(clickedPos);
        RailBedEntity carriedBed = RailBedEntity.findCarriedBy(player);

        if (carriedBed != null && clickedState.isIn(net.minecraft.registry.tag.BlockTags.RAILS)) {
            if (world.isClient) {
                return ActionResult.SUCCESS;
            }

            return carriedBed.placeOnRail(player, clickedPos) ? ActionResult.CONSUME : ActionResult.PASS;
        }

        if (!player.shouldCancelInteraction()) {
            return ActionResult.PASS;
        }

        if (!(clickedState.getBlock() instanceof BedBlock)) {
            return ActionResult.PASS;
        }

        if (world.isClient) {
            return ActionResult.SUCCESS;
        }

        ServerWorld serverWorld = (ServerWorld) world;
        Direction facing = clickedState.get(BedBlock.FACING);
        BlockPos footPos = clickedState.get(BedBlock.PART) == BedPart.FOOT ? clickedPos : clickedPos.offset(facing.getOpposite());
        BlockPos headPos = clickedState.get(BedBlock.PART) == BedPart.HEAD ? clickedPos : clickedPos.offset(facing);
        BlockState footState = serverWorld.getBlockState(footPos);
        BlockState headState = serverWorld.getBlockState(headPos);

        if (!(footState.getBlock() instanceof BedBlock) || !(headState.getBlock() instanceof BedBlock)) {
            return ActionResult.PASS;
        }

        Vec3d center = Vec3d.ofBottomCenter(footPos).add(facing.getOffsetX() * 0.5D, RailBedEntity.BED_BASE_Y_OFFSET, facing.getOffsetZ() * 0.5D);
        RailBedEntity railBed = new RailBedEntity(RAIL_BED_ENTITY, serverWorld);
        railBed.refreshPositionAndAngles(center.x, center.y, center.z, facing.asRotation(), 0.0F);
        railBed.setBedBlock(footState.getBlock());
        railBed.setBedFacing(facing);
        serverWorld.spawnEntity(railBed);

        Optional<LivingEntity> sleeper = findSleepingOccupant(serverWorld, footPos, headPos);
        sleeper.ifPresent(occupiedEntity -> {
            if (occupiedEntity instanceof PlayerEntity occupiedPlayer) {
                occupiedPlayer.wakeUp(true, true);
            } else {
                occupiedEntity.wakeUp();
            }

            occupiedEntity.startRiding(railBed, true);
        });

        serverWorld.removeBlock(headPos, false);
        serverWorld.removeBlock(footPos, false);
        serverWorld.playSound(null, clickedPos, SoundEvents.ENTITY_ITEM_PICKUP, SoundCategory.BLOCKS, 0.7F, 0.9F);
        return ActionResult.CONSUME;
    }

    private Optional<LivingEntity> findSleepingOccupant(ServerWorld world, BlockPos footPos, BlockPos headPos) {
        Box searchBox = new Box(
            Math.min(footPos.getX(), headPos.getX()),
            Math.min(footPos.getY(), headPos.getY()),
            Math.min(footPos.getZ(), headPos.getZ()),
            Math.max(footPos.getX(), headPos.getX()) + 1.0D,
            Math.max(footPos.getY(), headPos.getY()) + 1.0D,
            Math.max(footPos.getZ(), headPos.getZ()) + 1.0D
        ).expand(1.0D);

        for (net.minecraft.entity.Entity entity : world.getOtherEntities(null, searchBox, other -> other instanceof LivingEntity living && living.isSleeping())) {
            if (!(entity instanceof LivingEntity livingEntity)) {
                continue;
            }

            Optional<BlockPos> sleepingPos = livingEntity.getSleepingPosition();
            if (sleepingPos.isPresent() && (sleepingPos.get().equals(footPos) || sleepingPos.get().equals(headPos))) {
                return Optional.of(livingEntity);
            }
        }

        return Optional.empty();
    }
}
