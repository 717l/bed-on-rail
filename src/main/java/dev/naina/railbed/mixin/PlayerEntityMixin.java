package dev.naina.railbed.mixin;

import dev.naina.railbed.entity.RailBedEntity;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerEntity.class)
public abstract class PlayerEntityMixin extends LivingEntity {
    protected PlayerEntityMixin(EntityType<? extends LivingEntity> entityType, World world) {
        super(entityType, world);
    }

    @Inject(method = "updatePose()V", at = @At("TAIL"))
    private void railbed$forceSleepingPose(CallbackInfo ci) {
        if (this.getVehicle() instanceof RailBedEntity) {
            if (!this.isInPose(EntityPose.SLEEPING)) {
                this.setPose(EntityPose.SLEEPING);
                this.calculateDimensions();
                return;
            }

            this.setPose(EntityPose.SLEEPING);
        }
    }
}
