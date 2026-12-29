# SMP_gun (Minecraft Fabric 1.20.1 / GeckoLib 4)

Bản mod gộp từ **SMP Gunsmith (v12)** và **Hellsing Guns (v17)**.

## Thay đổi chính
- **Mod ID:** `smp_gun` (tên hiển thị: `SMP_gun`). Fabric Loader 1.20.1 chỉ cho phép chữ thường trong `id`, các namespace tài nguyên gốc (`matchlock_mod`, `hellsing_guns`) được giữ nguyên để không lỗi model/texture/sound/save cũ.
- **Xoá công thức chế tạo:** Đã xoá `hellsing_454_casull.json` và `hellsing_13mm_jackal.json`. Giữ nguyên công thức `copper_ammo.json` và `gunsmith_workbench.json`.
- **Tầm bắn súng lục = 20 block:**
  - `RepeatingFlintlockPistolItem.MAX_DAMAGE_RANGE = 20.0` (trước đây 15.0).
  - `HellsingBulletEntity.MAX_RANGE = 20.0` (áp dụng cho cả `.454 Casull` và `13mm Jackal`, có lưu/đọc NBT `StartPos` & `MaxRange`).
  - `MatchlockMusket` (súng trường) giữ nguyên tầm bắn cũ.
- **Tab Sáng tạo riêng:** Thêm tab `SMP_gun` (`smp_gun:smp_gun_tab`) chứa toàn bộ vật phẩm của mod (Bàn chế tạo súng, Súng hỏa mai, Súng lục ổ xoay, Đạn đồng, Casull, Jackal). Các mục cũ trong Combat / Functional vẫn được giữ.
- **Tương thích bàn chế tạo súng:** Cho phép chuột phải mở `Gunsmith Workbench` ngay cả khi đang cầm Casull hoặc Jackal.

## Cách build
1. Đẩy toàn bộ nội dung repo lên GitHub để GitHub Actions tự động chuyển đổi âm thanh (`.wav`/`.aac` → `.ogg`) và build file `.jar` bằng Gradle 8.6 + JDK 17.
2. Hoặc build thủ công trên máy (cài sẵn JDK 17, Gradle 8.6 và `ffmpeg` để convert thư mục `sound_src/` sang `src/main/resources/assets/hellsing_guns/sounds/`).
