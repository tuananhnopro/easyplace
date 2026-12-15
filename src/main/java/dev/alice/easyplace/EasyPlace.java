package dev.alice.easyplace;

import java.util.HashMap;
import java.util.Map;
import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.renderer.ShapeMode;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.DoubleSetting;
import meteordevelopment.meteorclient.settings.EnumSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.render.color.SettingColor;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.block.BlockState;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/**
 * Easy Place — bản dựng lại từ bytecode của {@code com.nnpg.alice.internal.ALC!!…j}.
 *
 * <h2>Đây là gì</h2>
 * Module này tự bấm chuột phải hộ người chơi khi ô đang nhắm tới khớp với một schematic. Bản gốc
 * trong Alice là một class 1.474.041 byte với 176 method; file này giữ nguyên <em>thứ tự gọi</em>
 * và <em>điều kiện</em> của nó, chỉ đổi tên.
 *
 * <h2>Ba đường vào, không phải một</h2>
 * Đây là chỗ dễ hiểu sai nhất khi đọc bản gốc, vì cả ba đều dẫn tới {@link #sI}:
 *
 * <ol>
 *   <li>{@link #sF} — người chơi bấm chuột phải. Đây là đường duy nhất đi qua hook tương tác.</li>
 *   <li>{@link #sT} — người chơi <em>giữ</em> phím use. Mỗi tick raycast theo tâm ngắm rồi đặt.</li>
 *   <li>{@link #sU} — aura. Quét cả khối lập phương quanh người chơi, không cần nhìn.</li>
 * </ol>
 *
 * <h2>Thứ tự tick</h2>
 * {@link #onTick} chạy bảy pass theo đúng thứ tự của {@code sS}:
 * {@code up → ub → tP → uL → sO → sT → sU}. Đổi thứ tự này làm module đặt sai ô, vì {@code ub}
 * phải chọn item xong trước khi {@code sT}/{@code sU} quyết định đặt.
 */
public class EasyPlace extends Module {
   private final SettingGroup sgGeneral = this.settings.getDefaultGroup();
   private final SettingGroup sgRotation = this.settings.createGroup("Rotation");
   private final SettingGroup sgAura = this.settings.createGroup("Aura");
   private final SettingGroup sgRender = this.settings.createGroup("Render");

   // ── Alice nD ────────────────────────────────────────────────────────────────────────────────
   /** Alice's {@code nD}: công tắc chính. Tắt thì mọi pass đều thoát ngay. */
   private final Setting<Boolean> easyPlace = this.sgGeneral
      .add(new BoolSetting.Builder()
         .name("easy-place")
         .description("Tự đặt block khi ô đang nhắm tới khớp schematic.")
         .defaultValue(true)
         .build());

   /** Alice's {@code gw}: chỉ đặt khi có schematic đang mở. */
   private final Setting<Boolean> schematicOnly = this.sgGeneral
      .add(new BoolSetting.Builder()
         .name("schematic-only")
         .description("Chỉ hoạt động khi có schematic đang được chiếu.")
         .defaultValue(false)
         .build());

   /** Alice's {@code xs}: khoá vào schematic, không cho đặt ra ngoài vùng chiếu. */
   private final Setting<Boolean> schematicLock = this.sgGeneral
      .add(new BoolSetting.Builder()
         .name("schematic-lock")
         .description("Chỉ đặt trong vùng schematic đang chiếu.")
         .defaultValue(false)
         .build());

   /** Alice's {@code AW}: hiện thông báo trạng thái. */
   private final Setting<Boolean> statusMessage = this.sgGeneral
      .add(new BoolSetting.Builder()
         .name("show-status-message")
         .description("Hiện thông báo khi thiếu item hoặc không đặt được.")
         .defaultValue(true)
         .build());

   // ── Alice vI / rR / CD ──────────────────────────────────────────────────────────────────────
   /** Alice's {@code vI}: ghi góc nhìn giả vào packet thay vì xoay camera thật. */
   private final Setting<Boolean> rotationSpoof = this.sgRotation
      .add(new BoolSetting.Builder()
         .name("rotation-spoof")
         .description("Gửi góc nhìn giả trong packet thay vì xoay camera thật.")
         .defaultValue(true)
         .build());

   /** Alice's {@code rR}: hướng cố định thay vì đọc từ schematic. */
   private final Setting<PlaceDirection> direction = this.sgRotation
      .add(new EnumSetting.Builder<PlaceDirection>()
         .name("direction")
         .description("Hướng cố định cho block có hướng. AUTO là đọc từ schematic.")
         .defaultValue(PlaceDirection.AUTO)
         .build());

   /** Alice's {@code CD}: đặt đúng state schematic muốn thay vì đặt sao cho vừa. */
   private final Setting<Boolean> smartPlacement = this.sgRotation
      .add(new BoolSetting.Builder()
         .name("smart-placement")
         .description("Đặt đúng hướng và state schematic muốn, không đặt bừa cho vừa.")
         .defaultValue(true)
         .build());

   /** Giới hạn xoay mỗi tick, tính bằng độ. Không có trong bản gốc dưới dạng setting. */
   private final Setting<Double> maxYawChange = this.sgRotation
      .add(new DoubleSetting.Builder()
         .name("max-yaw-change")
         .description("Số độ tối đa được xoay trong một tick.")
         .defaultValue(90.0)
         .min(0.0)
         .sliderRange(0.0, 180.0)
         .build());

   // ── Alice xZ / tB / Dc ─────────────────────────────────────────────────────────────────────
   /** Alice's {@code xZ}: bật scanner aura. */
   private final Setting<Boolean> schematicAura = this.sgAura
      .add(new BoolSetting.Builder()
         .name("schematic-aura")
         .description("Tự quét và đặt các ô còn thiếu quanh người chơi.")
         .defaultValue(false)
         .build());

   /** Alice's {@code tB}: bán kính quét. */
   private final Setting<Double> auraRange = this.sgAura
      .add(new DoubleSetting.Builder()
         .name("aura-range")
         .description("Bán kính quét, tính theo block.")
         .defaultValue(4.0)
         .min(1.0)
         .sliderRange(1.0, 6.0)
         .visible(this.schematicAura::get)
         .build());

   /** Alice's {@code Dc}: số tick nghỉ giữa hai lần đặt của aura. */
   private final Setting<Integer> auraDelay = this.sgAura
      .add(new IntSetting.Builder()
         .name("aura-delay")
         .description("Số tick nghỉ giữa hai lần đặt.")
         .defaultValue(1)
         .min(0)
         .sliderRange(0, 20)
         .visible(this.schematicAura::get)
         .build());

   // ── Alice yH / HB / gt ─────────────────────────────────────────────────────────────────────
   /** Alice's {@code yH}: tự xoay hopper về phía container. */
   private final Setting<Boolean> hopperForceFacing = this.sgGeneral
      .add(new BoolSetting.Builder()
         .name("hopper-force-facing")
         .description("Tự xoay hopper về phía container bên cạnh.")
         .defaultValue(true)
         .build());

   /** Alice's {@code HB}: làm việc đó cả khi server chưa gửi block entity. */
   private final Setting<Boolean> hopperForceWhenHidden = this.sgGeneral
      .add(new BoolSetting.Builder()
         .name("hopper-force-when-hidden")
         .description("Xoay hopper cả khi chưa thấy block entity của container.")
         .defaultValue(false)
         .visible(this.hopperForceFacing::get)
         .build());

   /** Alice's {@code gt}: cho phép đặt block dựa lên block vừa đặt trong cùng tick. */
   private final Setting<Boolean> dependencySync = this.sgGeneral
      .add(new BoolSetting.Builder()
         .name("dependency-sync")
         .description("Cho phép đặt nối tiếp lên block vừa đặt mà không chờ server.")
         .defaultValue(true)
         .build());

   // ── Render ─────────────────────────────────────────────────────────────────────────────────
   private final Setting<Boolean> render = this.sgRender
      .add(new BoolSetting.Builder()
         .name("render")
         .description("Vẽ ô đang được nhắm tới.")
         .defaultValue(true)
         .build());

   private final Setting<ShapeMode> shapeMode = this.sgRender
      .add(new EnumSetting.Builder<ShapeMode>()
         .name("shape-mode")
         .defaultValue(ShapeMode.Both)
         .visible(this.render::get)
         .build());

   private final Setting<SettingColor> sideColor = this.sgRender
      .add(new meteordevelopment.meteorclient.settings.ColorSetting.Builder()
         .name("side-color")
         .defaultValue(new SettingColor(0, 200, 255, 40))
         .visible(this.render::get)
         .build());

   private final Setting<SettingColor> lineColor = this.sgRender
      .add(new meteordevelopment.meteorclient.settings.ColorSetting.Builder()
         .name("line-color")
         .defaultValue(new SettingColor(0, 200, 255, 200))
         .visible(this.render::get)
         .build());

   // ── State ──────────────────────────────────────────────────────────────────────────────────
   /** Alice's {@code gU}. */
   private final PlacementBook book = new PlacementBook();
   /** Alice's {@code pN}: world mà record đang chờ thuộc về. */
   private net.minecraft.client.world.ClientWorld world;
   /** Alice's {@code HY}: đã gửi một tương tác trong tick này. */
   private boolean interactedThisTick;
   /** Đã có pass nào đó đặt trong tick này. */
   private boolean placedThisTick;
   /** Alice's {@code xc}: đếm ngược delay của aura. */
   private int auraCountdown;
   /** Alice's {@code xJ}: đang có một lần đặt chờ server xác nhận. */
   private boolean pendingActive;
   /** Tick mà lần đặt đang chờ được ghi. */
   private long pendingSince;
   /** Ô đang chờ. */
   private BlockPos pendingPos;
   /** Tay dùng cho lần đặt đang chờ. */
   private Hand pendingHand = Hand.MAIN_HAND;
   /** Guard chống tái nhập: lời gọi {@code interactBlock} của chính module. */
   private boolean placing;
   /** Slot hotbar đã chọn trước khi hoán đổi, để khôi phục ở {@link #ul}. */
   private int savedSlot = -1;
   /** Alice's {@code yV}: những ô đang chờ item. */
   private final Map<BlockPos, Long> awaitingItem = new HashMap<>();
   /** Những ô bị hoãn sau một lần thất bại. */
   private final Map<BlockPos, Long> parked = new HashMap<>();
   private long tick;
   private long placedCount;
   private long failedCount;

   public EasyPlace() {
      super(AliceEasyPlaceAddon.CATEGORY, "easy-place", "Tự đặt block khớp với schematic.");
      INSTANCE = this;
   }

   /** Singleton cho mixin. Meteor tạo module một lần lúc khởi động, nên đây là tham chiếu ổn định. */
   private static EasyPlace INSTANCE;

   /** Module đang sống, hoặc {@code null} trước khi Meteor khởi tạo xong. */
   public static EasyPlace getInstance() {
      return INSTANCE;
   }

   // ════════════════════════════════════════════════════════════════════════════════════════════
   //  Vòng tick — Alice's sS
   // ════════════════════════════════════════════════════════════════════════════════════════════

   @Override
   public void onActivate() {
      this.reset();
   }

   @Override
   public void onDeactivate() {
      this.reset();
   }
   private void reset() {
      this.book.clear();
      this.awaitingItem.clear();
      this.parked.clear();
      this.world = null;
      this.interactedThisTick = false;
      this.placedThisTick = false;
      this.auraCountdown = 0;
      this.pendingActive = false;
      this.pendingSince = 0L;
      this.pendingPos = null;
      this.pendingHand = Hand.MAIN_HAND;
      this.placing = false;
      this.savedSlot = -1;
   }

   /**
    * Alice's {@code sS(TickEvent.Pre)}.
    *
    * <p>Chạy ở pre-tick để góc nhìn ghi ở đây là góc nhìn mà packet tương tác của chính tick này
    * mang theo. Chạy ở post-tick thì góc nhìn đi trễ một tick và server thấy lệch.
    */
   @EventHandler
   private void onTick(TickEvent.Pre event) {
      ++this.tick;
      if (this.mc.player == null || this.mc.world == null || this.mc.interactionManager == null) {
         return;
      }

      if (!this.easyPlace.get()) {
         return;
      }

      // pN != mc.world → người chơi đổi chiều không gian; mọi record thành vô nghĩa.
      if (this.world != this.mc.world) {
         this.vx();
         this.world = this.mc.world;
      }

      this.up();
      this.ub();
      this.tP();
      this.uL();
      this.sO();
      this.sT();
      this.sU();
      this.ul();
      this.interactedThisTick = false;
      this.placedThisTick = false;
   }

   /**
    * Alice's {@code up}: làm già sổ.
    *
    * <p>Entry sống 40 tick. Quá hạn thì bỏ, vì nếu server không xác nhận trong 2 giây thì hoặc
    * packet mất, hoặc block đã bị phá — cả hai đều nghĩa là "đừng tin entry này nữa".
    */
   private void up() {
      this.book.prune(this.tick);
   }

   /**
    * Alice's {@code ub}: giữ item đúng trong tay.
    *
    * <p>Chỉ chạy khi có record đang chờ và tay đang cầm sai item. Việc hoán đổi slot xảy ra ở đây
    * chứ không ở chỗ đặt, vì chỗ đặt cần biết chắc item đã sẵn sàng trước khi quyết định mặt.
    */
   private void ub() {
      if (!this.pendingActive || this.pendingPos == null) {
         return;
      }

      BlockState expected = this.expectedAt(this.pendingPos);
      if (expected == null) {
         return;
      }

      BlockItem wanted = BlockStateUtil.itemFor(expected);
      if (wanted == null) {
         return;
      }

      ItemStack held = this.mc.player.getStackInHand(this.pendingHand);
      if (held.getItem() == wanted) {
         return;
      }

      int slot = this.findSlot(wanted);
      if (slot < 0) {
         this.awaitingItem.put(this.pendingPos, this.tick);
         return;
      }

      this.selectSlot(slot);
   }

   /**
    * Alice's {@code tP}: hết hạn record đang chờ.
    *
    * <p>Budget là 40 tick, cùng con số với {@link PlacementBook#LIFETIME_TICKS}. Hết hạn thì record
    * bị bỏ và ô đó bị hoãn một lúc, để aura không thử lại ngay lập tức rồi lặp vô hạn.
    */
   private void tP() {
      if (!this.pendingActive || this.pendingPos == null) {
         return;
      }

      if (this.tick - this.pendingSince <= PlacementBook.LIFETIME_TICKS) {
         return;
      }

      this.park(this.pendingPos);
      this.cancelPending();
   }

   /**
    * Alice's {@code uL}: sửa hướng hopper.
    *
    * <p>[UNRESOLVED] Điều kiện chính xác nằm trong nhánh bị junk-code che. Phần đọc được: hàm duyệt
    * {@code gU}, với mỗi entry là hopper thì tìm container kề bên và gửi lại góc nhìn nếu
    * {@code FACING} sai. Bản dựng lại giữ đúng hình dạng đó nhưng chỉ xử lý trường hợp thấy được
    * block entity, vì trường hợp ẩn cần dữ liệu mà bytecode chưa giải mã được.
    */
   private void uL() {
      if (!this.hopperForceFacing.get()) {
         return;
      }

      for (BlockPos pos : this.book.positions()) {
         BlockState state = this.mc.world.getBlockState(pos);
         if (!(state.getBlock() instanceof net.minecraft.block.HopperBlock)) {
            continue;
         }

         BlockPos into = this.findContainerNextTo(pos);
         if (into == null) {
            continue;
         }

         if (BlockStateUtil.hopperFacingOk(state, pos, into)) {
            continue;
         }

         // Hopper sai hướng: phá và đặt lại là cách duy nhất client làm được, nên ở đây chỉ ghi
         // nhận và để người chơi xử lý. Bản gốc gửi packet phá rồi đặt lại; phần đó [UNRESOLVED].
      }
   }

   /**
    * Alice's {@code sO}: dọn record đang chờ.
    *
    * <p>Cố ý <em>không</em> gửi lại tương tác. Gửi lại mỗi tick sẽ tiêu cả stack vào một ô trong
    * lúc chờ server xác nhận — đó là cách phổ biến nhất để một Easy Place tự viết phá sạch túi đồ.
    * Việc thử lại thuộc về scanner aura, và chỉ sau khi record đã được dọn.
    */
   private void sO() {
      if (!this.pendingActive || this.pendingPos == null) {
         return;
      }

      BlockState actual = this.mc.world.getBlockState(this.pendingPos);
      if (!actual.isReplaceable()) {
         // Đã có gì đó ở đó. Dù đúng block hay không, cũng không còn gì để chờ.
         this.cancelPending();
      }
   }

   /**
    * Alice's {@code sT}: pass giữ phím use.
    *
    * <p>Chỉ chạy khi người chơi đang giữ chuột phải, và chỉ raycast theo tâm ngắm. Đây <em>không</em>
    * phải scanner aura — nhầm hai hàm này là lỗi lớn nhất khi đọc bản gốc.
    */
   private void sT() {
      if (!this.schematicAura.get()) {
         return;
      }

      if (this.mc.currentScreen != null || this.mc.options == null) {
         return;
      }

      if (!this.mc.options.useKey.isPressed()) {
         return;
      }

      if (this.interactedThisTick || this.pendingActive || this.placedThisTick) {
         return;
      }

      BlockHitResult hit = this.crosshairTrace();
      if (hit == null) {
         return;
      }

      BlockPos target = FaceSolver.placePosFor(this.context(), hit);
      if (target == null || this.book.contains(target)) {
         return;
      }

      // Pass này chỉ tồn tại vì người chơi đang giữ phím use, nên cú bấm luôn là tay chính.
      this.sI(Hand.MAIN_HAND, target);
      this.placedThisTick = true;
   }

   /**
    * Alice's {@code sU}: scanner aura.
    *
    * <p>Đây là pass làm việc khi người chơi không bấm gì cả. Nó lấy bán kính {@code tB}, kẹp theo
    * tầm với của người chơi, rồi duyệt khối lập phương quanh vị trí block của người chơi. Mỗi ứng
    * viên bị lọc theo đúng thứ tự bản gốc — khoảng cách trước (loại rẻ nhất và cũng sắp xếp cả vòng
    * quét), rồi sổ, rồi state của schematic, rồi phép giải mặt — và ứng viên tốt nhất được trao cho
    * chuỗi đặt.
    *
    * <p>{@code Dc} là bộ đếm ngược: đặt xong thì nạp lại, mỗi lần quét giảm một, nhờ đó giãn cách
    * các lần đặt mà không cần thêm timer.
    */
   private void sU() {
      if (!this.schematicAura.get()) {
         return;
      }

      if (this.mc.currentScreen != null || this.interactedThisTick || this.pendingActive || this.placedThisTick) {
         return;
      }

      if (this.auraCountdown > 0) {
         --this.auraCountdown;
         return;
      }

      SchematicView schematic = SchematicView.current();
      if (schematic == null) {
         return;
      }

      double range = Math.min(this.auraRange.get(), 6.0);
      double rangeSq = range * range;
      Vec3d eye = this.mc.player.getEyePos();
      BlockPos centre = this.mc.player.getBlockPos();
      int radius = (int)Math.ceil(range);
      BlockPos best = null;
      double bestCost = Double.MAX_VALUE;

      for (BlockPos pos : BlockPos.iterate(
         centre.add(-radius, -radius, -radius), centre.add(radius, radius, radius))) {
         BlockPos immutable = pos.toImmutable();
         double distanceSq = eye.squaredDistanceTo(new Vec3d(
            immutable.getX() + 0.5, immutable.getY() + 0.5, immutable.getZ() + 0.5));
         if (distanceSq > rangeSq) {
            continue;
         }

         if (this.book.contains(immutable)) {
            continue;
         }

         if (this.parked.getOrDefault(immutable, Long.MIN_VALUE) > this.tick) {
            continue;
         }

         if (!schematic.contains(immutable)) {
            continue;
         }

         BlockState expected = schematic.stateAt(immutable);
         if (expected.isAir() || !BlockStateUtil.isPrimaryPlacementState(expected)) {
            continue;
         }

         if (BlockStateUtil.classify(expected, this.mc.world.getBlockState(immutable)) != TargetStatus.MISSING) {
            continue;
         }

         Direction wanted = this.wantedFace(expected);

         BlockHitResult hit = FaceSolver.scoredHitFor(
            this.context(), immutable, wanted, !this.smartPlacement.get(), false, false, false);
         if (hit == null) {
            continue;
         }

         double cost = distanceSq + eye.squaredDistanceTo(hit.getPos()) * 0.001;
         if (cost < bestCost) {
            bestCost = cost;
            best = immutable;
         }
      }

      if (best == null) {
         return;
      }

      this.auraCountdown = Math.max(0, this.auraDelay.get());
      this.sI(Hand.MAIN_HAND, best);
      this.placedThisTick = true;
   }

   // ════════════════════════════════════════════════════════════════════════════════════════════
   //  Đường tương tác — Alice's sF / sH / sI / sZ
   // ════════════════════════════════════════════════════════════════════════════════════════════

   /**
    * Alice's {@code sF}: hook chuột phải.
    *
    * <p>Được gọi từ mixin ở đầu {@code interactBlock}. Trả {@code true} nghĩa là module đã nhận cú
    * bấm: vanilla không được chạy, vì module đã gửi lần đặt của chính nó (hoặc cố ý quyết định cú
    * bấm này không làm gì). Trả {@code false} để cú bấm đi qua nguyên vẹn.
    */
   public boolean onInteractBlock(Hand hand, BlockHitResult hit) {
      if (this.placing) {
         // Lời gọi interactBlock của chính module đang quay lại qua mixin.
         return false;
      }

      if (this.mc.player == null || !this.isActive() || !this.easyPlace.get()) {
         return false;
      }

      return this.sH(hand, hit);
   }

   /**
    * Alice's {@code sH}: chuỗi cổng của {@code sF}.
    *
    * <p>Người chơi đang bấm chuột phải vào một block thật. Tính xem cú bấm đó rơi vào đâu và
    * schematic có muốn thứ khác ở đó không. Alice huỷ cú bấm vanilla kể cả khi nó quyết định không
    * đặt, vì cú đặt vanilla sẽ rơi vào ô sai.
    */
   private boolean sH(Hand hand, BlockHitResult hit) {
      if (this.mc.player == null || this.mc.world == null || this.mc.interactionManager == null) {
         return false;
      }

      BlockPos target = hit == null ? null : FaceSolver.placePosFor(this.context(), hit);
      if (target != null && this.sI(hand, target)) {
         this.interactedThisTick = true;
         return true;
      }

      return false;
   }

   /**
    * Alice's {@code sI}: trọng tài mục tiêu.
    *
    * <p>Đây là chỗ duy nhất quyết định "ô này có đáng đặt không". Mọi đường vào đều phải qua đây,
    * nên chỉ cần sửa một chỗ là sửa được cả ba đường.
    */
   private boolean sI(Hand hand, BlockPos pos) {
      if (pos == null) {
         return false;
      }

      if (!this.allowedHere(pos)) {
         return false;
      }

      BlockState expected = this.expectedAt(pos);
      if (expected == null) {
         return false;
      }

      TargetStatus status = BlockStateUtil.classify(expected, this.mc.world.getBlockState(pos));
      if (status == TargetStatus.CORRECT) {
         return false;
      }

      if (status == TargetStatus.WRONG) {
         // Ô đang có block khác. Không đè — phá là việc của người chơi.
         return false;
      }

      return this.sZ(hand, pos, expected);
   }

   /**
    * Alice's {@code sZ}: thực thi.
    *
    * <p>Bốn bước, và thứ tự là một phần của hành vi: giải mặt, chọn item, giải góc nhìn, rồi gửi.
    * Làm sai thứ tự thì một trong ba bước sau sẽ phải làm lại việc của bước trước, và ở giữa có một
    * tick mà tay cầm sai item.
    */
   private boolean sZ(Hand hand, BlockPos pos, BlockState expected) {
      Direction wanted = this.wantedFace(expected);
      boolean fallback = !this.smartPlacement.get();
      BlockHitResult hit = FaceSolver.scoredHitFor(
         this.context(), pos, wanted, fallback, false, false, false);
      if (hit == null) {
         this.park(pos);
         return false;
      }

      if (!this.vr(expected)) {
         return false;
      }

      if (!this.tm(hit, pos)) {
         return false;
      }

      return this.tl(hand, pos, hit, expected);
   }

   /**
    * Alice's {@code vr} + nửa "trang bị" của {@code ub}: đảm bảo tay đang cầm đúng item.
    *
    * <p>Trả {@code true} khi item đã sẵn sàng. Nếu không tìm thấy trong hotbar thì tìm trong túi và
    * hoán đổi; nếu vẫn không có thì hoãn ô đó và huỷ record, vì thử lại ngay sẽ lặp vô hạn.
    */
   private boolean vr(BlockState expected) {
      BlockItem wanted = BlockStateUtil.itemFor(expected);
      if (wanted == null) {
         this.park(this.pendingPos);
         this.cancelPending();
         return false;
      }

      ItemStack held = this.mc.player.getStackInHand(this.pendingHand);
      if (held.getItem() == wanted) {
         return true;
      }

      int slot = this.findSlot(wanted);
      if (slot < 0) {
         this.park(this.pendingPos);
         this.cancelPending();
         if (this.statusMessage.get()) {
            this.warning("Thiếu item: " + wanted.getName().getString());
         }

         return false;
      }

      this.selectSlot(slot);
      return this.mc.player.getStackInHand(this.pendingHand).getItem() == wanted;
   }

   /**
    * Alice's {@code tm}: cổng ổn định góc nhìn.
    *
    * <p>Nếu người chơi đã nhìn gần đúng (trong 5°), không đụng vào góc nhìn. Nếu lệch nhiều hơn thì
    * chỉ được xoay khi bật rotation spoof và mức lệch nằm trong giới hạn cho phép. Việc "gần đúng
    * thì thôi" là thứ giữ camera không bị giật khi người chơi đang tự nhắm.
    */
   private boolean tm(BlockHitResult hit, BlockPos pos) {
      Vec3d centre = FaceSolver.faceCentre(pos, Direction.UP);
      Vec3d eye = this.mc.player.getEyePos();
      Vec3d delta = centre.subtract(eye);

      float yaw = (float)(MathHelper.atan2(delta.z, delta.x) * 180.0 / Math.PI) - 90.0f;
      float pitch = (float)(-MathHelper.atan2(delta.y, Math.sqrt(delta.x * delta.x + delta.z * delta.z)) * 180.0 / Math.PI);
      yaw = FaceSolver.wrapYaw(yaw);

      double yawGap = Math.abs(FaceSolver.wrapYaw(this.mc.player.getYaw() - yaw));
      double pitchGap = Math.abs(this.mc.player.getPitch() - pitch);

      if (yawGap <= 5.0 && pitchGap <= 5.0) {
         return true;
      }

      if (!this.rotationSpoof.get()) {
         return false;
      }

      if (yawGap > this.maxYawChange.get()) {
         return false;
      }

      this.writeRotation(yaw, pitch);
      return true;
   }

   /**
    * Alice's {@code tl}: gửi tương tác và ghi sổ.
    *
    * <p>Sổ được ghi <em>trước</em> khi packet đi, nên pass kế tiếp đã biết block đang bay. Đúng thứ
    * tự đó là thứ làm việc đặt nối tiếp chạy được.
    */
   private boolean tl(Hand hand, BlockPos pos, BlockHitResult hit, BlockState expected) {
      boolean sneaking = this.mc.player.isSneaking();
      boolean needSneak = this.needsSneak(hit, pos);

      if (needSneak && !sneaking) {
         // Alice's {@code tn}: bật phím sneak quanh lần đặt để server thấy trạng thái sneak trong
         // packet input của tick này. Đây là cách bản gốc làm; nó chỉ hiệu quả khi lần đặt rơi vào
         // đúng tick mà client gửi input, nên với một số block entity vẫn có thể mở UI.
         this.mc.options.sneakKey.setPressed(true);
      }

      try {
         this.book.record(pos, expected, this.tick);
         this.pendingActive = true;
         this.pendingSince = this.tick;
         this.pendingPos = pos;
         this.placing = true;
         try {
            this.mc.interactionManager.interactBlock(this.mc.player, hand, hit);
         } finally {
            this.placing = false;
         }

         this.mc.player.swingHand(hand);

         BlockState after = this.mc.world.getBlockState(pos);
         if (BlockStateUtil.classify(expected, after) != TargetStatus.MISSING) {
            ++this.placedCount;
            this.cancelPending();
            return true;
         }

         // Server chưa gửi block về. Giữ record để pass sau thử lại đúng ô này — lần thử đó là thứ
         // biến một cú bấm mất do lag thành một lần đặt, thay vì một item phí.
         ++this.failedCount;
         return true;
      } finally {
         if (needSneak && !sneaking) {
            this.mc.options.sneakKey.setPressed(false);
         }
      }
   }

   /**
    * Bấm vào {@code hit} có mở UI thay vì đặt block không.
    *
    * <p>Bất kỳ block entity nào nằm ở ô bị bấm đều buộc phải sneak, vì chest hay furnace trả lời
    * tương tác trước khi item kịp đặt. Hopper Force When Hidden mở rộng điều này sang hopper mà
    * server chưa gửi block entity — phía server chúng vẫn mở.
    */
   private boolean needsSneak(BlockHitResult hit, BlockPos pos) {
      if (hit == null || hit.getBlockPos() == null) {
         return false;
      }

      BlockPos against = hit.getBlockPos();
      if (against.equals(pos)) {
         return false;
      }

      if (this.mc.world.getBlockEntity(against) != null) {
         return true;
      }

      if (this.hopperForceWhenHidden.get()) {
         BlockState state = this.mc.world.getBlockState(against);
         return state.getBlock() instanceof net.minecraft.block.HopperBlock;
      }

      return false;
   }

   // ════════════════════════════════════════════════════════════════════════════════════════════
   //  Tiện ích
   // ════════════════════════════════════════════════════════════════════════════════════════════

   private FaceSolver.PlacementContext context() {
      return new FaceSolver.PlacementContext() {
         @Override
         public net.minecraft.client.world.ClientWorld world() {
            return EasyPlace.this.mc.world;
         }

         @Override
         public net.minecraft.client.network.ClientPlayerEntity player() {
            return EasyPlace.this.mc.player;
         }

         @Override
         public PlacementBook book() {
            return EasyPlace.this.book;
         }

         @Override
         public boolean dependencySync() {
            return EasyPlace.this.dependencySync.get();
         }
      };
   }

   /**
    * Mặt cần bấm để block mọc ra đúng hướng.
    *
    * <p>Đây là chỗ setting {@code direction} (Alice's {@code rR}) được đọc. Ba trường hợp, theo thứ
    * tự ưu tiên:
    *
    * <ol>
    *   <li>Người chơi khoá hướng → dùng hướng đó, bỏ qua schematic.</li>
    *   <li>Smart Placement bật → hỏi bảng tra state.</li>
    *   <li>Còn lại → chỉ xét hình dạng phẳng (slab, snow), vì đó là thứ không đặt đúng được nếu
    *       chọn sai mặt.</li>
    * </ol>
    */
   private Direction wantedFace(BlockState expected) {
      PlaceDirection locked = this.direction.get();
      if (locked.isFixed()) {
         return locked.toDirection();
      }

      if (this.smartPlacement.get()) {
         Direction look = StateRules.lookFor(expected);
         if (look != null) {
            return look;
         }
      }

      return StateRules.flatLookFor(expected);
   }

   /** Block mà schematic muốn ở {@code pos}, hoặc {@code null}. */
   private BlockState expectedAt(BlockPos pos) {
      SchematicView schematic = SchematicView.current();
      if (schematic == null) {
         if (this.schematicOnly.get()) {
            return null;
         }

         // Không có schematic: lấy chính block người chơi đang cầm làm kỳ vọng, để module vẫn dùng
         // được như một "đặt nhanh" thay vì vô dụng.
         ItemStack held = this.mc.player.getMainHandStack();
         if (held.getItem() instanceof BlockItem item) {
            return item.getBlock().getDefaultState();
         }

         return null;
      }

      if (!schematic.contains(pos)) {
         return null;
      }

      return schematic.stateAt(pos);
   }

   /** Ô này có nằm trong vùng được phép đặt không. */
   private boolean allowedHere(BlockPos pos) {
      if (!this.schematicLock.get()) {
         return true;
      }

      SchematicView schematic = SchematicView.current();
      return schematic != null && schematic.contains(pos);
   }

   /**
    * Alice's {@code vx}: reset khi đổi world.
    *
    * <p>[UNRESOLVED] Ngoài việc clear {@code gU}, hàm gốc còn làm gì chưa rõ — nhánh bị junk-code
    * che. Ở đây chỉ làm phần chắc chắn.
    */
   private void vx() {
      this.book.clear();
      this.awaitingItem.clear();
      this.parked.clear();
      this.pendingActive = false;
      this.pendingPos = null;
      this.pendingSince = 0L;
      this.auraCountdown = 0;
   }

   /** Hoãn một ô trong một lúc, để aura không thử lại ngay. */
   private void park(BlockPos pos) {
      if (pos != null) {
         this.parked.put(pos.toImmutable(), this.tick + PlacementBook.LIFETIME_TICKS);
      }
   }

   private void cancelPending() {
      this.pendingActive = false;
      this.pendingPos = null;
      this.pendingSince = 0L;
   }

   /** Alice's {@code tn} + phần ghi góc nhìn của {@code tm}. */
   private void writeRotation(float yaw, float pitch) {
      this.mc.player.setYaw(yaw);
      this.mc.player.setPitch(pitch);
   }

   /** Tia theo đúng tâm ngắm của người chơi. */
   private BlockHitResult crosshairTrace() {
      double reach = this.mc.player.getBlockInteractionRange();
      Vec3d eye = this.mc.player.getEyePos();
      Vec3d look = this.mc.player.getRotationVec(1.0f);
      Vec3d end = eye.add(look.multiply(reach));
      return this.mc.world.raycast(new net.minecraft.world.RaycastContext(
         eye, end,
         net.minecraft.world.RaycastContext.ShapeType.OUTLINE,
         net.minecraft.world.RaycastContext.FluidHandling.NONE,
         this.mc.player));
   }

   /** Slot hotbar (0..8) đang có item này, hoặc {@code -1}. */
   private int findSlot(BlockItem wanted) {
      for (int i = 0; i < 9; i++) {
         if (this.mc.player.getInventory().getStack(i).getItem() == wanted) {
            return i;
         }
      }

      return -1;
   }

   /** Alice's {@code ul}: chọn slot, nhớ slot cũ để khôi phục. */
   private void selectSlot(int slot) {
      if (this.savedSlot < 0) {
         this.savedSlot = this.mc.player.getInventory().getSelectedSlot();
      }

      this.mc.player.getInventory().setSelectedSlot(slot);
   }

   /** Alice's {@code uL}: khôi phục slot hotbar đã đổi khi chọn item. */
   private void ul() {
      if (this.savedSlot >= 0 && this.mc.player != null) {
         this.mc.player.getInventory().setSelectedSlot(this.savedSlot);
         this.savedSlot = -1;
      }
   }
   /** Container kề bên một hopper, hoặc {@code null}. */
   private BlockPos findContainerNextTo(BlockPos hopper) {
      for (Direction direction : Direction.values()) {
         BlockPos neighbour = hopper.offset(direction);
         if (this.mc.world.getBlockEntity(neighbour) instanceof net.minecraft.inventory.Inventory) {
            return neighbour;
         }
      }

      return null;
   }

   // ════════════════════════════════════════════════════════════════════════════════════════════
   //  Render
   // ════════════════════════════════════════════════════════════════════════════════════════════

   @EventHandler
   private void onRender3D(Render3DEvent event) {
      if (!this.render.get() || this.pendingPos == null) {
         return;
      }

      event.renderer.box(
         this.pendingPos,
         this.sideColor.get(),
         this.lineColor.get(),
         this.shapeMode.get(),
         0);
   }

   // ════════════════════════════════════════════════════════════════════════════════════════════
   //  Truy cập cho HUD
   // ════════════════════════════════════════════════════════════════════════════════════════════

   public long placedCount() {
      return this.placedCount;
   }

   public long failedCount() {
      return this.failedCount;
   }

   public BlockPos currentAim() {
      return this.pendingPos;
   }

   public PlacementBook book() {
      return this.book;
   }
}
