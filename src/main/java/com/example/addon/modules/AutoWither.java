package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.entity.EntityAddedEvent;
import meteordevelopment.meteorclient.events.packets.PacketEvent;
import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.renderer.ShapeMode;
import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.misc.Keybind;
import meteordevelopment.meteorclient.utils.player.InvUtils;
import meteordevelopment.meteorclient.utils.player.Rotations;
import meteordevelopment.meteorclient.utils.render.color.Color;
import meteordevelopment.meteorclient.utils.render.color.SettingColor;
import meteordevelopment.meteorclient.utils.world.BlockUtils;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;

import static com.example.addon.modules.WitherPlan.*;

public class AutoWither extends Module {
    public enum Orientation { Upright, Flat }
    public enum Material { SoulSand, SoulSoil }
    private enum Phase { Idle, Preview, Build, Rotating, Waiting, Confirm }

    private final SettingGroup group = settings.getDefaultGroup();
    private final Setting<Orientation> orientation = group.add(new EnumSetting.Builder<Orientation>()
        .name("orientation").description("Stand upright or lay flat with the skulls toward you.")
        .defaultValue(Orientation.Upright).build());
    private final Setting<Material> material = group.add(new EnumSetting.Builder<Material>()
        .name("prefer").description("Use this soul block first, then the other type.").defaultValue(Material.SoulSand).build());
    private final Setting<Integer> delay = group.add(new IntSetting.Builder().name("placement-delay")
        .description("Ticks to wait after each confirmed block.").defaultValue(4).range(1, 40).sliderRange(1, 40).build());
    private final Setting<Integer> timeout = group.add(new IntSetting.Builder().name("sync-timeout")
        .description("Maximum ticks per rotation or server confirmation.").defaultValue(60).range(10, 200).sliderRange(10, 200).build());
    private final Setting<Boolean> rotate = group.add(new BoolSetting.Builder().name("rotate")
        .description("Rotate toward the support face before each placement.").defaultValue(true).build());
    private final Setting<Boolean> oneShot = group.add(new BoolSetting.Builder().name("one-shot")
        .description("Disable after each attempt. Otherwise wait for another manual selection.").defaultValue(true).build());
    private final Setting<SettingColor> baseColor = group.add(new ColorSetting.Builder().name("frame-color")
        .description("Soul block preview.").defaultValue(Color.CYAN).build());
    private final Setting<SettingColor> skullColor = group.add(new ColorSetting.Builder().name("skull-color")
        .description("Outer skull preview. The final skull is red.").defaultValue(Color.ORANGE).build());

    private final Setting<Keybind> buildKey = group.add(new KeybindSetting.Builder().name("build-key")
        .description("Release once to preview and again to assemble the frame and outer skulls.")
        .defaultValue(Keybind.none()).action(this::advance).build());
    private final Setting<Keybind> confirmKey = group.add(new KeybindSetting.Builder().name("confirm-key")
        .description("Use a separate key to place the last skull after the warning.")
        .defaultValue(Keybind.none()).action(this::confirmSummon).build());

    private final Map<BlockPos, BlockState> supports = new HashMap<>();
    private Phase phase = Phase.Idle;
    private WitherPlan plan;
    private ClientLevel world;
    private LocalPlayer player;
    private Vec3 origin;
    private int index, timer, selected, sequence;
    private ItemStack expected;
    private boolean issuing, interrupted, acknowledged, spawned, previewed, armed;

    public AutoWither() {
        super(AddonTemplate.CATEGORY, "auto-wither", "Preview and assemble a Wither. The final skull needs manual confirmation.");
    }

    private void advance() {
        if (!isActive() || mc.player == null || mc.level == null || mc.gui.screen() != null) return;
        if (!confirmKey.get().isSet() || buildKey.get().equals(confirmKey.get())) {
            warning("Bind a separate Confirm Key before building.");
            return;
        }
        if (phase == Phase.Idle) {
            select();
        } else if (phase == Phase.Preview && previewed) {
            phase = Phase.Build;
            timer = 0;
        }
    }

    private void confirmSummon() {
        if (!isActive() || phase != Phase.Confirm || !armed || mc.gui.screen() != null) return;
        phase = Phase.Build;
        timer = 0;
    }

    private void select() {
        if (!(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK
            || hit.getDirection() != Direction.UP) {
            warning("Aim at the top of a solid floor block.");
            return;
        }
        player = mc.player;
        world = mc.level;
        origin = player.position();
        selected = player.getInventory().getSelectedSlot();
        Direction facing = player.getDirection();
        boolean flat = orientation.get() == Orientation.Flat;
        try {
            plan = WitherPlan.create(hit.getBlockPos().above(), flat ? facing.getOpposite() : Direction.UP,
                facing.getClockWise(), material.get() == Material.SoulSoil, player.getInventory()::getItem);
        } catch (IllegalArgumentException e) {
            warning("%s", e.getMessage());
            reset();
            return;
        }
        for (var step : plan.steps()) {
            if (flat || step == plan.steps().getFirst()) {
                if (!loaded(step.support())) {
                    stop("Support outside loaded area.");
                    return;
                }
                supports.put(step.support(), world.getBlockState(step.support()));
            }
        }
        if (!ready() || !valid() || nearbySkulls() || !plan.steps().stream().allMatch(this::clearPath)) {
            stop("Invalid site. Check reach, floor, clear space, nearby skulls, difficulty and inventory.");
            return;
        }
        phase = Phase.Preview;
        timer = 600;
        warning("Withers can destroy blocks and harm entities. Stay still and press Build Key to place the frame and two skulls.");
    }

    private boolean loaded(BlockPos pos) {
        return world.isInWorldBounds(pos) && world.getWorldBorder().isWithinBounds(pos)
            && world.getChunkSource().hasChunk(pos.getX() >> 4, pos.getZ() >> 4);
    }

    private boolean ready() {
        return !interrupted && mc.player == player && mc.level == world && mc.gameMode != null && mc.gui.screen() == null
            && player.isAlive() && player.mayBuild() && !player.isSpectator() && !player.isPassenger()
            && !player.isUsingItem() && !player.isShiftKeyDown() && player.position().distanceToSqr(origin) < 0.000001
            && world.getDifficulty() != Difficulty.PEACEFUL && player.containerMenu == player.inventoryMenu
            && player.getInventory().getSelectedSlot() == selected && InvUtils.previousSlot == -1 && !InventoryActions.busy();
    }

    private Block read(BlockPos pos) {
        if (!loaded(pos)) return null;
        BlockState state = world.getBlockState(pos);
        return state.isAir() ? Blocks.AIR : state.getBlock();
    }

    private boolean valid() {
        if (!plan.matches(index, this::read) || !plan.supplied(index, player.getInventory()::getItem)) return false;
        for (var entry : supports.entrySet()) {
            BlockPos pos = entry.getKey();
            BlockState state = entry.getValue();
            if (!loaded(pos) || world.getBlockState(pos) != state || state.hasBlockEntity() || state.canBeReplaced()
                || !state.isFaceSturdy(world, pos, Direction.UP) || state.getMenuProvider(world, pos) != null) return false;
        }
        for (int i = index; i < plan.steps().size(); i++) {
            var step = plan.steps().get(i);
            if (i < FIRST_SKULL && !step.block().defaultBlockState().is(BlockTags.WITHER_SUMMON_BASE_BLOCKS)) return false;
            if (!player.isWithinBlockInteractionRange(step.support(), 0)
                || player.getEyePosition().distanceTo(step.hit()) > player.blockInteractionRange()
                || !BlockUtils.canPlaceBlock(step.pos(), true, step.block())) return false;
        }
        return true;
    }

    private boolean clearPath(Step step) {
        var ray = new ClipContext(player.getEyePosition(), Vec3.atCenterOf(step.pos()),
            ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player);
        return world.clip(ray).getType() == HitResult.Type.MISS;
    }

    // A pre-existing skull could complete another pattern before the final confirmation.
    private boolean nearbySkulls() {
        BlockPos center = plan.steps().get(FINAL_SKULL).pos();
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-3, -2, -3), center.offset(3, 2, 3))) {
            if (!world.isInWorldBounds(pos)) continue;
            if (!world.getChunkSource().hasChunk(pos.getX() >> 4, pos.getZ() >> 4)) return true;
            Block block = world.getBlockState(pos).getBlock();
            if (block != Blocks.WITHER_SKELETON_SKULL && block != Blocks.WITHER_SKELETON_WALL_SKULL) continue;
            if (index > FIRST_SKULL && pos.equals(plan.steps().get(FIRST_SKULL).pos())) continue;
            if (index > FIRST_SKULL + 1 && pos.equals(plan.steps().get(FIRST_SKULL + 1).pos())) continue;
            return true;
        }
        return false;
    }

    @EventHandler
    private void tick(TickEvent.Post event) {
        if (phase == Phase.Idle) return;
        if (!ready()) {
            stop("Player, world or inventory interaction changed.");
            return;
        }
        if (phase == Phase.Waiting) {
            confirmPlacement();
            return;
        }
        if (!valid()) {
            stop("Materials, reach or structure changed.");
            return;
        }
        if (phase == Phase.Confirm && !confirmKey.get().isPressed()) armed = true;
        if (phase != Phase.Build) {
            if (--timer <= 0) stop("Timed out. No more blocks will be placed.");
            return;
        }
        if (timer > 0) {
            timer--;
            return;
        }
        Step step = plan.steps().get(index);
        phase = Phase.Rotating;
        timer = timeout.get();
        if (rotate.get()) {
            Rotations.rotate(Rotations.getYaw(step.hit()), Rotations.getPitch(step.hit()), 50, () -> place(step));
        } else place(step);
    }

    private void place(Step step) {
        if (!isActive() || phase != Phase.Rotating || plan.steps().get(index) != step) return;
        if (!ready() || !valid() || !clearPath(step) || (index >= FIRST_SKULL && nearbySkulls())) {
            stop("Site or materials changed before placement.");
            return;
        }
        expected = player.getInventory().getItem(step.slot()).copy();
        if (!player.isCreative()) expected.shrink(1);
        sequence = -1;
        acknowledged = false;
        phase = Phase.Waiting;
        timer = timeout.get();
        var hit = new BlockHitResult(step.hit(), step.face(), step.support(), false);
        boolean accepted;
        issuing = true;
        try {
            accepted = InvUtils.swap(step.slot(), true)
                && BlockUtils.interact(hit, InteractionHand.MAIN_HAND, true).consumesAction();
        } finally {
            issuing = false;
            InvUtils.swapBack();
        }
        if (!accepted || sequence < 0) stop("Placement was not sent or accepted locally.");
    }

    @EventHandler
    private void sent(PacketEvent.Sent event) {
        if (phase == Phase.Idle) return;
        if (event.packet instanceof ServerboundUseItemOnPacket use) {
            if (issuing && sequence < 0 && use.hand() == InteractionHand.MAIN_HAND
                && use.hitResult().getBlockPos().equals(plan.steps().get(index).support())) sequence = use.sequence();
            else interrupted = true;
        } else if (event.packet instanceof ServerboundContainerClickPacket) interrupted = true;
    }

    public void acknowledge(ClientLevel level, int id) {
        if (phase == Phase.Waiting && level == world && sequence >= 0 && id >= sequence) acknowledged = true;
    }

    @EventHandler
    private void added(EntityAddedEvent event) {
        if (phase == Phase.Waiting && index == FINAL_SKULL && event.entity instanceof WitherBoss boss
            && boss.level() == world && boss.position().distanceToSqr(Vec3.atCenterOf(plan.steps().getFirst().pos())) < 1)
            spawned = true;
    }

    private void confirmPlacement() {
        if (--timer <= 0) {
            stop("Server confirmation timed out. Inspect the site before trying again.");
            return;
        }
        if (!acknowledged) return;
        Step step = plan.steps().get(index);
        if (index != FINAL_SKULL && !plan.matches(index + 1, this::read)) {
            stop("Server rejected placement or the structure changed.");
            return;
        }
        if (!ItemStack.matches(expected, player.getInventory().getItem(step.slot()))) return;
        if (index == FINAL_SKULL) {
            if (!spawned || !plan.matches(0, this::read)) return;
            info("Wither spawn observed. Build finished.");
            finish();
            return;
        }
        index++;
        if (index == FINAL_SKULL) {
            phase = Phase.Confirm;
            timer = 600;
            warning("Final skull! The Wither can destroy blocks and harm entities. Press Confirm Key to summon or disable to abort.");
        } else {
            phase = Phase.Build;
            timer = delay.get();
        }
    }

    @EventHandler
    private void render(Render3DEvent event) {
        if (phase == Phase.Idle || mc.level != world) return;
        for (int i = index; i < plan.steps().size(); i++) {
            Color color = i == FINAL_SKULL ? Color.RED : i < FIRST_SKULL ? baseColor.get() : skullColor.get();
            event.renderer.box(new AABB(plan.steps().get(i).pos()), color, color, ShapeMode.Lines, 0);
        }
        previewed = true;
    }

    private void stop(String reason) {
        if (mc.player != null && mc.level != null) warning("%s", reason);
        finish();
    }

    private void finish() {
        reset();
        if (oneShot.get() && isActive()) disable();
    }

    private void reset() {
        phase = Phase.Idle;
        supports.clear();
        plan = null;
        player = null;
        world = null;
        origin = null;
        expected = null;
        index = 0;
        issuing = interrupted = acknowledged = spawned = previewed = armed = false;
    }

    @Override public void onDeactivate() { reset(); }
}
