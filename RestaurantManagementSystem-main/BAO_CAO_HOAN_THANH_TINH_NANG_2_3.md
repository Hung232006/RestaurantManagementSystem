# BÁO CÁO HOÀN THÀNH TÍNH NĂNG 2 & 3

**Dự án:** Hệ thống Mô phỏng Quản lý Nhà bếp Đa luồng (`RestaurantManagementSystem`)  
**Phạm vi:** Hoàn thiện hai tính năng trong tài liệu `tính năng.docx`:
- **Tính năng 2:** Quản lý đầu bếp và quá trình nấu (Bắt buộc)
- **Tính năng 3:** Tự động xử lý đến khi hết món (Bắt buộc)

---

## 1. Mục tiêu và phạm vi đã thực hiện

### Tính năng 2 – Quản lý đầu bếp và quá trình nấu
| Yêu cầu | Trạng thái | Cách đáp ứng |
|---|---|---|
| Khởi tạo mặc định 3 đầu bếp | Hoàn thành | `DEFAULT_CHEF_COUNT = 3`; `/api/start` không truyền `chefs` sẽ dùng 3; `startSimulation(null)` cũng dùng 3 |
| Mỗi đầu bếp là một `Thread` hoặc `Runnable` | Hoàn thành | `KitchenService.ChefWorker implements Runnable`, mỗi đầu bếp chạy trong một `java.lang.Thread` riêng |
| Mỗi đầu bếp lấy một món từ hàng đợi | Hoàn thành | `ConcurrentLinkedQueue<Dish>` dùng chung; mỗi vòng lặp gọi `queue.poll()` |
| Hiển thị món đang nấu | Hoàn thành | `Dish` chuyển `COOKING` + gán `chefName`; `chefStats.currentDish` cập nhật dạng `Tên món (Xs)`; trả qua `GET /api/status` để các trang `index.html`, `chefs.html`, `queue.html`, `dishes.html` hiển thị |
| Mô phỏng thời gian nấu bằng `Thread.sleep()` | Hoàn thành | Mặc định dùng `millis -> Thread.sleep(millis)` với `cookSeconds * 1000L` |
| Thông báo khi hoàn thành món ăn | Hoàn thành | Ghi log server (`SLF4J`) khi bắt đầu/hoàn thành; cập nhật `CookingLog` và thống kê; trạng thái món chuyển `DONE` |
| Tiếp tục lấy món tiếp theo | Hoàn thành | Vòng lặp `while` của mỗi đầu bếp tiếp tục `poll()` cho tới khi hàng đợi rỗng |

### Tính năng 3 – Tự động xử lý đến khi hết món
| Yêu cầu | Trạng thái | Cách đáp ứng |
|---|---|---|
| Đầu bếp tự động lấy món tiếp theo | Hoàn thành | Vòng lặp tự động trong `ChefWorker.run()` |
| Không lấy trùng món | Hoàn thành | `ConcurrentLinkedQueue.poll()` là thao tác nguyên tử; mỗi phiên tạo bản sao `Dish` mới qua `copyForNewRun()`; đã kiểm thử với nhiều đầu bếp chạy đồng thời |
| Không có món thì đầu bếp kết thúc công việc | Hoàn thành | `poll()` trả `null` → thoát vòng lặp, cập nhật `currentDish = "Đã hoàn thành"` |
| Chờ tất cả đầu bếp hoàn thành | Hoàn thành | Một thread điều phối `kitchen-coordinator` gọi `join()` lần lượt trên toàn bộ thread đầu bếp |
| Xác định trạng thái mô phỏng đã kết thúc | Hoàn thành | Trạng thái phiên chuyển `RUNNING → COMPLETED`; `isRunning = false`, `isFinished = true`; ghi nhận `endedNanos` để tính tổng thời gian |

### Phần hỗ trợ bắt buộc để 2 tính năng chạy được end-to-end
Frontend đã có sẵn 6 trang HTML gọi các API `/api/menu`, `/api/start`, `/api/status` nhưng trước đây backend chưa có. Trong phần việc này đã bổ sung:
- `POST /api/menu?count=N`: tạo danh sách 10–20 món (điều kiện cần để đầu bếp có món mà nấu).
- `POST /api/start?chefs=N`: bắt đầu phiên với N đầu bếp.
- `GET /api/status`: trả snapshot JSON đúng các trường mà giao diện đang đọc.
- Cho phép các request `POST` tới `/api/**` đi qua CSRF filter (nếu không, các nút bấm `fetch` hiện có sẽ bị HTTP 403).

---

## 2. Hiện trạng trước khi thực hiện

- `KitchenService.java` trống hoàn toàn (chỉ khai báo class).
- Chưa có REST controller nào cho `/api/menu`, `/api/start`, `/api/status`; toàn bộ giao diện gọi API sẽ thất bại.
- `Dish`, `CookingLog`, `ChefStat.StatsStore` (có `ReentrantLock`) đã tồn tại nhưng chưa được nối vào luồng mô phỏng.
- Chưa có `spring-boot-starter-test`, chưa có test nào.
- `SecurityConfig` bật CSRF mặc định nên các lệnh `fetch(..., { method: "POST" })` từ frontend sẽ bị chặn khi đã đăng nhập.

---

## 3. Hướng làm và kiến trúc triển khai

### 3.1. Luồng hoạt động tổng quát

```text
POST /api/menu?count=N
        │
        ▼
KitchenService.generateMenu(count)
  - Validate 10 ≤ count ≤ 20
  - Tạo N Dish (id duy nhất, tên món, cookSeconds ngẫu nhiên 1–5)
  - Lưu menu gốc + tạo activeDishes (bản sao WAITING) cho giao diện xem trước
        │
POST /api/start?chefs=N
        │
        ▼
KitchenService.startSimulation(N)
  - Validate N ≥ 1 (mặc định 3)
  - Nếu chưa có menu → tự tạo 15 món
  - Tạo bản sao Dish mới cho phiên (tránh dính trạng thái phiên cũ)
  - Reset StatsStore (xóa log/thống kê phiên cũ)
  - Tạo ConcurrentLinkedQueue chứa các món của phiên
  - Tạo N Thread(ChefWorker) → start() từng thread
  - Tạo thread kitchen-coordinator chạy join() các ChefWorker
  - Trả response HTTP ngay (không bắt request chờ hết mô phỏng)
        │
        ▼
Mỗi ChefWorker (Runnable) lặp:
  1. dish = queue.poll()
  2. Nếu null → đặt currentDish = "Đã hoàn thành" → kết thúc thread
  3. Gán dish.chefName, dish.status = COOKING
  4. Cập nhật currentDish = "Tên món (Xs)"
  5. Thread.sleep(cookSeconds * 1000L)
  6. StatsStore.recordCompletedDish(...) dưới ReentrantLock
     (tăng số món, cộng tổng thời gian, thêm CookingLog)
  7. dish.status = DONE → quay lại bước 1
        │
        ▼
kitchen-coordinator join() xong toàn bộ ChefWorker
  - Ghi endedNanos
  - sessionStatus = COMPLETED
  - isRunning = false, isFinished = true
```

### 3.2. Các quyết định kỹ thuật chính

1. **Hàng đợi chung `ConcurrentLinkedQueue`**
   - `poll()` là thao tác nguyên tử nên hai đầu bếp không thể lấy cùng một phần tử, đáp ứng yêu cầu "Không lấy trùng món".
   - Mỗi lần chạy tạo các bản sao `Dish` mới từ `menu` gốc bằng `copyForNewRun()`, nên chạy lại mô phỏng không bị lẫn trạng thái `DONE`/`COOKING` hay `chefName` của lần trước.

2. **Mỗi đầu bếp là một `Runnable` chạy trên `Thread` riêng**
   - Tên thread trùng tên đầu bếp (`Đầu bếp 1`, `Đầu bếp 2`, …) để log dễ theo dõi.
   - Thread được đặt `daemon = true` để không giữ tiến trình JVM sống nếu ứng dụng dừng đột ngột.

3. **Mô phỏng thời gian nấu bằng `Thread.sleep()`**
   - Mặc định `Sleeper = millis -> Thread.sleep(millis)`.
   - Có constructor package-private nhận `Sleeper` để test chạy nhanh mà vẫn kiểm tra được đúng logic và có riêng một test dùng `Thread.sleep()` thật.
   - `InterruptedException` được bắt: khôi phục cờ interrupt, trả món về `WAITING` và đưa lại vào hàng đợi, cập nhật trạng thái đầu bếp.

4. **Đồng bộ thống kê bằng `ReentrantLock` có sẵn**
   - Tái sử dụng `ChefStat.StatsStore` (đã viết đúng `try/finally` với `ReentrantLock`):
     - `updateCurrentDish`: cập nhật món đang nấu.
     - `recordCompletedDish`: tăng số món đã nấu, cộng tổng thời gian nấu, thêm `CookingLog` (chef, món, thời điểm bắt đầu/kết thúc, thời gian nấu).
     - `getChefStatsSnapshot`, `getLogsSnapshot`: trả bản sao dữ liệu an toàn cho API.
   - Không có race condition vì mọi thao tác ghi/đọc thống kê đều đi qua khóa.

5. **Chờ tất cả đầu bếp bằng `join()` mà không chặn HTTP request**
   - `POST /api/start` chỉ khởi tạo thread và trả về ngay, trả lời nhanh cho trình duyệt.
   - Thread `kitchen-coordinator` gọi `join()` từng `ChefWorker`; sau khi tất cả kết thúc mới chuyển trạng thái phiên sang `COMPLETED`. Vì vậy `isFinished = true` chỉ xảy ra khi mọi món đã xử lý xong và mọi đầu bếp đã dừng.

6. **Khóa vòng đời phiên (`lifecycleLock`) + trạng thái phiên**
   - Dùng lại enum `SessionStatus` sẵn có: `PREPARING → RUNNING → COMPLETED`.
   - Không cho phép bắt đầu phiên mới hoặc tạo lại menu khi đang `RUNNING` (trả HTTP 409).
   - Khi tạo menu mới hoặc bắt đầu phiên mới, dữ liệu thống kê/log của phiên cũ được reset hoàn toàn.

7. **Tự động tạo menu nếu người dùng bấm "Bắt đầu mô phỏng" khi chưa có món**
   - Nếu `menu` rỗng, `startSimulation` tự gọi `generateMenuLocked(15)` để trang Tổng quan vẫn chạy được ngay.

8. **DTO `SimulationStatus` khớp đúng hợp đồng JSON của frontend**
   - Model `Dish` có getter `getCookingTimeSeconds()` nhưng frontend đọc `cookTimeSeconds`; `ChefStat` có `cookedCount`/`totalCookingSeconds` nhưng frontend đọc `dishesCooked`/`totalCookTimeSeconds`. Vì vậy đã tạo record DTO riêng để map đúng tên trường, tránh lỗi hiển thị `undefined` trên giao diện.
   - `@JsonProperty("isRunning")` / `@JsonProperty("isFinished")` đảm bảo JSON có đúng tên boolean mà các trang HTML đang dùng.

9. **CSRF cho REST API**
   - Thêm `.csrf(csrf -> csrf.ignoringRequestMatchers("/api/**"))` trong `SecurityConfig` để các lệnh `fetch` POST hiện có của frontend hoạt động sau khi đăng nhập. Các request `/api/**` vẫn yêu cầu đăng nhập như mọi trang khác.

---

## 4. Các file đã thay đổi / thêm mới

| File | Loại | Nội dung |
|---|---|---|
| `src/main/java/.../service/KitchenService.java` | Sửa (hoàn thiện từ file rỗng) | Lõi mô phỏng đa luồng: tạo menu, quản lý phiên, `ChefWorker` (Runnable/Thread), hàng đợi `ConcurrentLinkedQueue`, `Thread.sleep`, `join`, thống kê/log qua `StatsStore`, snapshot trạng thái, validate N và số lượng món |
| `src/main/java/.../model/SimulationStatus.java` | Thêm mới | Record DTO snapshot JSON cho `/api/status` (`isRunning`, `isFinished`, `status`, `chefCount`, `elapsedSeconds`, `dishes`, `chefStats`, `logs`, `benchmarkHistory`) |
| `src/main/java/.../controller/KitchenApiController.java` | Thêm mới | REST API: `POST /api/menu`, `POST /api/start`, `GET /api/status`; trả 400 cho dữ liệu không hợp lệ, 409 khi đang chạy |
| `src/main/java/.../config/SecurityConfig.java` | Sửa | Bỏ yêu cầu CSRF cho `/api/**` để `fetch` POST từ giao diện hoạt động |
| `pom.xml` | Sửa | Thêm `spring-boot-starter-test` (scope `test`) |
| `src/test/java/.../service/KitchenServiceTest.java` | Thêm mới | 11 test cho logic mô phỏng, đồng thời, trạng thái, validate, chạy lại, sleep thật |
| `src/test/java/.../controller/KitchenApiControllerTest.java` | Thêm mới | 7 test cho REST API và hợp đồng JSON với frontend |
| `BAO_CAO_HOAN_THANH_TINH_NANG_2_3.md` | Thêm mới | Báo cáo này |

---

## 5. API đã bổ sung

| Method & Path | Tham số | Thành công | Lỗi |
|---|---|---|---|
| `POST /api/menu` | `count` (mặc định 15), hợp lệ 10–20 | `200 {"message": "...", "count": N}` | `400` nếu count ngoài 10–20; `409` nếu đang chạy |
| `POST /api/start` | `chefs` (mặc định 3), hợp lệ ≥ 1 | `200 {"message": "...", "chefs": N}` | `400` nếu chefs < 1; `409` nếu phiên đang chạy |
| `GET /api/status` | Không | `200` JSON snapshot như mô tả dưới đây | — |

Ví dụ cấu trúc JSON `/api/status` (đúng các trường frontend đang đọc):

```json
{
  "isRunning": true,
  "isFinished": false,
  "status": "RUNNING",
  "chefCount": 3,
  "elapsedSeconds": 2.4,
  "dishes": [
    { "id": "1", "name": "Phở bò", "status": "COOKING", "cookTimeSeconds": 4, "chefName": "Đầu bếp 1" }
  ],
  "chefStats": [
    { "chefName": "Đầu bếp 1", "currentDish": "Phở bò (4s)", "dishesCooked": 0, "totalCookTimeSeconds": 0 }
  ],
  "logs": [
    { "chefName": "Đầu bếp 2", "dishId": "2", "dishName": "Bún chả", "startTime": "10:00:00", "endTime": "10:00:02", "durationSeconds": 2 }
  ],
  "benchmarkHistory": []
}
```

---

## 6. Kiểm thử đã tiến hành

### Lệnh chạy
```bash
mvn test
```
(Kết quả lần cuối: **EXIT_CODE = 0**, **18/18 test pass**, 0 failure, 0 error.)

### 6.1. `KitchenServiceTest` – 11 test
| Test | Nội dung kiểm tra |
|---|---|
| `generateMenuCreatesValidWaitingDishes` | Tạo 13 món: đủ số lượng, ID/tên không trùng, cook time 1–5, trạng thái `WAITING`, chưa chạy, chưa kết thúc, `chefCount = 3` |
| `generateMenuRejectsInvalidCount` | Từ chối count 9, 21, 0, -5 |
| `startSimulationRejectsInvalidChefCount` | Từ chối N = 0, -1 và không làm thay đổi trạng thái phiên |
| `startSimulationWithoutMenuAutoCreatesDefaultMenu` | Bắt đầu khi chưa có menu tự tạo 15 món và xử lý xong |
| `defaultChefCountIsThreeAndAllDishesAreProcessed` | Mặc định đúng 3 đầu bếp tên `Đầu bếp 1..3`; tất cả món `DONE`; 12 log; trạng thái `COMPLETED`, `isFinished = true` |
| `concurrentChefsNeverTakeDuplicateDishesAndStatsMatchLogs` | 5 đầu bếp chạy đồng thời với 20 món: 20 log, 20 dish ID duy nhất, không trùng/sót món; tổng số món và tổng thời gian từng đầu bếp khớp với log; định dạng giờ, duration 1–5 |
| `runsCorrectlyWithOneThreeAndFiveChefs` | Chạy đúng với N = 1, 3, 5; số stats đúng N; 10 món đều hoàn thành |
| `chefsWithoutDishesFinishImmediatelyWhenThereAreMoreChefsThanDishes` | 15 đầu bếp / 10 món: đầu bếp không có món vẫn kết thúc, tổng món nấu = 10, tất cả `Đã hoàn thành` |
| `restartingSimulationClearsPreviousLogsAndStats` | Chạy lại lần 2 không cộng dồn log/thống kê (vẫn đúng 10 log, tổng món = 10) |
| `cannotStartOrRegenerateMenuWhileSimulationIsRunning` | Khi đang chạy: `isRunning = true`, có món `COOKING`; gọi start/menu bị `IllegalStateException`; sau khi release latch thì phiên hoàn tất bình thường |
| `defaultServiceSimulatesCookingWithRealSleep` | Dùng `Thread.sleep()` thật với 10 đầu bếp / 10 món; phiên chỉ kết thúc sau ≥ 1 giây và 10 log đầy đủ |

### 6.2. `KitchenApiControllerTest` – 7 test
| Test | Nội dung kiểm tra |
|---|---|
| `statusReturnsJsonContractExpectedByFrontend` | Kiểm tra toàn bộ tên trường JSON: `isRunning`, `isFinished`, `status`, `chefCount`, `elapsedSeconds`, `dishes[].cookTimeSeconds`, `chefStats[].dishesCooked/totalCookTimeSeconds/currentDish`, `logs[].startTime/endTime/durationSeconds`, `benchmarkHistory` |
| `generateMenuUsesDefaultCountAndReturnsOk` | `POST /api/menu` gọi service với count mặc định 15 |
| `generateMenuRejectsInvalidCountWithBadRequest` | `POST /api/menu?count=9` → 400 kèm thông báo lỗi |
| `startSimulationUsesDefaultThreeChefs` | `POST /api/start` gọi service với 3 đầu bếp |
| `startSimulationPassesRequestedChefCount` | `POST /api/start?chefs=5` truyền đúng 5 |
| `startSimulationReturnsBadRequestForInvalidChefCount` | `POST /api/start?chefs=0` → 400 |
| `startSimulationReturnsConflictWhenAlreadyRunning` | Bắt đầu khi đang chạy → 409 |

### 6.3. Các tình huống biên đã được kiểm chứng
- N = 0, N âm, count ngoài 10–20.
- Nhiều đầu bếp hơn số món.
- Chạy lại phiên mới không cộng dồn dữ liệu cũ.
- Gọi bắt đầu/tạo menu khi phiên đang chạy.
- Đảm bảo không trùng món khi 5 đầu bếp cùng `poll()` từ hàng đợi.
- Kiểm tra `Thread.sleep()` thật vẫn tạo độ trễ tương ứng.

---

## 7. Cách chạy và kiểm tra thủ công

1. Chạy test:
   ```bash
   mvn test
   ```
2. Chạy ứng dụng (cần PostgreSQL theo `src/main/resources/application.properties`, DB `database_rs`, tài khoản `admin` có sẵn trong `restaurant_simulation.sql`):
   ```bash
   mvn spring-boot:run
   ```
3. Trên trình duyệt:
   - Đăng nhập tại `/login`.
   - Vào **Quản lý món ăn** → chọn số lượng 10–20 → bấm **Tạo danh sách món ăn** (hoặc bỏ qua, bấm bắt đầu sẽ tự tạo 15 món).
   - Vào **Tổng quan** bấm **Bắt đầu mô phỏng** hoặc **Quản lý đầu bếp** nhập N (≥ 1, mặc định 3) → **Khởi chạy với N đầu bếp**.
   - Quan sát realtime (polling 500ms) tại Tổng quan, Quản lý đầu bếp, Hàng đợi, Nhật ký, Thống kê. Khi tất cả món `DONE`, trạng thái phiên chuyển "Đã hoàn thành".

---

## 8. Giới hạn và lưu ý hiện tại

- **Lưu trữ trong bộ nhớ:** Dữ liệu mô phỏng (menu, phiên, log, thống kê) đang giữ trong `KitchenService` theo mô hình in-memory của `CV (1).md`; chưa ghi vào các bảng PostgreSQL (`simulation_sessions`, `dishes`, `chefs`, `cooking_logs`) và sẽ mất khi khởi động lại ứng dụng. Phần này thuộc phạm vi lưu trữ DB/entity khác, chưa nằm trong 2 tính năng được giao.
- **Tính năng 4 (so sánh tự động 1–3–5):** `benchmarkHistory` trả mảng rỗng, chưa có `POST /api/compare` và chưa tự động chạy tuần tự 1/3/5. Tuy nhiên có thể chạy thủ công từng cấu hình N = 1, 3, 5 qua `/api/start?chefs=N`.
- **Tính năng 5 & 6:** Log và thống kê `ReentrantLock` đã được tạo/sử dụng trong lúc mô phỏng để phục vụ hiển thị (log, chefStats), nhưng chưa có lưu DB/thống kê cuối phiên chuyên biệt.
- **CSRF API:** `/api/**` đang được miễn CSRF để tương thích các lệnh `fetch` POST có sẵn của frontend; nếu nâng cấp bảo mật sau này có thể thêm CSRF token vào các template thay vì miễn trừ.
- Các file build trong `target/` không đưa vào commit (chỉ commit mã nguồn, test và báo cáo).

---

## 9. Commit

```text
feat: hoàn thiện quản lý đầu bếp và tự động xử lý món ăn
```
