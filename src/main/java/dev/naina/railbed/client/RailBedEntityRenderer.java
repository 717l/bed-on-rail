package dev.naina.railbed.client;

import dev.naina.railbed.entity.RailBedEntity;
import dev.naina.railbed.entity.RailBedPose;
import net.minecraft.block.BedBlock;
import net.minecraft.block.Block;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.TexturedRenderLayers;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.util.SpriteIdentifier;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import org.joml.Matrix3f;
import org.joml.Quaternionf;

public class RailBedEntityRenderer extends EntityRenderer<RailBedEntity> {
    private static final float BED_MODEL_CENTER_OFFSET_X = -0.5F;
    private final ModelPart bedHead;
    private final ModelPart bedFoot;

    public RailBedEntityRenderer(EntityRendererFactory.Context context) {
        super(context);
        this.bedHead = context.getPart(EntityModelLayers.BED_HEAD);
        this.bedFoot = context.getPart(EntityModelLayers.BED_FOOT);
        this.shadowRadius = 0.9F;
    }

    @Override
    public void render(RailBedEntity entity, float yaw, float tickDelta, MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light) {
        Block block = entity.getBedBlock();
        if (!(block instanceof BedBlock bedBlock)) {
            return;
        }

        RailBedPose pose = entity.getRenderRailBedPose(tickDelta);
        SpriteIdentifier sprite = TexturedRenderLayers.BED_TEXTURES[bedBlock.getColor().getId()];

        double renderX = MathHelper.lerp(tickDelta, entity.lastRenderX, entity.getX());
        double renderY = MathHelper.lerp(tickDelta, entity.lastRenderY, entity.getY());
        double renderZ = MathHelper.lerp(tickDelta, entity.lastRenderZ, entity.getZ());

        matrices.push();
        matrices.translate(
            pose.anchor().x - renderX,
            pose.anchor().y - renderY,
            pose.anchor().z - renderZ
        );

        matrices.multiply(this.getPoseRotation(pose));
        RailBedDebug.renderPoseDebug(entity, matrices, vertexConsumers);
        RailBedDebug.applyBedCalibration(matrices);
        RailBedDebug.applyBedPositionCalibration(matrices);
        matrices.translate(BED_MODEL_CENTER_OFFSET_X, 0.0F, 0.0F);
        this.renderBedPart(entity, matrices, vertexConsumers, light, sprite, this.bedHead, false);
        this.renderBedPart(entity, matrices, vertexConsumers, light, sprite, this.bedFoot, true);
        matrices.pop();
        super.render(entity, yaw, tickDelta, matrices, vertexConsumers, light);
    }

    private Quaternionf getPoseRotation(RailBedPose pose) {
        Matrix3f basis = new Matrix3f(
            (float) pose.side().x, (float) pose.side().y, (float) pose.side().z,
            (float) pose.up().x, (float) pose.up().y, (float) pose.up().z,
            (float) pose.forward().x, (float) pose.forward().y, (float) pose.forward().z
        );
        return new Quaternionf().setFromNormalized(basis);
    }

    private void renderBedPart(RailBedEntity entity, MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light, SpriteIdentifier sprite, ModelPart modelPart, boolean footPart) {
        matrices.push();
        matrices.translate(0.0F, 0.5625F, footPart ? -1.0F : 0.0F);
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(90.0F));
        matrices.translate(0.5F, 0.5F, 0.5F);
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(180.0F + Direction.SOUTH.asRotation()));
        matrices.translate(-0.5F, -0.5F, -0.5F);
        RailBedDebug.renderBedSlotDebug(entity, matrices, vertexConsumers, footPart);
        modelPart.render(matrices, sprite.getVertexConsumer(vertexConsumers, RenderLayer::getEntitySolid), light, OverlayTexture.DEFAULT_UV);
        matrices.pop();
    }

    @Override
    public Identifier getTexture(RailBedEntity entity) {
        return net.minecraft.client.texture.SpriteAtlasTexture.BLOCK_ATLAS_TEXTURE;
    }
}
