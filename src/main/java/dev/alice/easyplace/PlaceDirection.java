package dev.alice.easyplace;

/**
 * Hướng đặt — Alice's setting {@code rR}.
 *
 * <p>{@code AUTO} là mặc định: hướng lấy từ state của schematic. Năm giá trị còn lại khoá hướng
 * theo mặt, dùng khi người chơi muốn đặt một hàng cầu thang cùng quay một phía mà schematic không
 * ghi rõ.
 */
public enum PlaceDirection {
   /** Đọc hướng từ schematic. */
   AUTO,
   UP,
   DOWN,
   NORTH,
   SOUTH,
   EAST,
   WEST;

   /** Có phải chế độ cố định hướng không. */
   public boolean isFixed() {
      return this != AUTO;
   }

   /** Hướng tương ứng, hoặc {@code null} với {@link #AUTO}. */
   public net.minecraft.util.math.Direction toDirection() {
      return switch (this) {
         case AUTO -> null;
         case UP -> net.minecraft.util.math.Direction.UP;
         case DOWN -> net.minecraft.util.math.Direction.DOWN;
         case NORTH -> net.minecraft.util.math.Direction.NORTH;
         case SOUTH -> net.minecraft.util.math.Direction.SOUTH;
         case EAST -> net.minecraft.util.math.Direction.EAST;
         case WEST -> net.minecraft.util.math.Direction.WEST;
      };
   }
}
