package dev.alice.easyplace;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.block.BlockState;
import net.minecraft.block.ShapeContext;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.RaycastContext;

/**
 * Nửa hình học của Easy Place — port từ {@code vp}, {@code vm}, {@code vl}, {@code vk}, {@code vj},
 * {@code vn}, {@code vo}, {@code uB}, {@code uC}, {@code uD}, {@code uF}, {@code uG},
 * {@code getPlacePos}.
 *
 * <p>Mỗi hàm ở đây trả lời đúng một câu hỏi mà pipeline đặt ra: mặt nào của block này bấm được, từ
 * đâu, và kết quả có còn trong tầm với không. Không hàm nào đọc setting.
 */
public final class FaceSolver {
   /** Alice's {@code vm}: độ lệch mẫu, tính theo block. */
   public static final double PROBE_OFFSET = 0.32;
   /** Alice's {@code uB}: ba mức phạt, tính theo bình phương khoảng cách. */
   public static final double SCORE_OFFSCREEN = 1000.0;
   public static final double SCORE_BLOCKED = 4000.0;
   public static final double SCORE_Y_AXIS = 2000.0;

   private FaceSolver() {
   }

   /** Alice's {@code vp}. Tâm một mặt, trong hệ toạ độ của chính block đó. */
   public static Vec3d faceCentre(BlockPos pos, Direction face) {
      return new Vec3d(
         pos.getX() + 0.5 + face.getOffsetX() * 0.5,
         pos.getY() + 0.5 + face.getOffsetY() * 0.5,
         pos.getZ() + 0.5 + face.getOffsetZ() * 0.5
      );
   }

   /**
    * Alice's {@code vm}. Năm mẫu: tâm, rồi ±offset theo hai trục <em>không</em> phải pháp tuyến.
    *
    * <p>Không lấy mẫu theo pháp tuyến vì làm vậy điểm mẫu sẽ nằm ngoài mặt, và tia kiểm tra sẽ đâm
    * vào chính block đó thay vì block tựa.
    */
   public static Vec3d[] faceProbes(BlockPos pos, Direction face) {
      Vec3d centre = faceCentre(pos, face);
      double o = PROBE_OFFSET;
      int nx = face.getOffsetX();
      int ny = face.getOffsetY();
      int nz = face.getOffsetZ();

      Vec3d[] samples = new Vec3d[5];
      samples[0] = centre;
      int slot = 1;
      if (nx == 0) {
         samples[slot++] = centre.add(o, 0.0, 0.0);
         samples[slot++] = centre.add(-o, 0.0, 0.0);
      }

      if (ny == 0) {
         samples[slot++] = centre.add(0.0, o, 0.0);
         samples[slot++] = centre.add(0.0, -o, 0.0);
      }

      if (nz == 0) {
         samples[slot++] = centre.add(0.0, 0.0, o);
         samples[slot] = centre.add(0.0, 0.0, -o);
      }

      return samples;
   }

   /**
    * Alice's {@code uF}: điểm tựa phải đã tải, phải có hình, và không phải block module vừa đặt.
    *
    * <p>Nửa "không phải block module vừa đặt" là thứ chặn hai ô cạnh nhau nâng nhau lên mãi.
    */
   public static boolean isValidSupport(PlacementContext ctx, BlockPos pos) {
      if (pos == null || !ctx.world().isChunkLoaded(pos)) {
         return false;
      }

      if (ctx.book().contains(pos)) {
         return false;
      }

      BlockState state = ctx.world().getBlockState(pos);
      return !state.isAir() && !state.isReplaceable();
   }

   /**
    * Alice's {@code uG}: cổng chọn mặt.
    *
    * <p>Hai đường qua. Hoặc là điểm tựa hợp lệ bình thường, hoặc — khi bật dependency sync — sổ đã
    * ghi một entry không-phải-không-khí cho ô đó, tức là block module vừa đặt và đang chờ server.
    * Nhánh thứ hai là lý do việc đặt nối tiếp chạy được: block vừa đặt chưa có trên client nhưng
    * module biết chắc nó sẽ có.
    */
   public static boolean isUsableSupport(PlacementContext ctx, BlockPos pos) {
      if (isValidSupport(ctx, pos)) {
         return true;
      }

      return ctx.dependencySync() && pos != null && ctx.book().isPendingSolid(pos);
   }

   /**
    * Alice's {@code vl}. Dựng một hit giả trên một mặt của {@code pos}.
    *
    * <p>Block tựa là {@code pos.offset(face)}, và hit được báo trên mặt <em>đối diện</em> của block
    * tựa. Đó chính là hình học mà một cú bấm thật tạo ra từ bên ngoài: client nêu tên block nó
    * chạm và phía mà tia đi vào. Báo theo cách khác là server sẽ từ chối với lý do "hit không thể".
    */
   public static BlockHitResult faceHit(PlacementContext ctx, BlockPos pos, Direction face) {
      BlockPos support = pos.offset(face);
      if (!isUsableSupport(ctx, support)) {
         return null;
      }

      Direction into = face.getOpposite();
      return new BlockHitResult(faceCentre(support, into), into, support, false);
   }

   /**
    * Alice's {@code vk}. Mẫu gần nhất trên một mặt mà mắt thực sự nhìn thấy.
    *
    * <p>Mẫu được thử lần lượt và mẫu gần nhất thắng, nên một mặt nhìn nghiêng sẽ trả về góc gần
    * nhất của nó chứ không phải tâm hình học.
    */
   public static BlockHitResult hitOnFace(PlacementContext ctx, BlockPos pos, Direction face) {
      if (ctx.player() == null || face == null) {
         return null;
      }

      BlockPos support = pos.offset(face);
      if (!isUsableSupport(ctx, support)) {
         return null;
      }

      Direction into = face.getOpposite();
      Vec3d eye = ctx.player().getEyePos();
      BlockHitResult best = null;
      double bestDistance = Double.MAX_VALUE;

      for (Vec3d sample : faceProbes(support, into)) {
         if (!hasSightLine(ctx, support, sample)) {
            continue;
         }

         double distance = eye.squaredDistanceTo(sample);
         if (distance < bestDistance) {
            bestDistance = distance;
            best = new BlockHitResult(sample, into, support, false);
         }
      }

      return best;
   }

   /**
    * Alice's {@code uB}. Quét mặt có chấm điểm.
    *
    * <p>Khác {@link #bestHitFor} ở chỗ mặt không chỉ được nhận hay loại — mỗi ứng viên bị tính một
    * giá và giá thấp nhất thắng. Mặt ưu tiên cắt ngang toàn bộ vòng quét khi nó thành công, nên
    * một block phụ thuộc hướng vẫn giữ đúng hướng kể cả khi mặt khác gần hơn.
    *
    * <p>Ba mức phạt là của bản gốc:
    * <ul>
    *   <li>{@code 1000} khi hướng nhìn của người chơi không trỏ vào block — một mặt người chơi
    *       không nhìn tốn thêm một block khoảng cách, nên mặt xa hơn nhưng nhìn thấy vẫn thắng.</li>
    *   <li>{@code 4000} khi {@code penaliseHidden} bật và block tại chỗ bấm là khối đặc, tức mặt
    *       đó bị chôn trong địa hình.</li>
    *   <li>{@code 2000} khi {@code preferYAxis} bật và mặt không nằm ngang, đẩy vòng quét về phía
    *       mặt trên và mặt dưới.</li>
    * </ul>
    *
    * @param skipCobweb bỏ hẳn hit mà block bị bấm là cobweb
    * @param penaliseHidden có cộng mức phạt mặt bị chôn không
    * @param preferYAxis có ưu tiên mặt trên/dưới không
    */
   public static BlockHitResult scoredHitFor(PlacementContext ctx, BlockPos pos, Direction preferred,
      boolean fallback, boolean skipCobweb, boolean penaliseHidden, boolean preferYAxis) {
      if (ctx.player() == null) {
         return null;
      }

      if (preferred != null) {
         BlockHitResult hit = hitOnFace(ctx, pos, preferred);
         if (hit != null || !fallback) {
            return hit;
         }
      }

      Vec3d eye = ctx.player().getEyePos();
      BlockHitResult best = null;
      double bestCost = Double.MAX_VALUE;

      for (Direction face : Direction.values()) {
         BlockHitResult hit = hitOnFace(ctx, pos, face);
         if (hit == null) {
            continue;
         }

         BlockPos clicked = hit.getBlockPos();
         if (skipCobweb && BlockStateUtil.isCobweb(ctx.world().getBlockState(clicked))) {
            continue;
         }

         double cost = eye.squaredDistanceTo(hit.getPos());
         if (!sightLineHitsBlock(ctx, hit.getPos(), clicked)) {
            cost += SCORE_OFFSCREEN;
         }

         if (penaliseHidden && BlockStateUtil.isFullSupport(ctx.world().getBlockState(clicked), ctx.world(), clicked)) {
            cost += SCORE_BLOCKED;
         }

         if (preferYAxis && face.getAxis() != Direction.Axis.Y) {
            cost += SCORE_Y_AXIS;
         }

         if (cost < bestCost) {
            bestCost = cost;
            best = hit;
         }
      }

      return best;
   }

   /**
    * Alice's {@code vj}. {@code preferred} là mặt schematic muốn; {@code fallback} nói có quét
    * tiếp năm mặt còn lại khi nó thất bại không.
    *
    * <p>Cờ này là ranh giới giữa "đặt đúng như schematic" và "đặt sao cho vừa": khi tắt fallback,
    * một block có mặt mong muốn không với tới được sẽ bị bỏ qua hoàn toàn — đúng hành vi mà một
    * công trình phụ thuộc hướng cần.
    */
   public static BlockHitResult bestHitFor(PlacementContext ctx, BlockPos pos, Direction preferred, boolean fallback) {
      if (ctx.player() == null) {
         return null;
      }

      if (preferred != null) {
         BlockHitResult hit = hitOnFace(ctx, pos, preferred);
         if (hit != null || !fallback) {
            return hit;
         }
      }

      Vec3d eye = ctx.player().getEyePos();
      BlockHitResult best = null;
      double bestDistance = Double.MAX_VALUE;

      for (Direction face : Direction.values()) {
         BlockHitResult hit = hitOnFace(ctx, pos, face);
         if (hit == null) {
            continue;
         }

         double distance = eye.squaredDistanceTo(hit.getPos());
         if (distance < bestDistance) {
            bestDistance = distance;
            best = hit;
         }
      }

      return best;
   }

   /**
    * Alice's {@code vn}: kiểm tra tầm với, rồi bắn tia từ mắt tới mẫu.
    *
    * <p>Tia dùng outline của block và bỏ qua chất lỏng, nên nước và cỏ không bao giờ bị tính là vật
    * cản. Chỉ hit {@code BLOCK} trên đúng block tựa mới đạt; trượt là hỏng. Khắt khe hơn cách coi
    * "trượt = thông thoáng", và đó là điều Alice làm — trường hợp trượt chỉ xảy ra khi điểm mẫu nằm
    * trong hình học, mà như vậy thì không bấm được.
    */
   public static boolean hasSightLine(PlacementContext ctx, BlockPos expected, Vec3d sample) {
      if (ctx.player() == null || sample == null) {
         return false;
      }

      if (!withinReach(ctx.player(), sample)) {
         return false;
      }

      Vec3d eye = ctx.player().getEyePos();
      BlockHitResult trace = ctx.world().raycast(new RaycastContext(
         eye, sample, RaycastContext.ShapeType.OUTLINE, RaycastContext.FluidHandling.NONE, ctx.player()));

      if (trace == null || trace.getType() != HitResult.Type.BLOCK) {
         return false;
      }

      return trace.getBlockPos().equals(expected);
   }

   /**
    * Alice's {@code tz}, rút gọn về phán quyết: tia từ mắt tới {@code point} có cắm vào
    * {@code expected} trước khi cắm vào chỗ khác không.
    */
   private static boolean sightLineHitsBlock(PlacementContext ctx, Vec3d point, BlockPos expected) {
      if (ctx.player() == null || point == null || expected == null) {
         return false;
      }

      Vec3d eye = ctx.player().getEyePos();
      BlockHitResult trace = ctx.world().raycast(new RaycastContext(
         eye, point, RaycastContext.ShapeType.OUTLINE, RaycastContext.FluidHandling.NONE, ctx.player()));
      return trace != null && trace.getType() == HitResult.Type.BLOCK && trace.getBlockPos().equals(expected);
   }

   /** Alice's {@code vo}. Bình phương khoảng cách so với tầm tương tác, không phải tầm block. */
   public static boolean withinReach(net.minecraft.entity.player.PlayerEntity player, Vec3d point) {
      if (player == null || point == null) {
         return false;
      }

      double reach = player.getBlockInteractionRange();
      return player.getEyePos().squaredDistanceTo(point) <= reach * reach;
   }

   /**
    * Alice's {@code getPlacePos}.
    *
    * <p>Block bị bấm mà thay thế được (cỏ, tuyết, chất lỏng) thì chính nó là mục tiêu — đó là cách
    * đặt chồng lên. Ngược lại mục tiêu là ô kề theo mặt bị bấm.
    *
    * <p>Nhánh {@code uY} trong bản gốc chỉ thay bằng ô bị bấm khi sổ còn entry hợp lệ cho nó, mà
    * với block không thay thế được thì kết quả trùng với quy tắc ô kề, nên không tách thành nhánh
    * riêng.
    */
   public static BlockPos placePosFor(PlacementContext ctx, BlockHitResult hit) {
      if (hit == null) {
         return null;
      }

      BlockPos clicked = hit.getBlockPos();
      BlockState state = ctx.world().getBlockState(clicked);
      if (state.isReplaceable()) {
         return clicked;
      }

      return clicked.offset(hit.getSide());
   }

   /**
    * Mọi mặt của {@code pos} có mẫu nhìn thấy được, gần trước.
    *
    * <p>Pass dependency dùng hàm này để thử lại một mục tiêu không với tới qua mặt khác thay vì bỏ.
    */
   public static List<BlockHitResult> reachableFaces(PlacementContext ctx, BlockPos pos) {
      List<BlockHitResult> hits = new ArrayList<>(6);
      if (ctx.player() == null) {
         return hits;
      }

      for (Direction face : Direction.values()) {
         BlockHitResult hit = hitOnFace(ctx, pos, face);
         if (hit != null) {
            hits.add(hit);
         }
      }

      Vec3d eye = ctx.player().getEyePos();
      hits.sort(Comparator.comparingDouble(hit -> eye.squaredDistanceTo(hit.getPos())));
      return hits;
   }

   /**
    * Mặt mà một hit đi qua, diễn đạt thành hướng block sẽ mọc ra.
    *
    * <p>Hit trên mặt {@code UP} của block tựa nghĩa là block rơi lên trên, nên hướng đặt là
    * {@code UP}.
    */
   public static Direction placementDirection(BlockHitResult hit) {
      return hit == null ? null : hit.getSide().getOpposite();
   }

   /** Block tại {@code pos} có phải khối đặc, thứ Alice ưu tiên khi chọn mặt. */
   public static boolean isFullCube(BlockState state, net.minecraft.world.BlockView world, BlockPos pos) {
      if (state == null) {
         return false;
      }

      VoxelShape shape = state.getOutlineShape(world, pos, ShapeContext.absent());
      if (shape.isEmpty()) {
         return false;
      }

      Box box = shape.getBoundingBox();
      return box.minX >= 0.0 && box.minY >= 0.0 && box.minZ >= 0.0
         && box.maxX <= 1.0 && box.maxY <= 1.0 && box.maxZ <= 1.0
         && box.getXLength() >= 1.0 && box.getYLength() >= 1.0 && box.getZLength() >= 1.0;
   }

   /** Chuẩn hoá yaw, khớp với thứ client ghi vào packet nhìn. */
   public static float wrapYaw(float yaw) {
      return MathHelper.wrapDegrees(yaw);
   }

   /**
    * Thứ mà FaceSolver cần từ module, gói lại để các hàm ở đây không phải biết tới class chính.
    *
    * <p>Đây là chỗ duy nhất trong file có state; mọi hàm còn lại đều thuần.
    */
   public interface PlacementContext {
      net.minecraft.client.world.ClientWorld world();

      net.minecraft.client.network.ClientPlayerEntity player();

      PlacementBook book();

      boolean dependencySync();
   }
}
