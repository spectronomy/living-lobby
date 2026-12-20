package dev.spectronomy.livinglobby;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/** a camera's ray has no entity: use the same empty collision context on every version. */
public final class Sight {
    public static BlockHitResult clip(BlockGetter level, Vec3 from, Vec3 to, ClipContext.Block block, ClipContext.Fluid fluid) {
        //? if >=1.21 {
        return level.clip(new ClipContext(from, to, block, fluid, CollisionContext.empty()));
        //?} else {
        /*// 1.20's constructor requires a real entity, even when only checking scenery. trace the same shapes directly.
        return BlockGetter.traverseBlocks(from, to, level, (world, pos) -> {
            var state = world.getBlockState(pos);
            var liquid = world.getFluidState(pos);
            var solidHit = world.clipWithInteractionOverride(from, to, pos,
                    block.get(state, world, pos, CollisionContext.empty()), state);
            var liquidHit = (fluid.canPick(liquid) ? liquid.getShape(world, pos) : net.minecraft.world.phys.shapes.Shapes.empty())
                    .clip(from, to, pos);
            double solidDistance = solidHit == null ? Double.MAX_VALUE : from.distanceToSqr(solidHit.getLocation());
            double liquidDistance = liquidHit == null ? Double.MAX_VALUE : from.distanceToSqr(liquidHit.getLocation());
            return solidDistance <= liquidDistance ? solidHit : liquidHit;
        }, world -> {
            Vec3 back = from.subtract(to);
            return BlockHitResult.miss(to, Direction.getNearest(back.x, back.y, back.z), BlockPos.containing(to));
        });
        *///?}
    }

    private Sight() {}
}
