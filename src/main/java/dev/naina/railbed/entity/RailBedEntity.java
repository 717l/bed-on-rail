package dev.naina.railbed.entity;

import dev.naina.railbed.RailBedMod;
import net.minecraft.block.AbstractRailBlock;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.block.enums.RailShape;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.vehicle.MinecartEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.Registries;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public class RailBedEntity extends MinecartEntity {
    public static final double BED_BASE_Y_OFFSET = 0.0625D;
    private static final double ASCENDING_RAIL_Y_OFFSET = 0.5D;
    private static final double PASSENGER_LOCAL_X = 0.0D;
    private static final double PASSENGER_LOCAL_Y = 0.72D;
    private static final double PASSENGER_LOCAL_Z = -0.56D;
    private static final double PASSENGER_VISUAL_LOCAL_X = 0.0D;
    private static final double PASSENGER_VISUAL_LOCAL_Y = 0.0D;
    private static final double PASSENGER_VISUAL_LOCAL_Z = -0.45D;
    private static final double RAIL_SAMPLE_OFFSET = 0.3D;
    private static final EntityDimensions BED_DIMENSIONS = EntityDimensions.fixed(1.95F, 0.85F);
    private static final EntityDimensions RAIL_DIMENSIONS = EntityDimensions.fixed(0.98F, 0.7F);
    private static final TrackedData<Integer> BED_BLOCK_ID = DataTracker.registerData(RailBedEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Integer> BED_FACING = DataTracker.registerData(RailBedEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Optional<UUID>> CARRIER_UUID = DataTracker.registerData(RailBedEntity.class, TrackedDataHandlerRegistry.OPTIONAL_UUID);
    private static final double CARRY_DISTANCE = 0.95D;
    private static final double CARRY_HEIGHT = 1.02D;
    private static final double DROP_PUSH = 0.18D;
    private boolean usingRailDimensions;
    private RailBedPose previousClientRenderPose;
    private RailBedPose currentClientRenderPose;

    public RailBedEntity(EntityType<? extends RailBedEntity> entityType, World world) {
        super(entityType, world);
    }

    public RailBedEntity(World world, double x, double y, double z) {
        this(RailBedMod.RAIL_BED_ENTITY, world);
        this.setPosition(x, y, z);
    }

    @Override
    public EntityDimensions getDimensions(EntityPose pose) {
        return this.usingRailDimensions ? RAIL_DIMENSIONS : BED_DIMENSIONS;
    }

    @Override
    protected void initDataTracker() {
        super.initDataTracker();
        this.dataTracker.startTracking(BED_BLOCK_ID, Registries.BLOCK.getRawId(Blocks.RED_BED));
        this.dataTracker.startTracking(BED_FACING, Direction.SOUTH.getHorizontal());
        this.dataTracker.startTracking(CARRIER_UUID, Optional.empty());
    }

    @Override
    public void tick() {
        super.tick();

        PlayerEntity carrier = this.getCarrier();
        this.noClip = carrier != null;
        this.updateCollisionDimensions();

        if (this.getWorld().isClient) {
            this.updateClientRenderPose();
            return;
        }

        if (carrier != null) {
            if (!carrier.isAlive()) {
                this.clearCarrier();
                this.noClip = false;
                return;
            }

            Direction facing = carrier.getHorizontalFacing();
            Vec3d forward = Vec3d.of(facing.getVector()).multiply(CARRY_DISTANCE);
            Vec3d carryPos = carrier.getPos().add(forward).add(0.0D, CARRY_HEIGHT, 0.0D);
            this.setBedFacing(facing);
            this.setNoGravity(true);
            this.setVelocity(Vec3d.ZERO);
            this.fallDistance = 0.0F;
            this.refreshPositionAndAngles(carryPos.x, carryPos.y, carryPos.z, facing.asRotation(), 0.0F);
            return;
        }

        this.noClip = false;
        this.setNoGravity(false);

        if (this.getVelocity().horizontalLengthSquared() > 1.0E-4D) {
            this.setBedFacing(this.directionFromVelocity(this.getVelocity(), this.getBedFacing()));
        } else {
            this.updateRailFacingFromTrack();
        }
    }

    @Override
    public ActionResult interact(PlayerEntity player, Hand hand) {
        if (hand == Hand.MAIN_HAND && player.shouldCancelInteraction() && player.getStackInHand(hand).isEmpty()) {
            if (this.getWorld().isClient) {
                return ActionResult.SUCCESS;
            }

            if (this.getCarrierUuid().filter(player.getUuid()::equals).isPresent()) {
                this.placeDown(player);
                return ActionResult.SUCCESS;
            }

            if (this.getCarrier() == null) {
                this.setCarrier(player);
                return ActionResult.SUCCESS;
            }

            return ActionResult.CONSUME;
        }

        if (!this.hasPassengers()) {
            return super.interact(player, hand);
        }

        return ActionResult.PASS;
    }

    @Override
    protected void updatePassengerPosition(Entity passenger, Entity.PositionUpdater positionUpdater) {
        if (!this.hasPassenger(passenger)) {
            return;
        }

        RailBedPose pose = this.getRailBedPose(this.getX(), this.getY(), this.getZ());
        Vec3d passengerPos = this.getPassengerRenderPos(pose);
        float passengerYaw = this.getPassengerVisualYaw(pose);
        positionUpdater.accept(passenger, passengerPos.x, passengerPos.y, passengerPos.z);
        passenger.setYaw(passengerYaw);
        passenger.prevYaw = passengerYaw;

        if (passenger instanceof LivingEntity livingPassenger) {
            if (!livingPassenger.isInPose(EntityPose.SLEEPING)) {
                livingPassenger.setPose(EntityPose.SLEEPING);
                livingPassenger.calculateDimensions();
            }

            livingPassenger.prevBodyYaw = passengerYaw;
            livingPassenger.prevHeadYaw = passengerYaw;
            livingPassenger.setBodyYaw(passengerYaw);
            livingPassenger.setHeadYaw(passengerYaw);
        }
    }

    @Override
    public Vec3d getPassengerRidingPos(Entity passenger) {
        return this.getPassengerRenderPos(this.getX(), this.getY(), this.getZ());
    }

    @Override
    protected void removePassenger(Entity passenger) {
        super.removePassenger(passenger);

        if (passenger instanceof LivingEntity livingPassenger && !livingPassenger.isSleeping() && livingPassenger.isInPose(EntityPose.SLEEPING)) {
            livingPassenger.setPose(EntityPose.STANDING);
            livingPassenger.calculateDimensions();
        }
    }

    @Override
    public ItemStack getPickBlockStack() {
        return new ItemStack(this.getBedBlock());
    }

    @Override
    public boolean canHit() {
        return !this.isBeingCarried() && super.canHit();
    }

    @Override
    public boolean isCollidable() {
        return !this.isBeingCarried() && super.isCollidable();
    }

    @Override
    public boolean isPushable() {
        return !this.isBeingCarried() && super.isPushable();
    }

    @Override
    public boolean isAttackable() {
        return !this.isBeingCarried() && super.isAttackable();
    }

    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) {
        super.writeCustomDataToNbt(nbt);
        nbt.putInt("BedBlockId", this.dataTracker.get(BED_BLOCK_ID));
        nbt.putInt("BedFacing", this.dataTracker.get(BED_FACING));
        this.getCarrierUuid().ifPresent(uuid -> nbt.putUuid("Carrier", uuid));
    }

    @Override
    protected void readCustomDataFromNbt(NbtCompound nbt) {
        super.readCustomDataFromNbt(nbt);
        if (nbt.contains("BedBlockId")) {
            this.dataTracker.set(BED_BLOCK_ID, nbt.getInt("BedBlockId"));
        }

        if (nbt.contains("BedFacing")) {
            this.dataTracker.set(BED_FACING, nbt.getInt("BedFacing"));
        }

        if (nbt.containsUuid("Carrier")) {
            this.dataTracker.set(CARRIER_UUID, Optional.of(nbt.getUuid("Carrier")));
        } else {
            this.dataTracker.set(CARRIER_UUID, Optional.empty());
        }
    }

    public void setBedBlock(Block block) {
        Block storedBlock = block instanceof net.minecraft.block.BedBlock ? block : Blocks.RED_BED;
        this.dataTracker.set(BED_BLOCK_ID, Registries.BLOCK.getRawId(storedBlock));
    }

    public Block getBedBlock() {
        Block block = Registries.BLOCK.get(this.dataTracker.get(BED_BLOCK_ID));
        return block instanceof net.minecraft.block.BedBlock ? block : Blocks.RED_BED;
    }

    public Direction getBedFacing() {
        return Direction.fromHorizontal(this.dataTracker.get(BED_FACING));
    }

    public void setBedFacing(Direction direction) {
        if (direction.getAxis().isHorizontal()) {
            this.dataTracker.set(BED_FACING, direction.getHorizontal());
        }
    }

    public Optional<UUID> getCarrierUuid() {
        return this.dataTracker.get(CARRIER_UUID);
    }

    public boolean isBeingCarried() {
        return this.getCarrierUuid().isPresent();
    }

    public boolean isCarriedBy(PlayerEntity player) {
        return this.getCarrierUuid().filter(player.getUuid()::equals).isPresent();
    }

    public PlayerEntity getCarrier() {
        if (this.getCarrierUuid().isEmpty()) {
            return null;
        }

        UUID carrierUuid = this.getCarrierUuid().get();
        List<? extends PlayerEntity> players = this.getWorld().getPlayers();
        for (PlayerEntity player : players) {
            if (player.getUuid().equals(carrierUuid)) {
                return player;
            }
        }

        return null;
    }

    public static RailBedEntity findCarriedBy(PlayerEntity player) {
        Box searchBox = player.getBoundingBox().expand(4.0D);
        List<Entity> nearbyEntities = player.getWorld().getOtherEntities(player, searchBox, entity -> entity instanceof RailBedEntity railBed && railBed.isCarriedBy(player));
        for (Entity nearbyEntity : nearbyEntities) {
            if (nearbyEntity instanceof RailBedEntity railBedEntity) {
                return railBedEntity;
            }
        }

        return null;
    }

    private void setCarrier(PlayerEntity player) {
        this.dataTracker.set(CARRIER_UUID, Optional.of(player.getUuid()));
        this.setVelocity(Vec3d.ZERO);
        this.noClip = true;
        this.updateCollisionDimensions();
    }

    private void clearCarrier() {
        this.dataTracker.set(CARRIER_UUID, Optional.empty());
        this.noClip = false;
        this.updateCollisionDimensions();
    }

    private void placeDown(PlayerEntity player) {
        this.clearCarrier();
        this.setNoGravity(false);

        Direction facing = player.getHorizontalFacing();
        this.setBedFacing(facing);

        BlockPos railPos = this.findNearbyRail(player.getBlockPos(), facing);
        if (railPos != null) {
            Direction railFacing = this.getRailAlignedFacing(railPos, player);
            Vec3d center = this.getRailPlacementPos(railPos);
            this.setBedFacing(railFacing);
            this.refreshPositionAndAngles(center.x, center.y, center.z, railFacing.asRotation(), 0.0F);
            this.setVelocity(railFacing.getOffsetX() * DROP_PUSH, 0.0D, railFacing.getOffsetZ() * DROP_PUSH);
            this.updateCollisionDimensions();
            return;
        }

        Vec3d forward = new Vec3d(facing.getOffsetX(), 0.0D, facing.getOffsetZ()).multiply(1.35D);
        Vec3d dropPos = player.getPos().add(forward).add(0.0D, 0.15D, 0.0D);
        this.refreshPositionAndAngles(dropPos.x, dropPos.y, dropPos.z, facing.asRotation(), 0.0F);
        this.setVelocity(Vec3d.ZERO);
        this.updateCollisionDimensions();
    }

    public boolean placeOnRail(PlayerEntity player, BlockPos railPos) {
        if (!this.isCarriedBy(player) || !this.getWorld().getBlockState(railPos).isIn(BlockTags.RAILS)) {
            return false;
        }

        this.clearCarrier();
        this.setNoGravity(false);

        Direction facing = this.getRailAlignedFacing(railPos, player);
        Vec3d center = this.getRailPlacementPos(railPos);
        this.setBedFacing(facing);
        this.refreshPositionAndAngles(center.x, center.y, center.z, facing.asRotation(), 0.0F);
        this.setVelocity(Vec3d.ZERO);
        this.updateCollisionDimensions();
        return true;
    }

    private BlockPos findNearbyRail(BlockPos origin, Direction facing) {
        List<BlockPos> candidates = List.of(
            origin,
            origin.down(),
            origin.offset(facing),
            origin.offset(facing).down(),
            origin.offset(facing, 2),
            origin.offset(facing, 2).down()
        );

        for (BlockPos candidate : candidates) {
            if (this.getWorld().getBlockState(candidate).isIn(BlockTags.RAILS)) {
                return candidate;
            }
        }

        return null;
    }

    private Direction getRailAlignedFacing(BlockPos railPos, PlayerEntity player) {
        Direction fallback = player.getHorizontalFacing();
        if (!(this.getWorld().getBlockState(railPos).getBlock() instanceof AbstractRailBlock railBlock)) {
            return fallback;
        }

        RailShape railShape = this.getWorld().getBlockState(railPos).get(railBlock.getShapeProperty());
        Vec3d look = player.getRotationVec(1.0F);
        return switch (railShape) {
            case EAST_WEST -> look.x >= 0.0D ? Direction.EAST : Direction.WEST;
            case ASCENDING_EAST -> look.x <= -0.2D ? Direction.WEST : Direction.EAST;
            case ASCENDING_WEST -> look.x >= 0.2D ? Direction.EAST : Direction.WEST;
            case NORTH_SOUTH -> look.z >= 0.0D ? Direction.SOUTH : Direction.NORTH;
            case ASCENDING_NORTH -> look.z >= 0.2D ? Direction.SOUTH : Direction.NORTH;
            case ASCENDING_SOUTH -> look.z <= -0.2D ? Direction.NORTH : Direction.SOUTH;
            default -> fallback;
        };
    }

    private Vec3d getRailPlacementPos(BlockPos railPos) {
        return Vec3d.ofBottomCenter(railPos).add(0.0D, BED_BASE_Y_OFFSET + (this.isAscendingRail(railPos) ? ASCENDING_RAIL_Y_OFFSET : 0.0D), 0.0D);
    }

    private boolean isAscendingRail(BlockPos railPos) {
        if (!(this.getWorld().getBlockState(railPos).getBlock() instanceof AbstractRailBlock railBlock)) {
            return false;
        }

        RailShape railShape = this.getWorld().getBlockState(railPos).get(railBlock.getShapeProperty());
        return railShape.isAscending();
    }

    public Vec3d getRailAnchorPos(double x, double y, double z) {
        Vec3d snappedPos = this.snapPositionToRail(x, y, z);
        return snappedPos != null ? snappedPos : new Vec3d(x, y, z);
    }

    public Vec3d getRailRenderPos(double x, double y, double z) {
        Vec3d snappedPos = this.getRailAnchorPos(x, y, z);
        Vec3d frontPos = this.snapPositionToRailWithOffset(x, y, z, RAIL_SAMPLE_OFFSET);
        Vec3d backPos = this.snapPositionToRailWithOffset(x, y, z, -RAIL_SAMPLE_OFFSET);
        if (frontPos == null) {
            frontPos = snappedPos;
        }

        if (backPos == null) {
            backPos = snappedPos;
        }

        return new Vec3d(snappedPos.x, (frontPos.y + backPos.y) * 0.5D, snappedPos.z);
    }

    public Vec3d getAlignedRailTangent(double x, double y, double z) {
        Direction fallbackFacing = this.getBedFacing();
        Vec3d fallbackVector = Vec3d.of(fallbackFacing.getVector());
        Vec3d frontPos = this.snapPositionToRailWithOffset(x, y, z, RAIL_SAMPLE_OFFSET);
        Vec3d backPos = this.snapPositionToRailWithOffset(x, y, z, -RAIL_SAMPLE_OFFSET);
        if (frontPos == null || backPos == null) {
            return fallbackVector;
        }

        Vec3d tangent = frontPos.subtract(backPos);
        if (tangent.lengthSquared() < 1.0E-6D) {
            return fallbackVector;
        }

        tangent = tangent.normalize();
        if (tangent.x * fallbackVector.x + tangent.z * fallbackVector.z < 0.0D) {
            tangent = tangent.multiply(-1.0D);
        }

        return tangent;
    }

    public Vec3d getAlignedRailTangent(float tickDelta) {
        Vec3d renderPos = this.getLerpedRenderPos(tickDelta);
        return this.getAlignedRailTangent(renderPos.x, renderPos.y, renderPos.z);
    }

    public RailBedPose getRailBedPose(double x, double y, double z) {
        Vec3d anchor = this.getRailRenderPos(x, y, z);
        Vec3d fallbackForward = Vec3d.of(this.getBedFacing().getVector());
        Vec3d frontPos = this.snapPositionToRailWithOffset(x, y, z, RAIL_SAMPLE_OFFSET);
        Vec3d backPos = this.snapPositionToRailWithOffset(x, y, z, -RAIL_SAMPLE_OFFSET);

        boolean validRailPose = frontPos != null && backPos != null;
        Vec3d forward = validRailPose ? frontPos.subtract(backPos) : fallbackForward;
        if (forward.lengthSquared() < 1.0E-6D) {
            forward = fallbackForward;
            validRailPose = false;
        } else {
            forward = forward.normalize();
        }

        Vec3d horizontalForward = new Vec3d(forward.x, 0.0D, forward.z);
        if (horizontalForward.lengthSquared() < 1.0E-6D) {
            horizontalForward = fallbackForward;
        } else {
            horizontalForward = horizontalForward.normalize();
        }

        if (horizontalForward.dotProduct(fallbackForward) < 0.0D) {
            forward = forward.multiply(-1.0D);
            horizontalForward = horizontalForward.multiply(-1.0D);
        }

        Vec3d side = Vec3d.of(Direction.UP.getVector()).crossProduct(horizontalForward);
        if (side.lengthSquared() < 1.0E-6D) {
            side = new Vec3d(1.0D, 0.0D, 0.0D);
        } else {
            side = side.normalize();
        }

        Vec3d up = forward.crossProduct(side);
        if (up.lengthSquared() < 1.0E-6D) {
            up = new Vec3d(0.0D, 1.0D, 0.0D);
        } else {
            up = up.normalize();
        }

        float yaw = this.getVisualYaw(forward);
        float pitch = this.getVisualPitch(forward);
        return new RailBedPose(anchor, forward, side, up, yaw, pitch, validRailPose);
    }

    public RailBedPose getRailBedPose(float tickDelta) {
        Vec3d renderPos = this.getLerpedRenderPos(tickDelta);
        return this.getRailBedPose(renderPos.x, renderPos.y, renderPos.z);
    }

    public RailBedPose getRenderRailBedPose(float tickDelta) {
        if (!this.getWorld().isClient) {
            return this.getRailBedPose(tickDelta);
        }

        if (this.currentClientRenderPose == null || this.previousClientRenderPose == null) {
            return this.getRailBedPose(tickDelta);
        }

        return RailBedPose.interpolate(this.previousClientRenderPose, this.currentClientRenderPose, tickDelta);
    }

    public Vec3d getHorizontalRailTangent(double x, double y, double z) {
        Vec3d forward = this.getRailBedPose(x, y, z).forward();
        Vec3d horizontalTangent = new Vec3d(forward.x, 0.0D, forward.z);
        if (horizontalTangent.lengthSquared() < 1.0E-6D) {
            return Vec3d.of(this.getBedFacing().getVector());
        }

        return horizontalTangent.normalize();
    }

    public Vec3d getHorizontalRailTangent(float tickDelta) {
        Vec3d renderPos = this.getLerpedRenderPos(tickDelta);
        return this.getHorizontalRailTangent(renderPos.x, renderPos.y, renderPos.z);
    }

    public Vec3d getPassengerRenderPos(RailBedPose pose) {
        return pose.toWorld(PASSENGER_LOCAL_X, PASSENGER_LOCAL_Y, PASSENGER_LOCAL_Z);
    }

    public Vec3d getPassengerLocalOffset() {
        return new Vec3d(PASSENGER_LOCAL_X, PASSENGER_LOCAL_Y, PASSENGER_LOCAL_Z);
    }

    public Vec3d getPassengerVisualLocalOffset() {
        return new Vec3d(PASSENGER_VISUAL_LOCAL_X, PASSENGER_VISUAL_LOCAL_Y, PASSENGER_VISUAL_LOCAL_Z);
    }

    public Vec3d getPassengerRenderPos(double x, double y, double z) {
        return this.getPassengerRenderPos(this.getRailBedPose(x, y, z));
    }

    public Vec3d getPassengerRenderPos(float tickDelta) {
        return this.getPassengerRenderPos(this.getRenderRailBedPose(tickDelta));
    }

    public float getPassengerVisualYaw(RailBedPose pose) {
        return MathHelper.wrapDegrees(90.0F - pose.yawDegrees());
    }

    public float getPassengerVisualYaw(float tickDelta) {
        return this.getPassengerVisualYaw(this.getRenderRailBedPose(tickDelta));
    }

    public float getVisualYaw(Vec3d railTangent) {
        return (float) Math.toDegrees(Math.atan2(-railTangent.x, railTangent.z));
    }

    public float getVisualPitch(Vec3d railTangent) {
        return (float) -Math.toDegrees(Math.atan2(railTangent.y, Math.sqrt(railTangent.x * railTangent.x + railTangent.z * railTangent.z)));
    }

    private Vec3d getLerpedRenderPos(float tickDelta) {
        return new Vec3d(
            MathHelper.lerp(tickDelta, this.lastRenderX, this.getX()),
            MathHelper.lerp(tickDelta, this.lastRenderY, this.getY()),
            MathHelper.lerp(tickDelta, this.lastRenderZ, this.getZ())
        );
    }

    private void updateClientRenderPose() {
        RailBedPose rawPose = this.getRailBedPose(this.getX(), this.getY(), this.getZ());
        if (this.currentClientRenderPose == null || this.shouldSnapClientRenderPose(rawPose)) {
            this.previousClientRenderPose = rawPose;
            this.currentClientRenderPose = rawPose;
            return;
        }

        this.previousClientRenderPose = this.currentClientRenderPose;
        this.currentClientRenderPose = rawPose;
    }

    private boolean shouldSnapClientRenderPose(RailBedPose rawPose) {
        if (this.currentClientRenderPose == null) {
            return true;
        }

        return rawPose.anchor().squaredDistanceTo(this.currentClientRenderPose.anchor()) > 4.0D
            || rawPose.validRailPose() != this.currentClientRenderPose.validRailPose()
            || rawPose.forward().dotProduct(this.currentClientRenderPose.forward()) < 0.0D;
    }

    private void updateRailFacingFromTrack() {
        Direction currentFacing = this.getBedFacing();
        Vec3d horizontalForward = this.getHorizontalRailTangent(this.getX(), this.getY(), this.getZ());
        this.setBedFacing(this.directionFromVelocity(horizontalForward, currentFacing));
    }

    private void updateCollisionDimensions() {
        boolean shouldUseRailDimensions = this.shouldUseRailDimensions();
        if (shouldUseRailDimensions != this.usingRailDimensions) {
            this.usingRailDimensions = shouldUseRailDimensions;
            this.calculateDimensions();
        }
    }

    private boolean shouldUseRailDimensions() {
        if (this.isBeingCarried()) {
            return false;
        }

        BlockPos blockPos = this.getBlockPos();
        return this.getWorld().getBlockState(blockPos).isIn(BlockTags.RAILS)
            || this.getWorld().getBlockState(blockPos.down()).isIn(BlockTags.RAILS);
    }

    private Direction directionFromVelocity(Vec3d velocity, Direction fallback) {
        double absX = Math.abs(velocity.x);
        double absZ = Math.abs(velocity.z);
        if (absX < 1.0E-4D && absZ < 1.0E-4D) {
            return fallback;
        }

        if (absX > absZ) {
            return velocity.x >= 0.0D ? Direction.EAST : Direction.WEST;
        }

        return velocity.z >= 0.0D ? Direction.SOUTH : Direction.NORTH;
    }

}
