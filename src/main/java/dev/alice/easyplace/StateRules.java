package dev.alice.easyplace;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.state.property.Properties;
import net.minecraft.util.math.Direction;

/**
 * Quy tắc "nhìn vào đâu để block mọc ra đúng hướng" — Alice's {@code uW}/{@code uX} (tên không đọc
 * được, chỉ đọc được bảng tra).
 *
 * <p>Minecraft đặt hướng của block theo <em>hướng người chơi nhìn</em>, không theo mặt bị bấm. Vì
 * vậy muốn một cầu thang quay về phía bắc thì phải đứng ở phía nam mà nhìn lên nó, và muốn một
 * hopper chúc xuống thì phải bấm vào mặt trên. Bảng này mã hoá đúng những quan hệ đó.
 *
 * <p>Trả {@code null} nghĩa là "block này không quan tâm hướng" — khi đó module dùng mặt gần nhất.
 */
public final class StateRules {
   private StateRules() {
   }

   /**
    * Hướng cần nhìn để block đặt ra khớp state mong muốn.
    *
    * <p>Đây là mặt mà hit phải nằm trên: bấm vào mặt {@code DOWN} của block tựa (tức nhìn từ dưới
    * lên) làm block mọc ra với {@code FACING} hướng lên trên.
    */
   public static Direction lookFor(BlockState expected) {
      if (expected == null || expected.isAir()) {
         return null;
      }

      // Cầu thang: FACING là hướng dốc xuống, và nó ngược với hướng người chơi nhìn.
      if (expected.contains(Properties.HORIZONTAL_FACING) && isStairLike(expected)) {
         return expected.get(Properties.HORIZONTAL_FACING).getOpposite();
      }

      // Hopper: FACING là hướng đẩy, đặt bằng cách bấm vào mặt đối diện.
      if (expected.contains(Properties.HOPPER_FACING)) {
         return expected.get(Properties.HOPPER_FACING).getOpposite();
      }

      // Piston, dispenser, dropper, observer: cùng quy tắc với hopper.
      if (expected.contains(Properties.FACING) && isFacingBlock(expected)) {
         return expected.get(Properties.FACING).getOpposite();
      }

      // Log/pillar: AXIS quyết định, đặt bằng cách bấm vào mặt trên hoặc dưới.
      if (expected.contains(Properties.AXIS) && isPillar(expected)) {
         return switch (expected.get(Properties.AXIS)) {
            case Y -> Direction.UP;
            case X -> Direction.EAST;
            case Z -> Direction.SOUTH;
         };
      }

      return null;
   }

   /**
    * Hướng nhìn cho block phẳng (slab, carpet, snow layer).
    *
    * <p>Những block này phân biệt "nửa trên" và "nửa dưới" bằng {@code DOUBLE_BLOCK_HALF} hoặc
    * {@code LAYERS}, và cả hai đều đọc từ mặt bị bấm: bấm mặt trên thì ra nửa dưới, bấm mặt dưới
    * thì ra nửa trên.
    */
   public static Direction flatLookFor(BlockState expected) {
      if (expected == null || expected.isAir()) {
         return null;
      }

      if (expected.contains(Properties.SLAB_TYPE)) {
         return switch (expected.get(Properties.SLAB_TYPE)) {
            case BOTTOM -> Direction.UP;
            case TOP -> Direction.DOWN;
            case DOUBLE -> null;
         };
      }

      if (expected.contains(Properties.LAYERS)) {
         // Snow layer đầy (8 lớp) là khối đặc, không còn phân biệt nửa.
         return expected.get(Properties.LAYERS) >= 8 ? null : Direction.UP;
      }

      return null;
   }

   /**
    * Mặt mà hit phải nằm trên để block mọc ra đúng hướng.
    *
    * <p>Chú ý: {@link #lookFor} trả về hướng <em>người chơi nhìn</em>; hàm này trả về hướng
    * <em>mặt bị bấm</em>. Hai thứ ngược nhau, và trộn lẫn chúng là lỗi làm cầu thang quay sai
    * hướng.
    */
   public static Direction placeFaceFor(BlockState expected) {
      Direction look = lookFor(expected);
      return look == null ? null : look.getOpposite();
   }

   private static boolean isStairLike(BlockState state) {
      return state.getBlock() instanceof net.minecraft.block.StairsBlock
         || state.getBlock() instanceof net.minecraft.block.TrapdoorBlock
         || state.getBlock() instanceof net.minecraft.block.FenceGateBlock
         || state.getBlock() instanceof net.minecraft.block.DoorBlock;
   }

   private static boolean isFacingBlock(BlockState state) {
      return state.getBlock() instanceof net.minecraft.block.PistonBlock
         || state.getBlock() instanceof net.minecraft.block.DispenserBlock
         || state.getBlock() instanceof net.minecraft.block.DropperBlock
         || state.getBlock() instanceof net.minecraft.block.ObserverBlock
         || state.getBlock() instanceof net.minecraft.block.EndPortalFrameBlock
         || state.getBlock() instanceof net.minecraft.block.CarvedPumpkinBlock;
   }

   private static boolean isPillar(BlockState state) {
      return state.isOf(Blocks.OAK_LOG) || state.isOf(Blocks.STONE)
         || state.contains(Properties.AXIS);
   }
}
