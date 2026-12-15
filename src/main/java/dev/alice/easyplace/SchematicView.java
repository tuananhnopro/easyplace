package dev.alice.easyplace;

import net.minecraft.block.BlockState;
import net.minecraft.util.math.BlockPos;

/**
 * Cầu nối tới schematic đang chiếu.
 *
 * <p>Alice đọc schematic qua Litematica. Bản dựng lại này không phụ thuộc Litematica — nó chỉ định
 * nghĩa một interface nhỏ, và {@link #current()} trả {@code null} khi không có gì đang chiếu. Nhờ
 * vậy module vẫn chạy được ở chế độ "không có schematic" (lấy block đang cầm làm kỳ vọng).
 *
 * <p>Muốn cắm Litematica vào thì chỉ cần một implementation đọc
 * {@code Litematica.getSchematicPlacementManager()} và trả state ở đây.
 */
public interface SchematicView {
   /** Schematic đang chiếu, hoặc {@code null}. */
   static SchematicView current() {
      return Holder.INSTANCE;
   }

   /** Cắm implementation. Gọi từ mod tích hợp Litematica lúc khởi động. */
   static void install(SchematicView view) {
      Holder.INSTANCE = view;
   }

   /** {@code pos} có nằm trong vùng schematic không. */
   boolean contains(BlockPos pos);

   /** State schematic muốn ở {@code pos}. Chỉ gọi sau khi {@link #contains} trả true. */
   BlockState stateAt(BlockPos pos);

   /** Giữ implementation hiện tại. */
   final class Holder {
      private static volatile SchematicView INSTANCE;

      private Holder() {
      }
   }
}
