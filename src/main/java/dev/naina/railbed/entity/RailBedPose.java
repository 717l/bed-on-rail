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
}
