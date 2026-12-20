package com.example.addon.modules;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;

record WitherPlan(List<Step> steps, List<BlockPos> gaps) {
    static final int FIRST_SKULL = 4;
    static final int FINAL_SKULL = 6;

    record Step(BlockPos pos, Direction face, Block block, int slot) {
        BlockPos support() { return pos.relative(face.getOpposite()); }
        Vec3 hit() { return Vec3.atCenterOf(support()).relative(face, 0.5); }
    }

    static WitherPlan create(BlockPos base, Direction up, Direction right, boolean preferSoil,
                             IntFunction<ItemStack> hotbar) {
        if (right.getAxis() == Direction.Axis.Y || up == Direction.DOWN || up.getAxis() == right.getAxis())
            throw new IllegalArgumentException("Invalid orientation");

        BlockPos middle = base.relative(up);
        BlockPos head = middle.relative(up);
        var left = right.getOpposite();
        List<BlockPos> positions = List.of(base, middle, middle.relative(left), middle.relative(right),
            head.relative(left), head.relative(right), head);
        int[] available = new int[9];
        for (int i = 0; i < 9; i++) available[i] = hotbar.apply(i).getCount();
        var steps = new ArrayList<Step>();
        for (int i = 0; i < positions.size(); i++) {
            int slot;
            if (i < FIRST_SKULL) {
                slot = find(preferSoil ? Items.SOUL_SOIL : Items.SOUL_SAND, available, hotbar);
                if (slot < 0) slot = find(preferSoil ? Items.SOUL_SAND : Items.SOUL_SOIL, available, hotbar);
            } else slot = find(Items.WITHER_SKELETON_SKULL, available, hotbar);
            if (slot < 0) throw new IllegalArgumentException("Put four soul blocks and three Wither Skeleton skulls in the hotbar.");
            available[slot]--;
            Item item = hotbar.apply(slot).getItem();
            Block block = item == Items.SOUL_SAND ? Blocks.SOUL_SAND
                : item == Items.SOUL_SOIL ? Blocks.SOUL_SOIL : Blocks.WITHER_SKELETON_SKULL;
            Direction face = Direction.UP;
            if (up == Direction.UP && i == 2) face = left;
            if (up == Direction.UP && i == 3) face = right;
            steps.add(new Step(positions.get(i), face, block, slot));
        }
        return new WitherPlan(List.copyOf(steps), List.of(base.relative(left), base.relative(right)));
    }

    private static int find(Item item, int[] available, IntFunction<ItemStack> hotbar) {
        for (int i = 0; i < 9; i++) if (available[i] > 0 && hotbar.apply(i).getItem() == item) return i;
        return -1;
    }

    boolean supplied(int next, IntFunction<ItemStack> hotbar) {
        int[] needed = new int[9];
        for (int i = next; i < steps.size(); i++) {
            Step step = steps.get(i);
            ItemStack stack = hotbar.apply(step.slot);
            if (stack.getItem() != step.block.asItem() || stack.getCount() < ++needed[step.slot]) return false;
        }
        return true;
    }

    boolean matches(int completed, java.util.function.Function<BlockPos, Block> read) {
        for (var gap : gaps) if (read.apply(gap) != Blocks.AIR) return false;
        for (int i = 0; i < steps.size(); i++) {
            var step = steps.get(i);
            if (read.apply(step.pos) != (i < completed ? step.block : Blocks.AIR)) return false;
        }
        return true;
    }
}
