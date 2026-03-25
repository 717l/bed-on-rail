package dev.naina.railbed.mixin;

import dev.naina.railbed.entity.RailBedEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin extends Entity {
    protected LivingEntityMixin(EntityType<?> type, World world) {
        super(type, world);
    }

    @Inject(method = "getSleepingDirection", at = @At("HEAD"), cancellable = true)
    private void railbed$redirectSleepingDirection(CallbackInfoReturnable<Direction> cir) {
        if (this.getVehicle() instanceof RailBedEntity) {
            cir.setReturnValue(null);
        }
    }

    @Inject(method = "tick()V", at = @At("TAIL"))
    private void railbed$forceSleepingPoseOnTick(CallbackInfo ci) {
        if (this.getVehicle() instanceof RailBedEntity) {
            if (!((LivingEntity) (Object) this).isInPose(EntityPose.SLEEPING)) {
                ((LivingEntity) (Object) this).setPose(EntityPose.SLEEPING);
                ((LivingEntity) (Object) this).calculateDimensions();
                return;
            }

            ((LivingEntity) (Object) this).setPose(EntityPose.SLEEPING);
        }
    }
}
