package dev.naina.railbed.mixin;

import dev.naina.railbed.client.RailBedDebug;
import dev.naina.railbed.entity.RailBedEntity;
import dev.naina.railbed.entity.RailBedPose;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.model.EntityModel;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.objectweb.asm.Opcodes;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin<T extends LivingEntity, M extends EntityModel<T>> {
    @Shadow
    protected M model;

    @Inject(
        method = "render(Lnet/minecraft/entity/LivingEntity;FFLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V",
        at = @At(
            value = "FIELD",
            target = "Lnet/minecraft/client/render/entity/model/EntityModel;riding:Z",
            opcode = Opcodes.PUTFIELD,
            shift = At.Shift.AFTER
        )
    )
    private void railbed$disableRidingPose(T entity, float yaw, float tickDelta, MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light, CallbackInfo ci) {
        if (entity.getVehicle() instanceof RailBedEntity) {
            this.model.riding = false;
        }
    }

    @Inject(
        method = "setupTransforms(Lnet/minecraft/entity/LivingEntity;Lnet/minecraft/client/util/math/MatrixStack;FFF)V",
        at = @At("HEAD"),
        cancellable = true
    )
    private void railbed$setupRailBedPassengerTransforms(T entity, MatrixStack matrices, float animationProgress, float bodyYaw, float tickDelta, CallbackInfo ci) {
        if (!(entity.getVehicle() instanceof RailBedEntity railBedEntity)) {
            return;
        }

        RailBedPose pose = railBedEntity.getRenderRailBedPose(tickDelta);
        matrices.multiply(getPoseRotation(pose));
        applyRailBedLocalTranslation(matrices, railBedEntity.getPassengerVisualLocalOffset());
        RailBedDebug.applyPassengerPositionCalibration(matrices);
        matrices.multiply(getSleepBaseRotation());
        RailBedDebug.applyPassengerCalibration(matrices);
        ci.cancel();
    }

    private static void applyRailBedLocalTranslation(MatrixStack matrices, Vec3d localOffset) {
        if (localOffset.lengthSquared() <= 1.0E-8D) {
            return;
        }

        matrices.translate(localOffset.x, localOffset.y, localOffset.z);
    }

    private static Quaternionf getPoseRotation(RailBedPose pose) {
        Matrix3f basis = new Matrix3f(
            (float) pose.side().x, (float) pose.side().y, (float) pose.side().z,
            (float) pose.up().x, (float) pose.up().y, (float) pose.up().z,
            (float) pose.forward().x, (float) pose.forward().y, (float) pose.forward().z
        );
        return new Quaternionf().setFromNormalized(basis);
    }

    private static Quaternionf getSleepBaseRotation() {
        Quaternionf quaternion = new Quaternionf(RotationAxis.POSITIVE_Y.rotationDegrees(90.0F));
        quaternion.mul(RotationAxis.POSITIVE_Z.rotationDegrees(90.0F));
        quaternion.mul(RotationAxis.POSITIVE_Y.rotationDegrees(270.0F));
        return quaternion;
    }
}
