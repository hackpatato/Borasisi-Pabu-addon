package com.example.addon.mixin;

import com.example.addon.modules.ContainerSearch;
import com.mojang.blaze3d.platform.InputConstants;
import meteordevelopment.meteorclient.systems.modules.Modules;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.ShulkerBoxScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = AbstractContainerScreen.class, priority = 1050)
public abstract class ContainerSearchMixin extends Screen {
    @Shadow protected int leftPos;
    @Shadow protected int topPos;
    @Shadow protected int inventoryLabelY;
    @Shadow public abstract AbstractContainerMenu getMenu();

    @Unique private ContainerSearch.Field borasisi$field;
    @Unique private String borasisi$previous;
    @Unique private int borasisi$button = -1;

    protected ContainerSearchMixin(Component title) {
        super(title);
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void borasisi$init(CallbackInfo ci) {
        if (borasisi$field != null) borasisi$previous = borasisi$field.getValue();
        borasisi$field = null;
        borasisi$button = -1;
    }

    // Attach after vanilla's initial keyboard focus pass so typing is opt-in.
    @Inject(method = "extractContents", at = @At("HEAD"))
    private void borasisi$refresh(GuiGraphicsExtractor graphics, int x, int y, float delta, CallbackInfo ci) {
        if (!((Object) this instanceof ContainerScreen || (Object) this instanceof ShulkerBoxScreen)) return;
        var module = Modules.get().get(ContainerSearch.class);
        if (module != null && module.isActive()) {
            if (borasisi$field == null) {
                borasisi$field = addWidget(module.new Field(font, getMenu(), leftPos + 77, topPos + inventoryLabelY, borasisi$previous));
            }
        } else if (borasisi$field != null) {
            if (getFocused() == borasisi$field) setFocused(null);
            removeWidget(borasisi$field);
            borasisi$field = null;
        }
        borasisi$previous = null;
    }

    @Inject(method = "extractSlots", at = @At("TAIL"))
    private void borasisi$highlight(GuiGraphicsExtractor graphics, int mouseX, int mouseY, CallbackInfo ci) {
        if (borasisi$field != null) borasisi$field.drawSlots(graphics);
    }

    @Inject(method = "extractContents", at = @At("TAIL"))
    private void borasisi$draw(GuiGraphicsExtractor graphics, int x, int y, float delta, CallbackInfo ci) {
        if (borasisi$field != null) borasisi$field.draw(graphics, x, y, delta);
    }

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void borasisi$key(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
        if (borasisi$field == null) return;
        if (getFocused() == borasisi$field || event.key() == InputConstants.KEY_F && event.hasControlDownWithQuirk()) {
            borasisi$field.input(this, event);
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void borasisi$click(MouseButtonEvent event, boolean twice, CallbackInfoReturnable<Boolean> cir) {
        if (borasisi$field == null) return;
        if (!borasisi$field.contains(event.x(), event.y())) {
            if (getFocused() == borasisi$field) setFocused(null);
            return;
        }
        borasisi$button = event.button();
        setFocused(borasisi$field);
        if (event.button() == InputConstants.MOUSE_BUTTON_RIGHT) borasisi$field.setValue("");
        else borasisi$field.mouseClicked(event, twice);
        cir.setReturnValue(true);
    }

    // A drag originating in the field must never turn into a slot drag or drop.
    @Inject(method = "mouseDragged", at = @At("HEAD"), cancellable = true)
    private void borasisi$drag(MouseButtonEvent event, double dx, double dy, CallbackInfoReturnable<Boolean> cir) {
        if (event.button() != borasisi$button) return;
        if (borasisi$field != null) borasisi$field.mouseDragged(event, dx, dy);
        cir.setReturnValue(true);
    }

    @Inject(method = "mouseReleased", at = @At("HEAD"), cancellable = true)
    private void borasisi$release(MouseButtonEvent event, CallbackInfoReturnable<Boolean> cir) {
        if (event.button() != borasisi$button) return;
        borasisi$button = -1;
        if (borasisi$field != null) borasisi$field.mouseReleased(event);
        cir.setReturnValue(true);
    }
}
