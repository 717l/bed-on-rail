package dev.naina.railbed.entity;

import net.minecraft.util.math.Vec3d;

public record RailBedPose(
    Vec3d anchor,
    Vec3d forward,
    Vec3d side,
    Vec3d up,
    float yawDegrees,
    float pitchDegrees,
    boolean validRailPose
) {
    public Vec3d toWorld(double localX, double localY, double localZ) {
        return this.anchor
            .add(this.side.multiply(localX))
            .add(this.up.multiply(localY))
            .add(this.forward.multiply(localZ));
    }

    public static RailBedPose interpolate(RailBedPose previous, RailBedPose current, float tickDelta) {
        Vec3d anchor = lerp(previous.anchor, current.anchor, tickDelta);
        Vec3d forward = lerpDirection(previous.forward, current.forward, tickDelta, current.forward);
        Vec3d upHint = lerpDirection(previous.up, current.up, tickDelta, current.up);
        Vec3d side = upHint.crossProduct(forward);
        if (side.lengthSquared() < 1.0E-6D) {
            side = current.side;
        } else {
            side = side.normalize();
        }

        Vec3d up = forward.crossProduct(side);
        if (up.lengthSquared() < 1.0E-6D) {
            up = current.up;
        } else {
            up = up.normalize();
        }

        float yaw = (float) Math.toDegrees(Math.atan2(-forward.x, forward.z));
        float pitch = (float) -Math.toDegrees(Math.atan2(forward.y, Math.sqrt(forward.x * forward.x + forward.z * forward.z)));
        return new RailBedPose(anchor, forward, side, up, yaw, pitch, previous.validRailPose || current.validRailPose);
    }

    private static Vec3d lerp(Vec3d start, Vec3d end, float tickDelta) {
        return new Vec3d(
            start.x + (end.x - start.x) * tickDelta,
            start.y + (end.y - start.y) * tickDelta,
            start.z + (end.z - start.z) * tickDelta
        );
    }

    private static Vec3d lerpDirection(Vec3d start, Vec3d end, float tickDelta, Vec3d fallback) {
        Vec3d lerped = lerp(start, end, tickDelta);
        if (lerped.lengthSquared() < 1.0E-6D) {
            return fallback;
        }

        return lerped.normalize();
    }
}
