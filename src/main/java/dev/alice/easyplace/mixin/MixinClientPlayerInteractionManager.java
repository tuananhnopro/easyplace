package dev.alice.easyplace.mixin;

import dev.alice.easyplace.EasyPlace;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.ActionResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Chỗ duy nhất nối module vào game — tương ứng {@code sF} trong Alice.
 *
 * <p>Alice dùng một event {@code InteractBlockEvent} của client nó. Meteor không có event đó, nên
 * bản dựng lại cắm thẳng vào {@code interactBlock} ở HEAD. Đây cũng chính là lý do module không thể
 * là một module Meteor thuần.
 *
 * <p>{@code order = 900} để các mixin khác của Meteor chạy trước; module cần thấy cú bấm sau khi
 * mọi thứ khác đã có cơ hội sửa nó.
 */
@Mixin(ClientPlayerInteractionManager.class)
public class MixinClientPlayerInteractionManager {
   @Inject(method = "interactBlock", at = @At("HEAD"), cancellable = true, order = 900)
   private void alice$easyPlaceInteract(ClientPlayerEntity player, Hand hand, BlockHitResult hit,
      CallbackInfoReturnable<ActionResult> cir) {
      EasyPlace module = EasyPlace.getInstance();
      if (module == null || !module.isActive()) {
         return;
      }

      if (module.onInteractBlock(hand, hit)) {
         cir.setReturnValue(ActionResult.SUCCESS);
      }
   }
}
