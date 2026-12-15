package dev.alice.easyplace;

import net.minecraft.block.BlockState;

/**
 * Kết quả phân loại một ô theo schematic.
 *
 * <p>Tên enum gốc trong Alice không đọc được (bị làm rối), nhưng bytecode của hàm phân loại
 * chỉ rẽ được đúng ba nhánh này — không có nhánh thứ tư.
 */
public enum TargetStatus {
   /** Ô đã đúng như schematic. Không cần làm gì. */
   CORRECT,

   /** Ô đang có block khác. Phải phá trước, nên module bỏ qua chứ không đè. */
   WRONG,

   /** Ô trống hoặc thay thế được. Đây là ứng viên để đặt. */
   MISSING
}
