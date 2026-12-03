package dev.blobmod.mixin;

import dev.blobmod.BlobClient;
import dev.blobmod.BlobRender;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerEntityRenderer.class)
public abstract class PlayerEntityRendererMixin
        extends LivingEntityRenderer<AbstractClientPlayerEntity, PlayerEntityModel<AbstractClientPlayerEntity>> {

    // dummy ctor, required by the superclass; never called
    public PlayerEntityRendererMixin(EntityRendererFactory.Context ctx,
                                     PlayerEntityModel<AbstractClientPlayerEntity> model, float shadowRadius) {
        super(ctx, model, shadowRadius);
    }

    @Inject(
        method = "render(Lnet/minecraft/client/network/AbstractClientPlayerEntity;FFLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V",
        at = @At("HEAD"),
        cancellable = true
    )
    private void blobmod$render(AbstractClientPlayerEntity player, float yaw, float tickDelta,
                                MatrixStack matrices, VertexConsumerProvider vcp, int light, CallbackInfo ci) {
        if (!BlobClient.enabled) return;
        if (!BlobRender.draw(player, tickDelta, matrices, vcp, light)) return; // error -> vanilla model
        if (this.hasLabel(player)) {
            this.renderLabelIfPresent(player, player.getDisplayName(), matrices, vcp, light);
        }
        ci.cancel();
    }
}
