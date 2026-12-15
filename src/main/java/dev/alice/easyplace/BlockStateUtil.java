package dev.alice.easyplace;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.HopperBlock;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.state.property.Properties;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.BlockView;

/**
 * Các hàm thuần tuý mà Alice dùng để so schematic với thế giới thật.
 *
 * <p>Tương ứng {@code va}, {@code vf}, {@code vw} trong class gốc. Không hàm nào đọc setting —
 * chúng chỉ trả lời câu hỏi, không quyết định có nên hỏi hay không.
 */
public final class BlockStateUtil {
   private BlockStateUtil() {
   }

   /**
    * Alice's {@code va}: block này có phải khối đặc, dùng được làm điểm tựa không.
    *
    * <p>Alice không hỏi "có phải full cube" mà hỏi "collision shape có phải full cube" — khác biệt
    * ở chỗ hàng rào, tường, cầu thang đều có outline không đầy đủ nhưng collision thì đầy đủ, nên
    * chúng vẫn là điểm tựa hợp lệ.
    */
   public static boolean isFullSupport(BlockState state, BlockView world, BlockPos pos) {
      if (state == null || state.isAir()) {
         return false;
      }

      return Block.isShapeFullCube(state.getCollisionShape(world, pos));
   }

   /** Alice's {@code vf}: cobweb chặn tia nhìn nhưng vẫn cho đặt qua, nên phải nhận diện riêng. */
   public static boolean isCobweb(BlockState state) {
      return state != null && state.isOf(Blocks.COBWEB);
   }

   /**
    * Alice's {@code vw}: ô này đã "trông như đã đặt xong" chưa.
    *
    * <p>Chỉ so block, không so state. Lý do: server có thể xoay hopper, nối hàng rào, đổi
    * {@code waterlogged} — nếu so cả state thì module sẽ đặt lại mãi một ô mà server đã chấp nhận.
    * Hướng của block có state riêng để xử lý ({@code uL}).
    */
   public static boolean looksPlaced(BlockState expected, BlockState actual) {
      if (expected == null || actual == null) {
         return false;
      }

      return expected.getBlock() == actual.getBlock();
   }

   /**
    * Phân loại một ô. Đây là bản gộp của ba phép so sánh rải rác trong {@code sI}/{@code sZ}.
    *
    * <p>Thứ tự kiểm tra quan trọng: "thay thế được" phải đứng trước "đã đúng", vì cỏ và tuyết phủ
    * có state khác block đích nhưng vẫn phải bị coi là ô trống để đặt đè lên.
    */
   public static TargetStatus classify(BlockState expected, BlockState actual) {
      if (expected == null || actual == null) {
         return TargetStatus.MISSING;
      }

      if (actual.isAir() || actual.isReplaceable()) {
         return TargetStatus.MISSING;
      }

      if (looksPlaced(expected, actual)) {
         return TargetStatus.CORRECT;
      }

      return TargetStatus.WRONG;
   }

   /**
    * Alice's {@code uY} → phần "state này có phải dạng đặt được chính" hay không.
    *
    * <p>Một số block có nhiều state cho cùng một vị trí (nước chảy, dây leo, cửa đôi). Chỉ state
    * "primary" mới được coi là mục tiêu; nếu không, module sẽ cố đặt nửa dưới của một cánh cửa
    * xuống một ô mà nửa trên đã có.
    */
   public static boolean isPrimaryPlacementState(BlockState state) {
      if (state == null || state.isAir()) {
         return false;
      }

      if (state.contains(Properties.DOUBLE_BLOCK_HALF)
         && state.get(Properties.DOUBLE_BLOCK_HALF) == net.minecraft.block.enums.DoubleBlockHalf.UPPER) {
         return false;
      }

      return true;
   }

   /**
    * Item nào đặt ra được state này.
    *
    * <p>Trả {@code null} khi block không có item tương ứng (lệnh, chất lỏng, block chỉ sinh ra
    * bằng cấu trúc). Alice coi đó là "không thể đặt" chứ không phải lỗi.
    */
   public static BlockItem itemFor(BlockState state) {
      if (state == null || state.isAir()) {
         return null;
      }

      Block block = state.getBlock();
      if (block.asItem() instanceof BlockItem item && item.getBlock() == block) {
         return item;
      }

      return null;
   }

   /** Stack trong tay có đặt ra được state này không. */
   public static boolean stackMatches(ItemStack stack, BlockState expected) {
      if (stack == null || stack.isEmpty() || expected == null) {
         return false;
      }

      if (!(stack.getItem() instanceof BlockItem item)) {
         return false;
      }

      return item.getBlock() == expected.getBlock();
   }

   /**
    * Hướng mà một hopper cần có để đẩy vào {@code into}.
    *
    * <p>Hopper không dùng {@code FACING} để chỉ hướng nhìn mà chỉ hướng đẩy, nên khi đặt cạnh
    * chest thì phải xoay cho {@code FACING} trỏ vào chest. Đây là lý do Alice có hẳn một pass
    * riêng ({@code uL}) chỉ để sửa việc này.
    */
   public static Direction hopperFacingTowards(BlockPos hopperPos, BlockPos into) {
      if (hopperPos == null || into == null) {
         return Direction.DOWN;
      }

      BlockPos delta = into.subtract(hopperPos);
      for (Direction direction : Direction.values()) {
         if (direction.getVector().equals(delta)) {
            return direction;
         }
      }

      return Direction.DOWN;
   }

   /** State của một hopper đã xoay đúng hướng chưa. */
   public static boolean hopperFacingOk(BlockState state, BlockPos pos, BlockPos into) {
      if (state == null || !state.contains(HopperBlock.FACING)) {
         return true;
      }

      return state.get(HopperBlock.FACING) == hopperFacingTowards(pos, into);
   }
}
