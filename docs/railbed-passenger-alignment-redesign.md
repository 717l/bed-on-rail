# RailBed Passenger Alignment Redesign

## 1. Background

The current implementation mixes three different transform systems:

1. The authoritative entity position used by `RailBedEntity` and minecart physics.
2. The visual bed transform used by `RailBedEntityRenderer`.
3. Vanilla sleeping transforms applied by `LivingEntityRenderer`.

These systems currently overlap instead of composing cleanly. As a result, the bed and passenger can appear perpendicular on flat rails, detached on ascents, embedded on descents, or briefly rotated incorrectly on curves.

This document defines a redesign that treats the bed and its passenger as two renderables driven by the same rail pose.

## 2. Current Symptoms

Observed failures:

- On flat rails, the bed and sleeping passenger can become perpendicular.
- On ascending rails, the passenger can drift above or behind the bed.
- On descending rails, the passenger can sink into the bed.
- On curves, the passenger can briefly snap to a cardinal sleeping orientation while the bed stays diagonal.
- Different client packs make the issue more visible because the current implementation relies on multiple renderer-side corrections.

## 3. Root Cause Analysis

### 3.1 Conflicting coordinate spaces

`RailBedEntity` computes a rail tangent and a custom passenger position in world space.

At the same time, `LivingEntityRendererMixin` applies another render-time translation and another slope rotation.

Vanilla also applies sleeping-specific translation and sleeping-specific rotation inside `LivingEntityRenderer.render()` and `LivingEntityRenderer.setupTransforms()`.

That means the passenger is effectively positioned by:

- server-side mount placement
- client-side custom railbed translation
- vanilla sleeping translation
- vanilla sleeping rotation or body yaw rotation
- custom slope rotation

These are not based on a single shared basis.

### 3.2 Dual orientation authority

The bed orientation is derived from sampled rail geometry.

The passenger orientation is partially derived from:

- `bodyYaw`
- `headYaw`
- `getSleepingDirection()`
- extra render-time quaternions

Even when one branch is patched, another branch can still reintroduce a cardinal or orthogonal orientation.

### 3.3 Offset semantics are inconsistent

The current code mixes:

- world-up offsets
- bed-up offsets
- forward offsets
- horizontal-only forward offsets
- eye-height-based sleep offsets

These offsets are all valid in isolation, but they are being applied in different spaces. That is why slopes and curves fail differently.

### 3.4 Render-time correction is too late

The current passenger renderer tries to fix the final pose after vanilla has already decided that the entity is sleeping or riding. This is fragile because it depends on the exact order of vanilla matrix operations.

## 4. Why This Needs a Redesign Instead of Another Tweak

The current approach is correction-on-correction:

- move the passenger on the entity
- then move the passenger again in the renderer
- then suppress part of vanilla sleeping behavior
- then add custom slope tilt back in

This structure does not have a single source of truth. Any small change in one layer can break another layer, especially around interpolation and sleeping pose handling.

The fix should therefore be architectural:

- one authoritative rail pose
- one local bed coordinate system
- one conversion from local bed space to world space
- one explicit policy for how vanilla sleeping transforms are bypassed or replaced

## 5. Redesign Goals

### Functional goals

- Bed and passenger always share the same forward axis.
- Bed and passenger always share the same up axis.
- Flat rail, slope, and curve behavior must all be produced by the same pose math.
- Player and villager should use the same placement pipeline.
- The solution must work when the bed is moving, stationary on rail, or first placed on rail.

### Technical goals

- Remove duplicated transform logic.
- Make renderer behavior deterministic from one pose object.
- Reduce dependence on vanilla sleeping side effects.
- Keep compatibility with Fabric 1.20.4 and optimization packs such as Fabulously Optimized.

### Non-goals

- Replacing minecart physics in this phase.
- Adding banked roll on curves. Vanilla rails are not banked, so roll should remain zero.
- Solving every animation issue unrelated to bed alignment.

## 6. Proposed Core Concept: `RailBedPose`

Introduce a small immutable value object, tentatively named `RailBedPose`.

Suggested fields:

- `Vec3d anchor`
- `Vec3d forward`
- `Vec3d right`
- `Vec3d up`
- `float yawDegrees`
- `float pitchDegrees`
- `boolean validRailPose`

This object is the single source of truth for both:

- bed rendering
- passenger attachment and passenger rendering

### 6.1 Pose construction

The pose should be sampled from the rail using three points:

- `center = snapPositionToRail(x, y, z)`
- `front = snapPositionToRailWithOffset(x, y, z, sampleDistance)`
- `back = snapPositionToRailWithOffset(x, y, z, -sampleDistance)`

Then derive:

- `forward = normalize(front - back)`
- Align `forward` to the stored bed head direction so the sign does not flip.
- `horizontalForward = normalize((forward.x, 0, forward.z))`, fallback to stored bed facing if nearly zero.
- `right = normalize(worldUp cross horizontalForward)`
- `up = normalize(forward cross right)`

This creates a stable right-handed bed basis:

- `forward`: head direction
- `right`: bed width direction
- `up`: bed surface normal

### 6.2 Local-to-world conversion

Every bed-relative point should be computed through the same helper:

`world = anchor + right * localX + up * localY + forward * localZ`

This means:

- bed foot part and head part
- passenger pelvis/root position
- optional debug markers

all come from the same basis.

## 7. Responsibility Split After Redesign

### 7.1 `RailBedEntity`

`RailBedEntity` should be responsible for:

- physics and rail movement via `MinecartEntity`
- storing logical bed head direction
- computing `RailBedPose`
- exposing bed-local attachment points in world coordinates

It should not be responsible for patching renderer-specific sleep offsets.

### 7.2 `RailBedEntityRenderer`

`RailBedEntityRenderer` should:

- fetch `RailBedPose`
- position the bed model at `pose.anchor`
- rotate the bed model from the pose basis
- render both bed halves using local coordinates

It should not recompute its own orientation independent of the pose object.

### 7.3 Passenger positioning on the server

Server-side `updatePassengerPosition()` should only place the passenger close enough to the correct physical location for collision, riding, and networking.

Recommended rule:

- Place the passenger at a single attachment point derived from `RailBedPose`.
- Set `bodyYaw` and `headYaw` to the bed yaw.
- Do not encode renderer-only offsets here beyond what is needed for stable riding.

The server should provide a coherent mount point, not the final visual sleeping correction.

### 7.4 Passenger rendering on the client

Client passenger rendering should be driven entirely from `RailBedPose`.

The main redesign decision is:

- do not let vanilla sleeping translation remain half-active

Instead, for `LivingEntity` riding a `RailBedEntity`, treat sleeping as a model pose state, not as a placement authority.

That means:

- keep the entity in `EntityPose.SLEEPING` so the model folds into the correct sleep shape
- bypass or neutralize vanilla sleeping translation and cardinal sleeping rotation
- apply the full bed-aligned transform from `RailBedPose`

## 8. Recommended Render Strategy

### 8.1 Use sleep pose for limbs, not for world transform

Vanilla sleeping does two separate things:

1. choose the sleeping model pose
2. translate and rotate the entity according to a block-facing sleep direction

For `RailBed`, we want item 1 but not item 2.

The redesign should preserve the pose but replace the world transform.

### 8.2 Full override for RailBed passenger transforms

For `LivingEntityRenderer` when `entity.getVehicle() instanceof RailBedEntity`:

- suppress vanilla sleeping translation
- suppress vanilla sleeping yaw derived from `getSleepingDirection()`
- apply:
  - yaw from `RailBedPose`
  - pitch from `RailBedPose`
  - local offset from the passenger attachment point

If needed, inject earlier and more explicitly than the current tail corrections. The current tail injection is too late because vanilla sleeping transforms have already modified the matrix stack.

### 8.3 Passenger local offset should describe the model root, not the head

The current constant names imply "head offset", but renderer alignment really needs the model root or pelvis reference point that vanilla uses when a sleeping model is rotated.

The redesign should replace ad-hoc constants with clearer semantics:

- `PASSENGER_LOCAL_X`
- `PASSENGER_LOCAL_Y`
- `PASSENGER_LOCAL_Z`

These values describe where the entity origin should sit in bed-local space.

If the head must align to the pillow, the root offset should be calibrated once against vanilla bed sleep posture rather than patched with eye-height math every frame.

## 9. Proposed Refactor Plan

### Phase 1: Create the pose abstraction

Add:

- `RailBedPose` value object
- `RailBedPoseSampler` helper or static methods on `RailBedEntity`

Remove duplicated helpers that expose partial transforms without a full basis.

### Phase 2: Make bed rendering consume only `RailBedPose`

`RailBedEntityRenderer` should stop calling its own independent `rotationTo(fallbackFacing, tangent)` logic and instead build rotation from `pose.forward` and `pose.up`.

Possible implementation:

- rotate by yaw
- then rotate by pitch

or

- build one quaternion from the pose basis

The key point is that the bed renderer and passenger renderer must use the exact same basis.

### Phase 3: Simplify passenger attachment

Replace the current "expected render position plus extra sleep-model offset" pipeline with:

- one physical mount point on the entity
- one visual local offset defined in bed space

### Phase 4: Replace sleep placement, keep sleep pose

Rework `LivingEntityMixin` and `LivingEntityRendererMixin` so that:

- `EntityPose.SLEEPING` is still forced while riding a rail bed
- `getSleepingDirection()` does not reintroduce cardinal world placement
- vanilla sleeping matrix translations are neutralized for rail bed riders
- rail bed world transform is then applied from `RailBedPose`

### Phase 5: Remove obsolete corrections

Delete:

- renderer-side eye-height sleep offsets
- any horizontal-only forward offsets
- any fallback rotations that do not come from the pose object

## 10. Compatibility Notes for Fabulously Optimized

Fabulously Optimized 5.10.3 for Minecraft 1.20.4 includes several rendering and culling mods, including:

- Sodium
- Better Beds
- Enhanced Block Entities
- Entity Culling
- ImmediatelyFast

Design implications:

- `Better Beds` replaces vanilla bed block rendering, but `RailBed` uses an entity renderer for the movable bed. That means the redesign should avoid depending on bed block entity internals.
- `Sodium` and `ImmediatelyFast` generally expose renderer bugs rather than causing bed-specific pose math bugs by themselves.
- `Entity Culling` can make visual desync more obvious if the passenger and bed bounding or render origins diverge.

Therefore the redesign should minimize fragile renderer stack patching and keep the passenger tightly coupled to the same pose object as the bed.

## 11. Debugging Support To Add During Implementation

Before finishing the implementation, add a temporary debug mode that can render:

- anchor point
- forward axis
- up axis
- passenger attachment point

This will allow quick verification that:

- flat rails produce horizontal `up`
- slopes tilt `forward` and `up` together
- curves rotate `forward` continuously
- passenger attachment remains on the bed plane

Without this, further tuning will remain guesswork.

## 12. Verification Matrix

Test all of the following:

### Flat rails

- east-west straight
- north-south straight
- player passenger
- villager passenger

Expected result:

- bed and passenger share the same forward axis
- no perpendicular posture
- no visible drift

### Slopes

- ascending east
- ascending west
- ascending north
- ascending south

Expected result:

- passenger remains on the bed plane
- no floating on ascent
- no embedding on descent

### Curves

- all four flat corners
- flat-to-corner transition
- corner-to-slope transition if reachable in a test track

Expected result:

- no one-frame cardinal snap
- no 90-degree mismatch between bed and passenger

### Multiplayer and entity types

- local player
- remote player
- villager

Expected result:

- same orientation rules for all riders
- no client/server disagreement on gross rider position

### FO compatibility pass

Run the same tests:

- with plain Fabric dev environment
- with Fabulously Optimized profile

If a difference remains only under FO after the redesign, it becomes a compatibility bug worth isolating mod-by-mod.

## 13. Acceptance Criteria

The redesign is complete when:

- bed and passenger are never perpendicular on flat rail
- bed and passenger stay visually attached on slopes
- curves do not introduce one-frame cardinal snaps
- both player and villager pass the verification matrix
- renderer-side corrections are derived from one shared pose abstraction rather than ad-hoc offsets

## 14. Recommended Next Step

Do not continue patching the current constants-first approach.

The next implementation step should be:

1. Introduce `RailBedPose`.
2. Convert the bed renderer to consume it.
3. Convert passenger placement and passenger rendering to consume the same pose.
4. Only then recalibrate the final local sleeping offset against the pillow position.

This sequencing reduces risk and makes later tuning meaningful.

## 15. Working Notes (2026-03-26)

This section records the implementation shape that successfully aligned the bed and rider during recent in-game testing.

### 15.1 Rules That Worked

The following rules were important:

- Bed and rider must both derive orientation from the same `RailBedPose` basis.
- That basis must be treated as bed-local `side / up / forward`, not world `x / y / z`.
- Rider placement must be split into:
  - a physical anchor used by `updatePassengerPosition()` and `getPassengerRidingPos()`
  - a visual offset used only by `LivingEntityRendererMixin`
- Debug calibration must use the same bed-local basis as the actual renderer path. If debug values are applied in renderer space or world space instead, the numbers cannot be baked back into constants safely.

### 15.2 Current Offset Model

At the time of writing, the rider alignment logic is split like this:

- Physical rider anchor in `RailBedEntity`
  - `PASSENGER_LOCAL_X = 0.0`
  - `PASSENGER_LOCAL_Y = 0.72`
  - `PASSENGER_LOCAL_Z = -0.56`
- Visual rider root offset in `RailBedEntity`
  - `PASSENGER_VISUAL_LOCAL_X = 0.0`
  - `PASSENGER_VISUAL_LOCAL_Y = 0.0`
  - `PASSENGER_VISUAL_LOCAL_Z = -0.45`

Meaning:

- `PASSENGER_LOCAL_*` describes where the passenger entity origin rides in bed-local space.
- `PASSENGER_VISUAL_LOCAL_*` is a renderer-only correction for the sleeping model root.
- The visual offset must not be baked into the physical anchor values.

### 15.3 Renderer Contract

The rider renderer path that behaved correctly was:

1. Build one quaternion from `RailBedPose.side / up / forward`.
2. Apply that pose rotation first.
3. Apply the rider visual local offset in the same local bed basis.
4. Apply optional debug visual offset in the same local bed basis.
5. Apply the sleeping model base rotation only after the pose-local translation is finished.

Important detail:

- The debug value currently named `passengerVisualDebug(side/up/forward)` is intended to mean a correction in bed-local space, not world space and not post-sleep-model space.

### 15.4 Why This Split Matters

This separation avoided the main failure modes we saw earlier:

- If physical anchor and visual offset are mixed together, the rider can sink into the bed or float off it.
- If the rider visual correction is applied before the pose basis is established, flat rails and slopes need different calibration numbers.
- If the bed and rider use different basis construction, they can appear perpendicular even when their yaw values look correct.

### 15.5 Verified Outcome To Preserve

The state we want to preserve is:

- On flat rails, the rider lies on the bed without embedding and without hanging off the front.
- On ascending or diagonal rail poses, the rider remains attached to the bed plane rather than drifting above or below it.
- The rider and the bed use the same bed-local forward axis.

If this behavior regresses in the future, first check whether one of these invariants was broken:

- `RailBedEntityRenderer` and `LivingEntityRendererMixin` are still using the same `RailBedPose` basis.
- `PASSENGER_LOCAL_*` and `PASSENGER_VISUAL_LOCAL_*` have not been accidentally merged.
- Debug calibration is still reported and applied in `side / up / forward`.

### 15.6 Practical Calibration Rule

When calibrating again in the future:

- Use debug output only after confirming whether the number refers to `passengerAnchorLocal` or `passengerVisualLocal`.
- Only bake `effectivePassengerVisualLocal` into `PASSENGER_VISUAL_LOCAL_*`.
- Only bake `passengerAnchorLocal` style corrections into `PASSENGER_LOCAL_*`.
- Do not mix the two, even if the screenshot looks similar, because they affect different layers of the pipeline.
