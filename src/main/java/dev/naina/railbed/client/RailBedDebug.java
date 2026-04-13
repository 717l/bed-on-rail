package dev.naina.railbed.client;

import dev.naina.railbed.entity.RailBedEntity;
import dev.naina.railbed.entity.RailBedPose;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.text.Text;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.lwjgl.glfw.GLFW;

import java.util.Locale;

public final class RailBedDebug {
    private static final Logger LOGGER = LoggerFactory.getLogger("RailBedDebug");
    private static final String DEBUG_BUILD_ID = "2026-04-13-r23";
    private static final float ROTATION_STEP_DEGREES = 5.0F;
    private static final float POSITION_STEP_UNITS = 0.05F;
    private static final KeyBinding TOGGLE_DEBUG = KeyBindingHelper.registerKeyBinding(new KeyBinding(
        "key.railbed.toggle_debug",
        InputUtil.Type.KEYSYM,
        GLFW.GLFW_KEY_F8,
        "key.categories.railbed"
    ));
    private static final KeyBinding COPY_SNAPSHOT = KeyBindingHelper.registerKeyBinding(new KeyBinding(
        "key.railbed.copy_snapshot",
        InputUtil.Type.KEYSYM,
        GLFW.GLFW_KEY_F9,
        "key.categories.railbed"
    ));
    private static final KeyBinding CYCLE_TARGET = KeyBindingHelper.registerKeyBinding(new KeyBinding(
        "key.railbed.cycle_target",
        InputUtil.Type.KEYSYM,
        GLFW.GLFW_KEY_F6,
        "key.categories.railbed"
    ));
    private static final KeyBinding RESET_TARGET = KeyBindingHelper.registerKeyBinding(new KeyBinding(
        "key.railbed.reset_target",
        InputUtil.Type.KEYSYM,
        GLFW.GLFW_KEY_F7,
        "key.categories.railbed"
    ));
    private static final KeyBinding YAW_NEGATIVE = KeyBindingHelper.registerKeyBinding(new KeyBinding(
        "key.railbed.yaw_negative",
        InputUtil.Type.KEYSYM,
        GLFW.GLFW_KEY_J,
        "key.categories.railbed"
    ));
    private static final KeyBinding YAW_POSITIVE = KeyBindingHelper.registerKeyBinding(new KeyBinding(
        "key.railbed.yaw_positive",
        InputUtil.Type.KEYSYM,
        GLFW.GLFW_KEY_L,
        "key.categories.railbed"
    ));
    private static final KeyBinding PITCH_NEGATIVE = KeyBindingHelper.registerKeyBinding(new KeyBinding(
        "key.railbed.pitch_negative",
        InputUtil.Type.KEYSYM,
        GLFW.GLFW_KEY_I,
        "key.categories.railbed"
    ));
    private static final KeyBinding PITCH_POSITIVE = KeyBindingHelper.registerKeyBinding(new KeyBinding(
        "key.railbed.pitch_positive",
        InputUtil.Type.KEYSYM,
        GLFW.GLFW_KEY_K,
        "key.categories.railbed"
    ));
    private static final KeyBinding ROLL_NEGATIVE = KeyBindingHelper.registerKeyBinding(new KeyBinding(
        "key.railbed.roll_negative",
        InputUtil.Type.KEYSYM,
        GLFW.GLFW_KEY_U,
        "key.categories.railbed"
    ));
    private static final KeyBinding ROLL_POSITIVE = KeyBindingHelper.registerKeyBinding(new KeyBinding(
        "key.railbed.roll_positive",
        InputUtil.Type.KEYSYM,
        GLFW.GLFW_KEY_O,
        "key.categories.railbed"
    ));
    private static final KeyBinding LOCAL_X_NEGATIVE = KeyBindingHelper.registerKeyBinding(new KeyBinding(
        "key.railbed.local_x_negative",
        InputUtil.Type.KEYSYM,
        GLFW.GLFW_KEY_V,
        "key.categories.railbed"
    ));
    private static final KeyBinding LOCAL_X_POSITIVE = KeyBindingHelper.registerKeyBinding(new KeyBinding(
        "key.railbed.local_x_positive",
        InputUtil.Type.KEYSYM,
        GLFW.GLFW_KEY_B,
        "key.categories.railbed"
    ));
    private static final KeyBinding LOCAL_Y_NEGATIVE = KeyBindingHelper.registerKeyBinding(new KeyBinding(
        "key.railbed.local_y_negative",
        InputUtil.Type.KEYSYM,
        GLFW.GLFW_KEY_F,
        "key.categories.railbed"
    ));
    private static final KeyBinding LOCAL_Y_POSITIVE = KeyBindingHelper.registerKeyBinding(new KeyBinding(
        "key.railbed.local_y_positive",
        InputUtil.Type.KEYSYM,
        GLFW.GLFW_KEY_R,
        "key.categories.railbed"
    ));
    private static final KeyBinding LOCAL_Z_NEGATIVE = KeyBindingHelper.registerKeyBinding(new KeyBinding(
        "key.railbed.local_z_negative",
        InputUtil.Type.KEYSYM,
        GLFW.GLFW_KEY_N,
        "key.categories.railbed"
    ));
    private static final KeyBinding LOCAL_Z_POSITIVE = KeyBindingHelper.registerKeyBinding(new KeyBinding(
        "key.railbed.local_z_positive",
        InputUtil.Type.KEYSYM,
        GLFW.GLFW_KEY_M,
        "key.categories.railbed"
    ));
    private static final double AXIS_LENGTH = 0.7D;
    private static final double AXIS_THICKNESS = 0.03D;
    private static final double POINT_RADIUS = 0.05D;
    private static final double BED_SLOT_INSET = 0.03D;
    private static boolean enabled;
    private static CalibrationTarget calibrationTarget = CalibrationTarget.PASSENGER;
    private static float bedPitchOffset;
    private static float bedYawOffset;
    private static float bedRollOffset;
    private static float bedLocalXOffset;
    private static float bedLocalYOffset;
    private static float bedLocalZOffset;
    private static float passengerPitchOffset;
    private static float passengerYawOffset;
    private static float passengerRollOffset;
    private static float passengerLocalXOffset;
    private static float passengerLocalYOffset;
    private static float passengerLocalZOffset;
    @Nullable
    private static RailBedEntity focusedEntity;

    private RailBedDebug() {
    }

    public static void initialize() {
        ClientTickEvents.END_CLIENT_TICK.register(RailBedDebug::onEndClientTick);
        HudRenderCallback.EVENT.register(RailBedDebug::onHudRender);
    }

    public static boolean shouldRenderFor(RailBedEntity entity) {
        return enabled && focusedEntity != null && focusedEntity.getId() == entity.getId();
    }

    public static void applyBedCalibration(MatrixStack matrices) {
        applyCalibration(matrices, bedPitchOffset, bedYawOffset, bedRollOffset);
    }

    public static void applyPassengerCalibration(MatrixStack matrices) {
        applyCalibration(matrices, passengerPitchOffset, passengerYawOffset, passengerRollOffset);
    }

    public static void applyBedPositionCalibration(MatrixStack matrices) {
        applyTranslationCalibration(matrices, bedLocalXOffset, bedLocalYOffset, bedLocalZOffset);
    }

    public static void applyPassengerPositionCalibration(MatrixStack matrices) {
        applyTranslationCalibration(matrices, passengerLocalXOffset, passengerLocalYOffset, passengerLocalZOffset);
    }

    public static Vec3d getPassengerLocalDebugOffset() {
        return new Vec3d(passengerLocalXOffset, passengerLocalYOffset, passengerLocalZOffset);
    }

    public static void renderPoseDebug(RailBedEntity entity, MatrixStack matrices, VertexConsumerProvider vertexConsumers) {
        if (!shouldRenderFor(entity)) {
            return;
        }

        VertexConsumer lines = vertexConsumers.getBuffer(RenderLayer.getLines());
        drawOutlineBox(matrices, lines, -POINT_RADIUS, -POINT_RADIUS, -POINT_RADIUS, POINT_RADIUS, POINT_RADIUS, POINT_RADIUS, 1.0F, 1.0F, 1.0F);
        drawOutlineBox(matrices, lines, 0.0D, 0.0D, 0.0D, AXIS_THICKNESS, AXIS_THICKNESS, AXIS_LENGTH, 1.0F, 0.2F, 0.2F);
        drawOutlineBox(matrices, lines, 0.0D, 0.0D, 0.0D, AXIS_LENGTH, AXIS_THICKNESS, AXIS_THICKNESS, 0.2F, 0.4F, 1.0F);
        drawOutlineBox(matrices, lines, 0.0D, 0.0D, 0.0D, AXIS_THICKNESS, AXIS_LENGTH, AXIS_THICKNESS, 0.2F, 1.0F, 0.2F);

        Vec3d passengerOffset = entity.getPassengerLocalOffset();
        drawOutlineBox(
            matrices,
            lines,
            passengerOffset.x - POINT_RADIUS,
            passengerOffset.y - POINT_RADIUS,
            passengerOffset.z - POINT_RADIUS,
            passengerOffset.x + POINT_RADIUS,
            passengerOffset.y + POINT_RADIUS,
            passengerOffset.z + POINT_RADIUS,
            1.0F,
            1.0F,
            0.2F
        );
    }

    public static void renderBedSlotDebug(RailBedEntity entity, MatrixStack matrices, VertexConsumerProvider vertexConsumers, boolean footSlot) {
        if (!shouldRenderFor(entity)) {
            return;
        }

        float red = footSlot ? 0.2F : 1.0F;
        float green = footSlot ? 1.0F : 0.2F;
        float blue = footSlot ? 1.0F : 0.8F;
        VertexConsumer lines = vertexConsumers.getBuffer(RenderLayer.getLines());
        drawOutlineBox(
            matrices,
            lines,
            BED_SLOT_INSET,
            BED_SLOT_INSET,
            BED_SLOT_INSET,
            1.0D - BED_SLOT_INSET,
            0.5625D - BED_SLOT_INSET,
            1.0D - BED_SLOT_INSET,
            red,
            green,
            blue
        );
    }

    private static void onEndClientTick(MinecraftClient client) {
        while (TOGGLE_DEBUG.wasPressed()) {
            enabled = !enabled;
            focusedEntity = null;
            if (client.player != null) {
                client.player.sendMessage(Text.literal(enabled ? "RailBed debug: ON" : "RailBed debug: OFF"), true);
            }
        }

        if (!enabled || client.world == null) {
            focusedEntity = null;
            return;
        }

        focusedEntity = resolveFocusedRailBed(client);
        while (CYCLE_TARGET.wasPressed()) {
            calibrationTarget = calibrationTarget.next();
            notify(client, "RailBed debug target: " + calibrationTarget.name().toLowerCase(Locale.ROOT));
        }

        while (RESET_TARGET.wasPressed()) {
            resetCurrentTarget();
            notify(client, "RailBed debug reset: " + calibrationTarget.name().toLowerCase(Locale.ROOT));
        }

        consumeRotationKey(client, PITCH_NEGATIVE, -ROTATION_STEP_DEGREES, 0.0F, 0.0F, "pitch-");
        consumeRotationKey(client, PITCH_POSITIVE, ROTATION_STEP_DEGREES, 0.0F, 0.0F, "pitch+");
        consumeRotationKey(client, YAW_NEGATIVE, 0.0F, -ROTATION_STEP_DEGREES, 0.0F, "yaw-");
        consumeRotationKey(client, YAW_POSITIVE, 0.0F, ROTATION_STEP_DEGREES, 0.0F, "yaw+");
        consumeRotationKey(client, ROLL_NEGATIVE, 0.0F, 0.0F, -ROTATION_STEP_DEGREES, "roll-");
        consumeRotationKey(client, ROLL_POSITIVE, 0.0F, 0.0F, ROTATION_STEP_DEGREES, "roll+");
        consumeTranslationKey(client, LOCAL_X_NEGATIVE, -POSITION_STEP_UNITS, 0.0F, 0.0F, "localX-");
        consumeTranslationKey(client, LOCAL_X_POSITIVE, POSITION_STEP_UNITS, 0.0F, 0.0F, "localX+");
        consumeTranslationKey(client, LOCAL_Y_NEGATIVE, 0.0F, -POSITION_STEP_UNITS, 0.0F, "localY-");
        consumeTranslationKey(client, LOCAL_Y_POSITIVE, 0.0F, POSITION_STEP_UNITS, 0.0F, "localY+");
        consumeTranslationKey(client, LOCAL_Z_NEGATIVE, 0.0F, 0.0F, -POSITION_STEP_UNITS, "localZ-");
        consumeTranslationKey(client, LOCAL_Z_POSITIVE, 0.0F, 0.0F, POSITION_STEP_UNITS, "localZ+");

        while (COPY_SNAPSHOT.wasPressed()) {
            if (focusedEntity == null) {
                if (client.player != null) {
                    client.player.sendMessage(Text.literal("RailBed debug: aim at a bed cart or its passenger first"), true);
                }
                continue;
            }

            String snapshot = buildSnapshot(focusedEntity, client.getTickDelta());
            client.keyboard.setClipboard(snapshot);
            if (client.player != null) {
                client.player.sendMessage(Text.literal("RailBed debug snapshot copied to clipboard"), true);
            }
        }
    }

    private static void onHudRender(DrawContext drawContext, float tickDelta) {
        if (!enabled) {
            return;
        }

        MinecraftClient client = MinecraftClient.getInstance();
        if (client.textRenderer == null) {
            return;
        }

        int x = 8;
        int y = 8;
        drawContext.drawText(client.textRenderer, Text.literal("RailBed Debug " + DEBUG_BUILD_ID + "  F8: toggle  F9: copy snapshot"), x, y, 0xFFFFFF, true);
        y += 10;
        drawContext.drawText(client.textRenderer, Text.literal("F6 target  F7 reset  J/L yaw  I/K pitch  U/O roll  step=5deg"), x, y, 0xE0E0E0, true);
        y += 10;
        drawContext.drawText(client.textRenderer, Text.literal("V/B side  R/F up  N/M forward  step=0.05"), x, y, 0xE0E0E0, true);
        y += 10;
        drawContext.drawText(client.textRenderer, Text.literal("Colors  red: forward  blue: side  green: up  yellow: passenger anchor  magenta: head slot  cyan: foot slot"), x, y, 0xE0E0E0, true);
        y += 10;
        drawContext.drawText(client.textRenderer, Text.literal(String.format(Locale.ROOT, "target=%s  bedRot=(%.1f, %.1f, %.1f)  passengerRot=(%.1f, %.1f, %.1f)", calibrationTarget.name().toLowerCase(Locale.ROOT), bedPitchOffset, bedYawOffset, bedRollOffset, passengerPitchOffset, passengerYawOffset, passengerRollOffset)), x, y, 0xFFFFFF, true);
        y += 10;
        drawContext.drawText(client.textRenderer, Text.literal(String.format(Locale.ROOT, "bedLocalDebug(side/up/forward)=(%.2f, %.2f, %.2f)  passengerVisualDebug(side/up/forward)=(%.2f, %.2f, %.2f)", bedLocalXOffset, bedLocalYOffset, bedLocalZOffset, passengerLocalXOffset, passengerLocalYOffset, passengerLocalZOffset)), x, y, 0xFFFFFF, true);
        y += 10;

        if (focusedEntity == null) {
            drawContext.drawText(client.textRenderer, Text.literal("Aim at the bed cart or a passenger riding it."), x, y, 0xFFD080, true);
            return;
        }

        RailBedPose pose = focusedEntity.getRenderRailBedPose(tickDelta);
        Vec3d passengerPos = focusedEntity.getPassengerRenderPos(pose);
        Vec3d passengerAnchorLocal = focusedEntity.getPassengerLocalOffset();
        Vec3d passengerVisualLocal = focusedEntity.getPassengerVisualLocalOffset();
        Vec3d effectivePassengerVisualLocal = passengerVisualLocal.add(getPassengerLocalDebugOffset());
        float passengerYaw = focusedEntity.getPassengerVisualYaw(pose);
        drawContext.drawText(client.textRenderer, Text.literal(String.format(Locale.ROOT, "bedFacing=%s railPose=%s yaw=%.1f pitch=%.1f passengerYaw=%.1f", focusedEntity.getBedFacing(), pose.validRailPose(), pose.yawDegrees(), pose.pitchDegrees(), passengerYaw)), x, y, 0xFFFFFF, true);
        y += 10;
        drawContext.drawText(client.textRenderer, Text.literal(String.format(Locale.ROOT, "anchor=(%.3f, %.3f, %.3f) forward=(%.3f, %.3f, %.3f)", pose.anchor().x, pose.anchor().y, pose.anchor().z, pose.forward().x, pose.forward().y, pose.forward().z)), x, y, 0xFFFFFF, true);
        y += 10;
        drawContext.drawText(client.textRenderer, Text.literal(String.format(Locale.ROOT, "side=(%.3f, %.3f, %.3f) up=(%.3f, %.3f, %.3f)", pose.side().x, pose.side().y, pose.side().z, pose.up().x, pose.up().y, pose.up().z)), x, y, 0xFFFFFF, true);
        y += 10;
        drawContext.drawText(client.textRenderer, Text.literal(String.format(Locale.ROOT, "passengerAnchorLocal=(%.3f, %.3f, %.3f) passengerVisualLocal=(%.3f, %.3f, %.3f) effectivePassengerVisualLocal=(%.3f, %.3f, %.3f) passengerWorld=(%.3f, %.3f, %.3f)", passengerAnchorLocal.x, passengerAnchorLocal.y, passengerAnchorLocal.z, passengerVisualLocal.x, passengerVisualLocal.y, passengerVisualLocal.z, effectivePassengerVisualLocal.x, effectivePassengerVisualLocal.y, effectivePassengerVisualLocal.z, passengerPos.x, passengerPos.y, passengerPos.z)), x, y, 0xFFFFFF, true);
    }

    @Nullable
    private static RailBedEntity resolveFocusedRailBed(MinecraftClient client) {
        Entity target = client.targetedEntity;
        if (target instanceof RailBedEntity railBedEntity) {
            return railBedEntity;
        }

        if (target != null && target.getVehicle() instanceof RailBedEntity railBedEntity) {
            return railBedEntity;
        }

        return null;
    }

    private static String buildSnapshot(RailBedEntity entity, float tickDelta) {
        RailBedPose pose = entity.getRenderRailBedPose(tickDelta);
        Vec3d passengerAnchorLocal = entity.getPassengerLocalOffset();
        Vec3d passengerVisualLocal = entity.getPassengerVisualLocalOffset();
        Vec3d passengerWorld = entity.getPassengerRenderPos(pose);
        Vec3d passengerLocalDebug = getPassengerLocalDebugOffset();
        Vec3d effectivePassengerVisualLocal = passengerVisualLocal.add(passengerLocalDebug);
        return String.format(
            Locale.ROOT,
            "RailBedDebug{build=%s, id=%d, bedFacing=%s, railPose=%s, anchor=(%.5f, %.5f, %.5f), forward=(%.5f, %.5f, %.5f), side=(%.5f, %.5f, %.5f), up=(%.5f, %.5f, %.5f), yaw=%.2f, pitch=%.2f, passengerYaw=%.2f, bedRot=(%.2f, %.2f, %.2f), passengerRot=(%.2f, %.2f, %.2f), bedLocalDebug(side/up/forward)=(%.2f, %.2f, %.2f), passengerVisualDebug(side/up/forward)=(%.2f, %.2f, %.2f), passengerAnchorLocal=(%.5f, %.5f, %.5f), passengerVisualLocal=(%.5f, %.5f, %.5f), effectivePassengerVisualLocal=(%.5f, %.5f, %.5f), passengerWorld=(%.5f, %.5f, %.5f)}",
            DEBUG_BUILD_ID,
            entity.getId(),
            entity.getBedFacing(),
            pose.validRailPose(),
            pose.anchor().x, pose.anchor().y, pose.anchor().z,
            pose.forward().x, pose.forward().y, pose.forward().z,
            pose.side().x, pose.side().y, pose.side().z,
            pose.up().x, pose.up().y, pose.up().z,
            pose.yawDegrees(), pose.pitchDegrees(),
            entity.getPassengerVisualYaw(pose),
            bedPitchOffset, bedYawOffset, bedRollOffset,
            passengerPitchOffset, passengerYawOffset, passengerRollOffset,
            bedLocalXOffset, bedLocalYOffset, bedLocalZOffset,
            passengerLocalXOffset, passengerLocalYOffset, passengerLocalZOffset,
            passengerAnchorLocal.x, passengerAnchorLocal.y, passengerAnchorLocal.z,
            passengerVisualLocal.x, passengerVisualLocal.y, passengerVisualLocal.z,
            effectivePassengerVisualLocal.x, effectivePassengerVisualLocal.y, effectivePassengerVisualLocal.z,
            passengerWorld.x, passengerWorld.y, passengerWorld.z
        );
    }

    private static void consumeRotationKey(MinecraftClient client, KeyBinding keyBinding, float pitchDelta, float yawDelta, float rollDelta, String label) {
        while (keyBinding.wasPressed()) {
            adjustCurrentTarget(pitchDelta, yawDelta, rollDelta);
            notify(client, String.format(Locale.ROOT, "RailBed %s %s -> %s", calibrationTarget.name().toLowerCase(Locale.ROOT), label, getCurrentTargetSummary()));
        }
    }

    private static void consumeTranslationKey(MinecraftClient client, KeyBinding keyBinding, float localXDelta, float localYDelta, float localZDelta, String label) {
        while (keyBinding.wasPressed()) {
            adjustCurrentTargetTranslation(localXDelta, localYDelta, localZDelta);
            notify(client, String.format(Locale.ROOT, "RailBed %s %s -> %s", calibrationTarget.name().toLowerCase(Locale.ROOT), label, getCurrentTargetSummary()));
        }
    }

    private static void adjustCurrentTarget(float pitchDelta, float yawDelta, float rollDelta) {
        if (calibrationTarget == CalibrationTarget.BED) {
            bedPitchOffset += pitchDelta;
            bedYawOffset += yawDelta;
            bedRollOffset += rollDelta;
            return;
        }

        passengerPitchOffset += pitchDelta;
        passengerYawOffset += yawDelta;
        passengerRollOffset += rollDelta;
    }

    private static void adjustCurrentTargetTranslation(float localXDelta, float localYDelta, float localZDelta) {
        if (calibrationTarget == CalibrationTarget.BED) {
            bedLocalXOffset += localXDelta;
            bedLocalYOffset += localYDelta;
            bedLocalZOffset += localZDelta;
            return;
        }

        passengerLocalXOffset += localXDelta;
        passengerLocalYOffset += localYDelta;
        passengerLocalZOffset += localZDelta;
    }

    private static void resetCurrentTarget() {
        if (calibrationTarget == CalibrationTarget.BED) {
            bedPitchOffset = 0.0F;
            bedYawOffset = 0.0F;
            bedRollOffset = 0.0F;
            bedLocalXOffset = 0.0F;
            bedLocalYOffset = 0.0F;
            bedLocalZOffset = 0.0F;
            return;
        }

        passengerPitchOffset = 0.0F;
        passengerYawOffset = 0.0F;
        passengerRollOffset = 0.0F;
        passengerLocalXOffset = 0.0F;
        passengerLocalYOffset = 0.0F;
        passengerLocalZOffset = 0.0F;
    }

    private static String getCurrentTargetSummary() {
        if (calibrationTarget == CalibrationTarget.BED) {
            return String.format(Locale.ROOT, "rot(%.1f, %.1f, %.1f) pos(%.2f, %.2f, %.2f)", bedPitchOffset, bedYawOffset, bedRollOffset, bedLocalXOffset, bedLocalYOffset, bedLocalZOffset);
        }

        return String.format(Locale.ROOT, "rot(%.1f, %.1f, %.1f) pos(%.2f, %.2f, %.2f)", passengerPitchOffset, passengerYawOffset, passengerRollOffset, passengerLocalXOffset, passengerLocalYOffset, passengerLocalZOffset);
    }

    private static void notify(MinecraftClient client, String message) {
        LOGGER.info(message);
        if (client.player != null) {
            client.player.sendMessage(Text.literal(message), true);
        }
    }

    private static void applyCalibration(MatrixStack matrices, float pitchOffset, float yawOffset, float rollOffset) {
        if (pitchOffset != 0.0F) {
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(pitchOffset));
        }

        if (yawOffset != 0.0F) {
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(yawOffset));
        }

        if (rollOffset != 0.0F) {
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(rollOffset));
        }
    }

    private static void applyTranslationCalibration(MatrixStack matrices, float localXOffset, float localYOffset, float localZOffset) {
        if (localXOffset != 0.0F || localYOffset != 0.0F || localZOffset != 0.0F) {
            matrices.translate(localXOffset, localYOffset, localZOffset);
        }
    }

    private static void drawOutlineBox(
        MatrixStack matrices,
        VertexConsumer lines,
        double minX,
        double minY,
        double minZ,
        double maxX,
        double maxY,
        double maxZ,
        float red,
        float green,
        float blue
    ) {
        WorldRenderer.drawBox(matrices, lines, minX, minY, minZ, maxX, maxY, maxZ, red, green, blue, 1.0F);
    }

    private enum CalibrationTarget {
        BED,
        PASSENGER;

        private CalibrationTarget next() {
            return this == BED ? PASSENGER : BED;
        }
    }
}
