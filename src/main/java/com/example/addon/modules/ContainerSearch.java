package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import com.mojang.blaze3d.platform.InputConstants;
import meteordevelopment.meteorclient.events.meteor.KeyInputEvent;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.ColorSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.misc.input.KeyAction;
import meteordevelopment.meteorclient.utils.render.color.SettingColor;
import meteordevelopment.orbit.EventHandler;
import meteordevelopment.orbit.EventPriority;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;

public class ContainerSearch extends Module {
    private final SettingGroup group = settings.getDefaultGroup();
    private final Setting<Boolean> remember = flag("remember-query", "Reuse the last query until disabled or disconnected.", false);
    private final Setting<Boolean> sensitive = flag("case-sensitive", "Require matching letter case.", false);
    private final Setting<Boolean> inventory = flag("include-inventory", "Also search your inventory and hotbar.", false);
    private final Setting<Boolean> ids = flag("include-ids", "Match item registry IDs.", true);
    private final Setting<Boolean> tags = flag("include-tags", "Match item tags such as #minecraft:logs.", false);
    private final Setting<Boolean> components = flag("include-components", "Match component IDs such as @minecraft:custom_name.", false);
    private final Setting<Boolean> dim = flag("dim-others", "Dim occupied slots that do not match.", true);
    private final Setting<Boolean> count = flag("match-count", "Show the number of matching slots.", true);
    private final Setting<SettingColor> color = group.add(new ColorSetting.Builder()
        .name("highlight").description("Outline color for matching slots.").defaultValue(new SettingColor(60, 255, 180, 255)).build());
    private String last = "";

    public ContainerSearch() {
        super(AddonTemplate.CATEGORY, "container-search", "Search an open chest, barrel or shulker box. Press Ctrl+F to focus.");
    }

    private Setting<Boolean> flag(String name, String description, boolean value) {
        return group.add(new BoolSetting.Builder().name(name).description(description).defaultValue(value).build());
    }

    @Override
    public void onDeactivate() {
        last = "";
        Screen screen = mc.gui.screen();
        if (screen != null && screen.getFocused() instanceof Field) screen.setFocused(null);
    }

    // Prevent Meteor inventory shortcuts from consuming text before the screen sees it.
    @EventHandler(priority = EventPriority.HIGHEST + 1)
    private void onKey(KeyInputEvent event) {
        Screen screen = mc.gui.screen();
        if (event.action == KeyAction.Release || screen == null || !(screen.getFocused() instanceof Field field)) return;
        field.input(screen, event.input);
        event.cancel();
    }

    public final class Field extends EditBox {
        private final AbstractContainerMenu menu;
        private final Font textFont;
        private ContainerQuery query;
        private int matches;

        public Field(Font font, AbstractContainerMenu menu, int x, int y, String previous) {
            super(font, x, y, 73, 10, Component.literal("Search storage"));
            this.menu = menu;
            textFont = font;
            setBordered(false);
            setHint(Component.literal("Search"));
            setMaxLength(80);
            setResponder(value -> {
                last = remember.get() ? value : "";
                query = value.isBlank() ? null : new ContainerQuery(value, menu.slots.size(), sensitive.get(),
                    inventory.get(), ids.get(), tags.get(), components.get());
            });
            setValue(previous != null ? previous : remember.get() ? last : "");
        }

        public void input(Screen screen, KeyEvent event) {
            if (event.isEscape() || event.isConfirmation()) screen.setFocused(null);
            else if (event.key() == InputConstants.KEY_F && event.hasControlDownWithQuirk()) {
                screen.setFocused(this);
                moveCursorToEnd(false);
                setHighlightPos(0);
            } else keyPressed(event);
        }

        public void drawSlots(GuiGraphicsExtractor graphics) {
            if (query == null) return;
            matches = query.refresh(menu.slots);
            for (var slot : menu.slots) {
                switch (query.result(slot)) {
                    case Match -> graphics.outline(slot.x - 1, slot.y - 1, 18, 18, color.get().getPacked());
                    case Dim -> {
                        if (dim.get()) graphics.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, 0x94000000);
                    }
                }
            }
        }

        public boolean contains(double x, double y) {
            return x >= getX() - 3 && x < getX() + 92 && y >= getY() - 2 && y < getY() + 11;
        }

        public void draw(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
            int x = getX(), y = getY();
            graphics.fill(x - 3, y - 2, x + 92, y + 11, 0xff24272c);
            if (isFocused()) graphics.outline(x - 3, y - 2, 95, 13, color.get().getPacked());
            extractRenderState(graphics, mouseX, mouseY, delta);
            if (query != null && count.get()) {
                String label = Integer.toString(matches);
                graphics.text(textFont, label, x + 89 - textFont.width(label), y, 0xffeeeeee);
            }
        }
    }
}
