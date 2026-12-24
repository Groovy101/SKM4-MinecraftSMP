package dev.skm4.peek.mixin;

import dev.skm4.peek.client.Recorder;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Only listens. Outside a recording, which is nearly always, each of these is one look at a boolean. */
@Mixin(GuiGraphics.class)
public abstract class GuiGraphicsMixin {
    @Inject(method = "blitSprite(Lnet/minecraft/resources/ResourceLocation;IIIII)V", at = @At("HEAD"))
    private void skm4peek$sprite(ResourceLocation sprite, int x, int y, int z, int w, int h, CallbackInfo ci) {
        if (Recorder.on) Recorder.sprite((GuiGraphics) (Object) this, sprite, x, y, w, h);
    }

    @Inject(method = "blitSprite(Lnet/minecraft/resources/ResourceLocation;IIIIIIIII)V", at = @At("HEAD"))
    private void skm4peek$part(ResourceLocation sprite, int tw, int th, int u, int v, int x, int y, int z, int w, int h, CallbackInfo ci) {
        if (Recorder.on) Recorder.spritePart((GuiGraphics) (Object) this, sprite, tw, th, u, v, x, y, w, h);
    }

    @Inject(method = "blit(IIIIILnet/minecraft/client/renderer/texture/TextureAtlasSprite;)V", at = @At("HEAD"))
    private void skm4peek$block(int x, int y, int z, int w, int h, TextureAtlasSprite sprite, CallbackInfo ci) {
        if (Recorder.on) Recorder.blockSprite((GuiGraphics) (Object) this, sprite, x, y, w, h, 1, 1, 1, 1);
    }

    @Inject(method = "blit(IIIIILnet/minecraft/client/renderer/texture/TextureAtlasSprite;FFFF)V", at = @At("HEAD"))
    private void skm4peek$tinted(int x, int y, int z, int w, int h, TextureAtlasSprite sprite, float r, float g, float b, float a, CallbackInfo ci) {
        if (Recorder.on) Recorder.blockSprite((GuiGraphics) (Object) this, sprite, x, y, w, h, r, g, b, a);
    }

    @Inject(method = {"blitSprite(Lnet/minecraft/resources/ResourceLocation;IIIII)V", "blitSprite(Lnet/minecraft/resources/ResourceLocation;IIIIIIIII)V",
            "blit(IIIIILnet/minecraft/client/renderer/texture/TextureAtlasSprite;)V", "blit(IIIIILnet/minecraft/client/renderer/texture/TextureAtlasSprite;FFFF)V"}, at = @At("RETURN"))
    private void skm4peek$done(CallbackInfo ci) {
        if (Recorder.on) Recorder.leave();
    }

    @Inject(method = "innerBlit(Lnet/minecraft/resources/ResourceLocation;IIIIIFFFF)V", at = @At("HEAD"))
    private void skm4peek$blit(ResourceLocation texture, int x1, int x2, int y1, int y2, int z, float u0, float u1, float v0, float v1, CallbackInfo ci) {
        if (Recorder.on) Recorder.texture((GuiGraphics) (Object) this, texture, x1, x2, y1, y2, u0, u1, v0, v1, 1, 1, 1, 1);
    }

    @Inject(method = "innerBlit(Lnet/minecraft/resources/ResourceLocation;IIIIIFFFFFFFF)V", at = @At("HEAD"))
    private void skm4peek$blitTinted(ResourceLocation texture, int x1, int x2, int y1, int y2, int z, float u0, float u1, float v0, float v1, float r, float g, float b, float a, CallbackInfo ci) {
        if (Recorder.on) Recorder.texture((GuiGraphics) (Object) this, texture, x1, x2, y1, y2, u0, u1, v0, v1, r, g, b, a);
    }

    // The overlay type is the light on the slot under the mouse, which watchers see anyway.
    @Inject(method = "fill(Lnet/minecraft/client/renderer/RenderType;IIIIII)V", at = @At("HEAD"))
    private void skm4peek$fill(RenderType type, int x1, int y1, int x2, int y2, int z, int colour, CallbackInfo ci) {
        if (Recorder.on && type != RenderType.guiOverlay()) Recorder.fill((GuiGraphics) (Object) this, x1, y1, x2, y2, colour, colour);
    }

    @Inject(method = "fillGradient(Lnet/minecraft/client/renderer/RenderType;IIIIIII)V", at = @At("HEAD"))
    private void skm4peek$gradient(RenderType type, int x1, int y1, int x2, int y2, int from, int to, int z, CallbackInfo ci) {
        if (Recorder.on && type != RenderType.guiOverlay()) Recorder.fill((GuiGraphics) (Object) this, x1, y1, x2, y2, from, to);
    }

    @Inject(method = "drawString(Lnet/minecraft/client/gui/Font;Ljava/lang/String;FFIZ)I", at = @At("HEAD"))
    private void skm4peek$text(Font font, String text, float x, float y, int colour, boolean shadow, CallbackInfoReturnable<Integer> cir) {
        if (Recorder.on && text != null) Recorder.text((GuiGraphics) (Object) this, text, x, y, colour, shadow);
    }

    @Inject(method = "drawString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;FFIZ)I", at = @At("HEAD"))
    private void skm4peek$text(Font font, FormattedCharSequence text, float x, float y, int colour, boolean shadow, CallbackInfoReturnable<Integer> cir) {
        if (Recorder.on) Recorder.text((GuiGraphics) (Object) this, text, x, y, colour, shadow);
    }

    @Inject(method = "renderItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/ItemStack;IIII)V", at = @At("HEAD"))
    private void skm4peek$item(LivingEntity entity, Level level, ItemStack stack, int x, int y, int seed, int z, CallbackInfo ci) {
        if (Recorder.on) Recorder.item((GuiGraphics) (Object) this, stack, x, y);
    }
}
