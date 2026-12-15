package dev.alice.easyplace;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.block.BlockState;
import net.minecraft.util.math.BlockPos;

/**
 * Sổ ghi những block module vừa đặt — Alice's {@code gU}.
 *
 * <p>Vì sao cần một cái sổ thay vì chỉ hỏi thế giới: client gửi packet đặt block rồi mới nhận lại
 * {@code BlockUpdate} từ server. Trong khoảng trễ đó, thế giới phía client vẫn chưa có block, nên
 * nếu không có sổ thì:
 *
 * <ul>
 *   <li>pass dependency sẽ không dám đặt block thứ hai lên block thứ nhất (vì nó "chưa tồn tại"),</li>
 *   <li>pass aura sẽ đặt lại đúng ô đó mỗi tick cho tới khi packet về, đốt sạch stack.</li>
 * </ul>
 *
 * <p>Sổ có hạn 40 tick. Quá hạn thì entry bị bỏ, vì nếu server không xác nhận trong 2 giây thì
 * hoặc là packet mất, hoặc là block đã bị phá — cả hai đều có nghĩa "đừng tin entry này nữa".
 */
public final class PlacementBook {
   /** Alice's {@code ja}: số tick một entry còn sống. */
   public static final int LIFETIME_TICKS = 40;

   /** Vị trí → tick ghi sổ. State không lưu vì {@link BlockStateUtil#looksPlaced} chỉ so block. */
   private final Map<BlockPos, Entry> entries = new HashMap<>();

   /** Một dòng trong sổ. */
   public record Entry(BlockState state, long tick) {
   }

   /** Alice's {@code up}: bỏ những entry đã quá hạn. */
   public void prune(long now) {
      this.entries.entrySet().removeIf(entry -> now - entry.getValue().tick() > LIFETIME_TICKS);
   }

   /** Ghi một lần đặt. Ghi đè entry cũ nếu có — lần đặt sau là lần đáng tin hơn. */
   public void record(BlockPos pos, BlockState state, long now) {
      if (pos == null || state == null) {
         return;
      }

      this.entries.put(pos.toImmutable(), new Entry(state, now));
   }

   /**
    * Ô này có đang nằm trong sổ không.
    *
    * <p>Đây là câu hỏi mà {@code uF} hỏi để từ chối một điểm tựa: một block do chính module vừa
    * đặt không được dùng làm điểm tựa cho lần đặt kế tiếp trong cùng một tick, nếu không hai ô
    * cạnh nhau sẽ nâng nhau lên vô hạn.
    */
   public boolean contains(BlockPos pos) {
      return pos != null && this.entries.containsKey(pos.toImmutable());
   }

   /**
    * Ô này có trong sổ và state đã ghi không phải không khí.
    *
    * <p>Đây là nhánh thứ hai của {@code uG} — cổng dependency. Một block vừa đặt tuy chưa có trên
    * client nhưng chắc chắn sẽ có, nên được coi là điểm tựa hợp lệ ngay.
    */
   public boolean isPendingSolid(BlockPos pos) {
      Entry entry = pos == null ? null : this.entries.get(pos.toImmutable());
      return entry != null && entry.state() != null && !entry.state().isAir();
   }

   /** State đã ghi cho ô này, hoặc {@code null}. */
   public BlockState stateAt(BlockPos pos) {
      Entry entry = pos == null ? null : this.entries.get(pos.toImmutable());
      return entry == null ? null : entry.state();
   }

   /**
    * Ô này đã được đặt đúng block mong muốn chưa, theo sổ.
    *
    * <p>Dùng ở pass dependency để biết một lần đặt đã "thành công" hay chưa mà không phải chờ
    * packet từ server.
    */
   public boolean matches(BlockPos pos, BlockState expected) {
      BlockState recorded = this.stateAt(pos);
      return BlockStateUtil.looksPlaced(expected, recorded);
   }

   /** Xoá một entry. Gọi khi biết chắc lần đặt đã thất bại. */
   public void forget(BlockPos pos) {
      if (pos != null) {
         this.entries.remove(pos.toImmutable());
      }
   }

   /**
    * Mọi vị trí đang có trong sổ.
    *
    * <p>Pass {@code uL} cần duyệt qua sổ để tìm hopper vừa đặt. Trả một bản sao chứ không phải view
    * sống, vì {@code uL} có thể ghi sổ trong lúc duyệt.
    */
   public java.util.Set<BlockPos> positions() {
      return new java.util.HashSet<>(this.entries.keySet());
   }

   /** Alice's {@code vx}: đổi world thì sổ vô nghĩa. */
   public void clear() {
      this.entries.clear();
   }

   public int size() {
      return this.entries.size();
   }
}
