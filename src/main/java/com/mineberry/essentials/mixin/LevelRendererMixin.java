package com.mineberry.essentials.mixin;

import com.mineberry.essentials.render.WorldMarkers;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.gizmos.Gizmos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Runs the in-world marker hooks right after the per-frame gizmo collector has been installed,
 * which is where 26.x's LevelRenderEvents.BEFORE_GIZMOS sits. On 1.21.11 no Fabric event fires
 * at that point, so we inject here and hand control to {@link WorldMarkers}.
 */
@Mixin(LevelRenderer.class)
public class LevelRendererMixin {

    @Inject(method = "collectPerFrameGizmos", at = @At("RETURN"))
    private void mineberry$collectWorldMarkers(CallbackInfoReturnable<Gizmos.TemporaryCollection> cir) {
        WorldMarkers.renderAll();
    }
}
