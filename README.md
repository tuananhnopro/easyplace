# Alice Easy Place — bản dựng lại dạng addon Meteor

Folder này **không** liên kết với `lightn_v36up`. Nó tồn tại chỉ để đọc.

Mục đích: nhìn được *hình dạng* code gốc của module Easy Place trong Alice
(`com.nnpg.alice.internal.ALC!!…j`, 1.474.041 byte, 176 method) dưới dạng một
addon Meteor bình thường, thay vì phải đọc bytecode đã bị làm rối.

## Đây là gì, và không là gì

- **Là** bản dựng lại từ bytecode: tên method, thứ tự gọi, hằng số, và logic
  điều kiện đều lấy từ `javap` của class gốc. Mỗi method ở đây có ghi chú tên
  method gốc trong ngoặc, ví dụ `Alice's {@code sZ}`.
- **Không phải** source gốc. Alice bị làm rối bằng junk-code + guard; rất nhiều
  nhánh trong bytecode là code chết cố tình chèn vào, và một số chuỗi/hằng số
  được giải mã qua `invokedynamic` bootstrap island. Những chỗ chưa giải mã được
  hoàn toàn sẽ được đánh dấu rõ trong code là `[UNRESOLVED]`.
- **Không build**. Không có `gradle-wrapper.jar`, không có cache. Nếu muốn build
  thật thì phải tự thêm wrapper và tải dependency.

## Cấu trúc

```
alice_easyplace/
├── README.md
├── build.gradle
├── gradle.properties
├── settings.gradle
└── src/main/
    ├── java/dev/alice/easyplace/
    │   ├── EasyPlace.java                       module chính (1029 dòng)
    │   ├── AliceEasyPlaceAddon.java             entry point Meteor
    │   ├── FaceSolver.java                      hình học: mặt, mẫu, tầm với
    │   ├── BlockStateUtil.java                  so state, nhận diện block
    │   ├── StateRules.java                      hướng đặt theo loại block
    │   ├── PlacementBook.java                   sổ gU
    │   ├── PlacementContext.java                (lồng trong FaceSolver)
    │   ├── SchematicView.java                   cầu nối schematic
    │   ├── PlaceDirection.java                  enum rR
    │   ├── TargetStatus.java                    CORRECT / WRONG / MISSING
    │   └── mixin/MixinClientPlayerInteractionManager.java
    └── resources/
        ├── fabric.mod.json
        └── alice-easyplace.mixins.json
```

## Bảng tên: bị làm rối → dễ đọc

### Setting (từ `j_cfg2.txt`)

| Alice | Tên thật | Kiểu | Mặc định |
|---|---|---|---|
| `nD` | easy-place (master) | bool | — |
| `CJ` | blocks | BlockList | — |
| `AW` | show-status-message | bool | — |
| `vI` | rotation-spoof | bool | **true** |
| `rR` | direction | enum | AUTO |
| `CD` | smart-placement | bool | **true** |
| `fw` | inventory-pick-source | enum | — |
| `DI` | inventory-pick-sync | enum | — |
| `gt` | dependency-sync | bool | true |
| `gw` | schematic-only | bool | false |
| `xs` | schematic-lock | bool | false |
| `xZ` | schematic-aura | bool | false |
| `tB` | aura-range | double | 4.0 |
| `Dc` | aura-delay | int | 1 |
| `yH` | hopper-force-facing | bool | **true** |
| `HB` | hopper-force-when-hidden | bool | false |

### Method

| Alice | Vai trò | Ở đây |
|---|---|---|
| `sS(TickEvent.Pre)` | tick chính, 7 pass theo thứ tự cố định | `EasyPlace#onTick` |
| `sF(InteractBlockEvent)` | hook chuột phải | `EasyPlace#onInteractBlock` |
| `sH(Hand, BlockHitResult)` | chuỗi cổng của `sF` | `EasyPlace#sH` |
| `sI(Hand, BlockPos)` | trọng tài mục tiêu | `EasyPlace#sI` |
| `sZ(Hand, BlockHitResult, boolean)` | thực thi đặt | `EasyPlace#sZ` |
| `sO()` | housekeeping record đang chờ | `EasyPlace#sO` |
| `sT()` | pass giữ phím use (raycast tâm ngắm) | `EasyPlace#sT` |
| `sU()` | **scanner aura thật** (`tB` + `Dc`) | `EasyPlace#sU` |
| `up()` | làm già `gU` | `EasyPlace#up` |
| `ub()` | giữ item trong tay khớp record | `EasyPlace#ub` |
| `tP()` | hết hạn record | `EasyPlace#tP` |
| `uL()` | sửa facing hopper | `EasyPlace#uL` |
| `ul()` | khôi phục slot hotbar cũ | `EasyPlace#ul` |
| `tn()` | ẩn input khi đặt | trong `EasyPlace#tl` |
| `tl(...)` | gửi interaction + ghi sổ | `EasyPlace#tl` |
| `tm(BlockHitResult)` | cổng ổn định góc nhìn (5°) | `EasyPlace#tm` |
| `tz(...)` | ray từ mắt có trúng box không | `FaceSolver#sightLineHitsBlock` |
| `vp(BlockPos, Direction)` | tâm một mặt | `FaceSolver#faceCentre` |
| `vm(BlockPos, Direction)` | 5 điểm lấy mẫu trên mặt | `FaceSolver#faceProbes` |
| `vl(...)` | hit giả cho một mặt | `FaceSolver#faceHit` |
| `vk(...)` | điểm gần nhất nhìn thấy trên mặt | `FaceSolver#hitOnFace` |
| `vj(...)` | mặt ưu tiên trước, rồi 6 mặt | `FaceSolver#bestHitFor` |
| `vn(...)` | reach + ray phải trúng support | `FaceSolver#hasSightLine` |
| `vo(...)` | kiểm tra tầm với | `FaceSolver#withinReach` |
| `uB(...)` | **chấm điểm 6 mặt** | `FaceSolver#scoredHitFor` |
| `uF(...)` | support hợp lệ | `FaceSolver#isValidSupport` |
| `uG(...)` | cổng dependency | `FaceSolver#isUsableSupport` |
| `getPlacePos(...)` | ô sẽ được đặt | `FaceSolver#placePosFor` |
| `vw(...)` | state có phải "đã đúng" | `BlockStateUtil#looksPlaced` |
| `vf(...)` | có phải cobweb | `BlockStateUtil#isCobweb` |
| `va(...)` | support là full block | `BlockStateUtil#isFullSupport` |
| `gU` | map vị trí → state vừa đặt | `PlacementBook` |
| `vx()` | reset khi đổi world | `EasyPlace#vx` |

## Ba chỗ dễ hiểu sai nhất

1. **`sU` mới là scanner aura**, không phải `sT`. `sT` chỉ chạy khi người chơi
   đang *giữ* phím use và chỉ raycast theo tâm ngắm. `sU` mới quét cả khối lập
   phương quanh người chơi bằng `tB` và giãn cách bằng `Dc`.
2. **`sO` không gửi lại click.** Nó chỉ dọn record. Nếu cho nó resend mỗi tick
   thì một ô sẽ bị đặt 40 lần và đốt sạch stack.
3. **Aura không dùng tâm ngắm.** Nó tự dựng `BlockHitResult` từ mặt nó muốn
   (`vl`), nên khối rơi đúng phía kể cả khi camera nhìn chỗ khác.

## Những phần chưa giải mã hết

Đánh dấu `[UNRESOLVED]` trong code:

- `uL()` — logic sửa facing hopper. Chỉ biết nó đọc `gU` và gửi lại rotation;
  điều kiện chính xác nằm trong nhánh bị junk-code che.
- `uP/uR/uT` — ba hàm liên quan hopper/redstone, chưa decode được tham số.
- `vx()` — reset khi đổi world; biết được nó clear `gU` nhưng chưa rõ còn gì.
- Bảng `Fv[]` — mảng 60+ chuỗi trạng thái, chỉ đọc được vài entry.
- `fw`/`DI` — inventory-pick-source và inventory-pick-sync. Bytecode có nhánh
  phân biệt "lấy từ hotbar" và "lấy từ túi", nhưng giá trị enum chưa đọc được,
  nên bản dựng lại chỉ làm đường hotbar.

## Khác biệt có chủ ý

Bản dựng lại không sao chép ba thứ, và đây là lý do:

1. **Schematic** — Alice đọc qua Litematica. Ở đây là interface `SchematicView`
   để không phụ thuộc mod nào. Không cắm gì thì module chạy ở chế độ "lấy block
   đang cầm làm kỳ vọng".
2. **Sneak** — bản gốc bật/tắt `sneakKey` quanh lần đặt. Cách đó chỉ hiệu quả
   khi lần đặt rơi đúng tick client gửi input. Giữ nguyên vì đó là hành vi gốc,
   nhưng có ghi chú.
3. **Inventory pick** — chỉ hotbar, vì giá trị enum của `fw` chưa giải mã được.
