package com.example.addon.modules;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.pattern.BlockPatternBuilder;

import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;

public class WitherPlanChecks {
    public static void main(String[] args) {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(VanillaRegistries.createWorldLookup()).forEach(pending -> pending.apply());

        // Run the vanilla pattern search against a small in-memory block map.
        var blocks = new HashMap<BlockPos, Block>();
        var level = (LevelReader) Proxy.newProxyInstance(LevelReader.class.getClassLoader(), new Class<?>[]{LevelReader.class},
            (proxy, method, arguments) -> switch (method.getName()) {
                case "hasChunkAt" -> true;
                case "getBlockState" -> blocks.getOrDefault(arguments[0], Blocks.AIR).defaultBlockState();
                default -> throw new AssertionError(method.getName());
            });
        var pattern = BlockPatternBuilder.start().aisle("^^^", "###", "~#~")
            .where('^', cell -> cell.getState().is(Blocks.WITHER_SKELETON_SKULL))
            .where('#', cell -> cell.getState().is(Blocks.SOUL_SAND) || cell.getState().is(Blocks.SOUL_SOIL))
            .where('~', cell -> cell.getState().isAir()).build();
        BlockPos base = new BlockPos(50, 70, -30);
        for (Direction facing : List.of(Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST)) {
            for (Direction up : List.of(Direction.UP, facing.getOpposite())) {
                blocks.clear();
                ItemStack[] bar = new ItemStack[9];
                Arrays.fill(bar, ItemStack.EMPTY);
                bar[0] = new ItemStack(Items.SOUL_SAND, 2);
                bar[2] = new ItemStack(Items.SOUL_SOIL, 2);
                bar[4] = new ItemStack(Items.WITHER_SKELETON_SKULL, 2);
                try {
                    WitherPlan.create(base, up, facing.getClockWise(), true, i -> bar[i]);
                    throw new AssertionError("Accepted two skulls");
                } catch (IllegalArgumentException expected) { }
                bar[8] = new ItemStack(Items.WITHER_SKELETON_SKULL);
                var plan = WitherPlan.create(base, up, facing.getClockWise(), true, i -> bar[i]);
                check(plan.steps().size() == 7 && plan.steps().getFirst().slot() == 2, "preference");
                check(plan.steps().get(WitherPlan.FINAL_SKULL).pos().equals(base.relative(up, 2)), "final center");
                blocks.put(plan.gaps().getFirst(), Blocks.DIRT);
                check(!plan.matches(0, pos -> blocks.getOrDefault(pos, Blocks.AIR)), "obstructed gap");
                blocks.clear();
                for (int i = 0; i < 7; i++) {
                    var step = plan.steps().get(i);
                    check(plan.supplied(i, slot -> bar[slot]), "remaining inventory");
                    check(plan.matches(i, pos -> blocks.getOrDefault(pos, Blocks.AIR)), "step validation");
                    if (i > 0 && up == Direction.UP) check(blocks.containsKey(step.support()), "support order");
                    else check(step.support().equals(step.pos().below()), "floor support");
                    check((i >= 4) == (step.block() == Blocks.WITHER_SKELETON_SKULL), "skulls last");
                    blocks.put(step.pos(), step.block());
                    check(!plan.matches(i, pos -> blocks.getOrDefault(pos, Blocks.AIR)), "unexpected update");
                    bar[step.slot()].shrink(1);
                    var match = pattern.find(level, step.pos());
                    if (i < 6) check(match == null, "premature spawn");
                    else check(match != null && match.getBlock(1, 2, 0).getPos().equals(base), "valid spawn position");
                }
                check(!plan.supplied(0, i -> bar[i]), "depleted inventory");
            }
        }
        System.out.println("WitherPlan checks passed");
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
