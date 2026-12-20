package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.game.GameLeftEvent;
import meteordevelopment.meteorclient.events.packets.PacketEvent;
import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.mixin.MinecraftServerAccessor;
import meteordevelopment.meteorclient.renderer.ShapeMode;
import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.misc.Keybind;
import meteordevelopment.meteorclient.utils.render.color.Color;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.*;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;

import java.util.*;

public class AutoSorter extends Module {
    public enum Mode { Preview, Put, Pull }
    private final SettingGroup group = settings.getDefaultGroup();
    private final Setting<Mode> mode = group.add(new EnumSetting.Builder<Mode>()
        .name("mode").description("Process registered storage when you open it. Preview never clicks.").defaultValue(Mode.Preview).build());
    private final Setting<Boolean> previewPull = flag("preview-pull", "Preview withdrawals instead of deposits.", false);
    private final Setting<String> name = group.add(new StringSetting.Builder()
        .name("destination").description("Group name for the next registration.").defaultValue("stone").build());
    private final Setting<List<String>> rules = group.add(new StringListSetting.Builder()
        .name("rules").description("Group priority keep pull-target item-or-#tag. Prefix selector with = to match offhand components.")
        .defaultValue("stone 10 0 64 minecraft:cobblestone").build());
    private final Setting<List<String>> storage = group.add(new StringListSetting.Builder()
        .name("destinations").description("Saved locations. Use the registration key to add or remove.").build());
    private final Setting<List<Item>> protectedItems = group.add(new ItemListSetting.Builder()
        .name("protected-items").description("Never transfer these items.").build());
    private final Setting<Boolean> protectHotbar = flag("protect-hotbar", "Exclude hotbar slots from all counts and moves.", true);
    private final Setting<Double> range = group.add(new DoubleSetting.Builder()
        .name("range").description("Maximum distance to storage center.").range(1, 6).defaultValue(4.5).build());
    private final Setting<Integer> interval = ticks("transfer-interval", "Minimum ticks between clicks.", 4);
    private final Setting<Integer> openTimeout = ticks("open-timeout", "Ticks to wait for the screen and initial contents.", 40);
    private final Setting<Integer> syncTimeout = ticks("sync-timeout", "Ticks to wait for a server-confirmed click.", 60);
    private final Setting<Boolean> close = flag("auto-close", "Close after a successful transfer.", false);
    private final Setting<Boolean> render = flag("render", "Outline nearby registered storage.", true);
    private final Setting<Boolean> status = flag("status", "Report registrations and transfers.", true);

    public AutoSorter() {
        super(AddonTemplate.CATEGORY, "auto-sorter", "Route items when you open registered chests or barrels.");
        group.add(new KeybindSetting.Builder().name("register").description("Toggle registration of the targeted chest or barrel.")
            .defaultValue(Keybind.none()).action(this::register).build());
    }

    private Setting<Boolean> flag(String key, String description, boolean value) {
        return group.add(new BoolSetting.Builder().name(key).description(description).defaultValue(value).build());
    }

    private Setting<Integer> ticks(String key, String description, int value) {
        return group.add(new IntSetting.Builder().name(key).description(description).range(1, 400).sliderRange(1, 100).defaultValue(value).build());
    }

    private record Storage(BlockPos first, BlockPos second, String kind) {
        String key() { return first.asLong() + "/" + second.asLong() + "/" + kind; }
        int size() { return first.equals(second) ? 27 : 54; }
    }

    private String scope() {
        Object server = mc.getSingleplayerServer();
        String world;
        if (server != null) world = "local/" + ((MinecraftServerAccessor) server).meteor$getStorageSource().getLevelId();
        else if (mc.getCurrentServer() != null) world = "remote/" + mc.getCurrentServer().ip;
        else return null;
        return world + "|" + mc.level.dimension().identifier() + "|";
    }

    private Storage identify(BlockPos pos) {
        if (!mc.level.getChunkSource().hasChunk(pos.getX() >> 4, pos.getZ() >> 4)) return null;
        var state = mc.level.getBlockState(pos);
        if (state.getBlock() == Blocks.BARREL) return new Storage(pos, pos, "barrel");
        if (!(state.getBlock() instanceof ChestBlock) || ChestBlock.isChestBlockedAt(mc.level, pos)) return null;
        String kind = state.getBlock() == Blocks.CHEST ? "chest" : "trapped";
        if (state.getValue(ChestBlock.TYPE) == ChestType.SINGLE) return new Storage(pos, pos, kind);
        BlockPos other = ChestBlock.getConnectedBlockPos(pos, state);
        if (!mc.level.getChunkSource().hasChunk(other.getX() >> 4, other.getZ() >> 4) || ChestBlock.isChestBlockedAt(mc.level, other)) return null;
        var part = mc.level.getBlockState(other);
        if (part.getBlock() != state.getBlock() || part.getValue(ChestBlock.TYPE) == ChestType.SINGLE
            || !ChestBlock.getConnectedBlockPos(other, part).equals(pos)) return null;
        return pos.compareTo(other) < 0 ? new Storage(pos, other, kind) : new Storage(other, pos, kind);
    }

    private boolean reachable(BlockPos pos) {
        return mc.player.isWithinBlockInteractionRange(pos, 0)
            && mc.player.getEyePosition().distanceTo(Vec3.atCenterOf(pos)) <= range.get();
    }

    private void register() {
        if (mc.level == null || mc.player == null || mc.gui.screen() != null || !(mc.hitResult instanceof BlockHitResult hit)) return;
        BlockPos pos = hit.getBlockPos();
        Storage box = identify(pos);
        if (box == null || !reachable(pos) || scope() == null || !name.get().matches("[a-zA-Z0-9_-]+")) {
            warning("Aim at reachable storage and use a valid group name.");
            return;
        }
        String prefix = scope() + box.key() + "|";
        var updated = new ArrayList<>(storage.get());
        boolean removed = updated.removeIf(line -> line.startsWith(prefix));
        if (!removed) updated.add(prefix + name.get());
        storage.set(updated);
        if (status.get()) info(removed ? "Removed storage." : "Registered storage for " + name.get());
    }

    private record Opening(ClientLevel level, BlockPos pos, Storage box, String destination, Mode mode) {}
    private volatile Opening opening;
    private volatile ClientboundContainerSetContentPacket contents;
    private volatile boolean interrupted;
    private ServerboundContainerClickPacket ownClick;
    private ChestMenu menu;
    private int timeout, delay;
    private final Deque<SortPlan.Move> moves = new ArrayDeque<>();
    private List<ItemStack> expected;
    private ItemStack cursor;
    private boolean waiting;
    private int remaining;

    @EventHandler
    private void sent(PacketEvent.Sent event) {
        if (event.packet instanceof ServerboundUseItemOnPacket use && mc.isSameThread()) {
            reset();
            if (mc.player == null || mc.level == null || mc.gui.screen() != null || mc.player.isSpectator()
                || mc.player.containerMenu != mc.player.inventoryMenu || scope() == null) return;
            BlockPos pos = use.hitResult().getBlockPos();
            if (!reachable(pos)) return;
            Storage box = identify(pos);
            if (box == null) return;
            String prefix = scope() + box.key() + "|";
            for (String line : storage.get()) {
                if (!line.startsWith(prefix)) continue;
                timeout = openTimeout.get();
                opening = new Opening(mc.level, pos, box, line.substring(prefix.length()), mode.get());
                return;
            }
        } else if (opening != null && (event.packet instanceof ServerboundContainerClosePacket
            || event.packet instanceof ServerboundContainerClickPacket && event.packet != ownClick)) interrupted = true;
    }

    @EventHandler
    private void receive(PacketEvent.Receive event) {
        if (opening != null && event.packet instanceof ClientboundContainerSetContentPacket packet && packet.containerId() > 0)
            contents = packet;
    }

    @EventHandler
    private void tick(TickEvent.Post event) {
        if (render.get() && mc.level != null && mc.player != null && mc.player.tickCount % 10 == 0) refreshMarkers();
        Opening session = opening;
        if (session == null) return;
        if (interrupted || mc.level != session.level || mc.player == null || !mc.player.isAlive()
            || mode.get() != session.mode || !reachable(session.pos) || !session.box.equals(identify(session.pos))
            || InventoryActions.busy()) {
            stop("Storage changed, unavailable or another inventory action is active.");
            return;
        }
        if (menu == null) {
            if (--timeout < 0) {
                stop("Storage did not open or synchronize.");
                return;
            }
            if (mc.gui.screen() == null && mc.player.containerMenu == mc.player.inventoryMenu) return;
            if (!(mc.gui.screen() instanceof ContainerScreen screen) || screen.getMenu() != mc.player.containerMenu
                || screen.getMenu().getRowCount() * 9 != session.box.size()) {
                reset();
                return;
            }
            var initial = contents;
            ChestMenu opened = screen.getMenu();
            if (initial == null || initial.containerId() != opened.containerId || initial.stateId() != opened.getStateId()
                || !opened.getCarried().isEmpty() || !matches(opened, initial.items())) return;
            menu = opened;
            prepare(session);
            return;
        }
        if (!(mc.gui.screen() instanceof ContainerScreen screen) || screen.getMenu() != menu || mc.player.containerMenu != menu) {
            reset();
            return;
        }
        if (delay > 0) delay--;
        if (!matches(menu, expected) || !ItemStack.matches(menu.getCarried(), cursor)) {
            if (!waiting || --timeout <= 0) stop("Inventory changed or sync timed out. Check the cursor before closing.");
            return;
        }
        waiting = false;
        if (delay > 0) return;
        if (moves.isEmpty()) {
            reset();
            if (status.get()) info("Storage transfer complete.");
            if (close.get()) mc.player.closeContainer();
            return;
        }
        advance();
    }

    private static boolean matches(ChestMenu menu, List<ItemStack> stacks) {
        if (menu.slots.size() != stacks.size()) return false;
        for (int i = 0; i < stacks.size(); i++)
            if (!ItemStack.matches(menu.getSlot(i).getItem(), stacks.get(i))) return false;
        return true;
    }

    private void prepare(Opening session) {
        int size = session.box.size();
        if (menu.slots.size() != size + 36) {
            reset();
            return;
        }
        expected = new ArrayList<>();
        menu.slots.forEach(slot -> expected.add(slot.getItem().copy()));
        cursor = ItemStack.EMPTY;
        boolean pull = session.mode == Mode.Pull || session.mode == Mode.Preview && previewPull.get();
        try {
            var parsed = rules.get().stream().filter(s -> !s.isBlank()).map(SortPlan.Rule::parse).toList();
            moves.addAll(SortPlan.plan(expected.subList(0, size + (protectHotbar.get() ? 27 : 36)), size,
                session.destination, pull, parsed, mc.player.getOffhandItem(), new HashSet<>(protectedItems.get())));
        } catch (IllegalArgumentException ex) {
            warning("Invalid rule. Use: group priority keep pull-target item-or-#tag");
            reset();
            return;
        }
        if (session.mode == Mode.Preview || moves.isEmpty()) {
            if (session.mode == Mode.Preview) {
                Map<String, Integer> totals = new LinkedHashMap<>();
                for (var move : moves) totals.merge(expected.get(move.from()).getHoverName().getString(), move.amount(), Integer::sum);
                info("Preview " + (pull ? "Pull " : "Put ") + session.destination + " " + totals);
            } else if (status.get()) info("No eligible transfers.");
            reset();
        }
    }

    private void advance() {
        var move = moves.getFirst();
        ItemStack source = expected.get(move.from());
        ItemStack target = expected.get(move.to());
        if (cursor.isEmpty()) {
            remaining = move.amount();
            cursor = source;
            expected.set(move.from(), ItemStack.EMPTY);
            click(move.from(), false);
        } else if (remaining > 0) {
            boolean single = remaining < Math.min(cursor.getCount(), cursor.getMaxStackSize() - target.getCount());
            int amount = single ? 1 : remaining;
            expected.set(move.to(), cursor.copyWithCount(target.getCount() + amount));
            cursor = cursor.copyWithCount(cursor.getCount() - amount);
            remaining -= amount;
            if (cursor.isEmpty()) moves.removeFirst();
            click(move.to(), single);
        } else {
            expected.set(move.from(), cursor);
            cursor = ItemStack.EMPTY;
            moves.removeFirst();
            click(move.from(), false);
        }
    }

    // Leave the local menu unchanged. Vanilla sends slot and cursor deltas when
    // the client has not predicted them. Never advance on a timer alone.
    private void click(int slot, boolean right) {
        var connection = mc.player.connection;
        ownClick = InventoryActions.pickup(connection, menu, slot, right);
        waiting = true;
        timeout = syncTimeout.get();
        delay = interval.get();
        connection.send(ownClick);
        ownClick = null;
    }

    private void stop(String reason) {
        if (status.get() && mc.player != null && mc.level != null) warning(reason);
        reset();
    }

    private void reset() {
        opening = null;
        contents = null;
        interrupted = waiting = false;
        menu = null;
        expected = null;
        cursor = null;
        moves.clear();
        delay = 0;
    }

    private final List<AABB> markers = new ArrayList<>();
    private ClientLevel markerLevel;

    @Override
    public void onDeactivate() {
        reset();
        markers.clear();
        markerLevel = null;
    }
    @EventHandler private void left(GameLeftEvent event) { onDeactivate(); }

    @EventHandler
    private void draw(Render3DEvent event) {
        if (!render.get() || mc.level != markerLevel) return;
        for (AABB marker : markers) event.renderer.box(marker, Color.CYAN, Color.CYAN, ShapeMode.Lines, 0);
    }

    private void refreshMarkers() {
        markers.clear();
        markerLevel = mc.level;
        String prefix = scope();
        if (prefix == null) return;
        for (String line : storage.get()) {
            if (!line.startsWith(prefix)) continue;
            String[] parts = line.substring(prefix.length()).split("/", 3);
            if (parts.length != 3) continue;
            try {
                BlockPos pos = BlockPos.of(Long.parseLong(parts[0]));
                if (!pos.closerThan(mc.player.blockPosition(), 16)) continue;
                Storage box = identify(pos);
                if (box == null || !line.startsWith(prefix + box.key() + "|")) continue;
                markers.add(new AABB(pos).minmax(new AABB(box.second)));
            } catch (NumberFormatException ignored) {
                // A partially edited registration is inactive.
            }
        }
    }
}
