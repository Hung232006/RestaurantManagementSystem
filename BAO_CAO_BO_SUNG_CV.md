# Báo cáo bổ sung hoàn thiện theo `CV (1).md`

## 1. Mục tiêu và phạm vi

- Đối chiếu project `RestaurantManagementSystem` với kế hoạch trong `CV (1).md`, sau đó **bổ sung các phần còn thiếu về chức năng, xử lý đồng thời, giao diện và kiểm thử**.
- **Giữ nguyên hoàn toàn `CV (1).md`** để làm tài liệu đối chiếu gốc.
- Không thay đổi luồng đặt món của khách hàng, không thay đổi cấu trúc package, không đổi sang PostgreSQL và không xóa các tính năng mở rộng ngoài CV (đăng nhập, Spring Security, H2, quản lý đơn khách hàng...).

## 2. Kết quả đối chiếu trước khi bổ sung

Trước khi sửa, các phần **đã đạt** gồm:

- Model `Dish`, `CookingLog`, `ChefStat.StatsStore` dùng `ReentrantLock` với `lock()/unlock()` trong `try/finally`.
- Tạo menu 10–20 món, mã/tên không trùng, thời gian nấu ngẫu nhiên 1–5 giây.
- Mặc định 3 đầu bếp, kiểm tra `N >= 1`, hàng đợi chung `ConcurrentLinkedQueue`, `Thread.sleep()`, ghi log và thống kê.
- Các trang giao diện và API chính đã có; giao diện polling 500 ms.
- `ReentrantLock` bảo vệ cập nhật thống kê, tránh race condition khi nhiều đầu bếp ghi nhận cùng lúc.

Các phần **còn thiếu/lệch** so với CV:

1. `compareChefCounts()` mới chỉ **ước lượng greedy** bằng tổng thời gian nấu, chưa thực sự chạy tuần tự 3 cấu hình 1–3–5 đầu bếp bằng luồng và `Thread.sleep()`.
2. Chạy lại mô phỏng trên cùng menu cũ (không tạo lại menu) cho log rỗng vì toàn bộ món đã ở trạng thái `DONE`.
3. Cơ chế kết thúc phiên dùng `AtomicInteger workersLeft` thay vì chờ `ExecutorService.awaitTermination()` như CV gợi ý.
4. Xử lý `InterruptedException` đã bắt lỗi nhưng món đang nấu bị bỏ dở, không được trả lại hàng đợi.
5. Chưa có test chạy đủ `N = 1, 3, 5`, chưa test `/api/compare`, chưa test chạy lại phiên trên cùng menu.
6. Giao diện chưa phản ánh trạng thái đang so sánh (`isComparing`) và chưa hiển thị lỗi khi thao tác bị từ chối (409 Conflict).

## 3. Hướng làm và các thay đổi đã thực hiện

### 3.1. Lõi mô phỏng đa luồng — `KitchenService.java`

#### a) So sánh 1–3–5 đầu bếp bằng chạy thật

- Viết lại `compareChefCounts()` theo hướng:
  1. Kiểm tra phiên nấu/so sánh hiện tại.
  2. Chụp **bản sao độc lập** của danh sách món hiện tại bằng `Dish.copyForNewRun()`.
  3. Lần lượt chạy cấu hình **1 đầu bếp**, **3 đầu bếp**, **5 đầu bếp** trên **cùng bộ món sao chép**.
  4. Mỗi cấu hình dùng hàng đợi `ConcurrentLinkedQueue` riêng, `StatsStore` riêng và `ExecutorService` riêng để không làm bẩn dữ liệu phiên đang hiển thị.
  5. Chờ tất cả luồng của từng cấu hình kết thúc bằng `pool.awaitTermination(...)` rồi đo thời gian thực tế bằng `System.nanoTime()`.
  6. Ghi 3 dòng kết quả vào `benchmarkHistory` theo định dạng:
     `Chế độ N đầu bếp hoàn thành trong X giây`.
- Kết quả so sánh là **thời gian mô phỏng thật** (có `Thread.sleep()`), không còn là công thức ước lượng.
- Trạng thái `isComparing` được đưa vào `/api/status` để frontend biết và khóa nút thao tác.
- Khóa `synchronized` chỉ giữ trong lúc kiểm tra/đặt cờ/chụp dữ liệu, **không giữ khóa trong suốt thời gian chạy so sánh** để `/api/status` vẫn trả lời trong lúc so sánh.

#### b) Chạy lại phiên trên cùng menu

- Bổ sung `prepareReplayIfNeeded()`:
  - Nếu còn món `WAITING` (ví dụ đơn khách đang chờ) thì giữ nguyên để nấu tiếp.
  - Nếu không còn món chờ (toàn bộ món menu thường đã `DONE`) thì tạo lại bản sao mới ở trạng thái `WAITING` cho các món menu thường.
  - Các món thuộc đơn khách hàng (`customerOrderId != null`) không bị chạy lại tự động.
- Nhờ đó bấm **Bắt đầu mô phỏng** lần nữa trên cùng menu sẽ chạy lại từ đầu với log/thống kê mới, không bị rỗng hay cộng dồn dữ liệu cũ.

#### c) Chờ luồng đúng theo CV

- Thay cơ chế `AtomicInteger workersLeft` bằng một luồng điều phối `kitchen-coordinator` gọi `workers.awaitTermination(...)`.
- Khi tất cả đầu bếp kết thúc, điều phối cập nhật:
  - `running = false`
  - `finished = true` nếu toàn bộ món đều `DONE`
  - `endedAtNanos` để chốt thời gian phiên.
- Có xử lý `InterruptedException` bằng cách khôi phục cờ ngắt và gọi `shutdownNow()`.

#### d) Xử lý ngắt và trạng thái món

- Đóng gói `Thread.sleep()` qua interface `Sleeper` để production dùng `Thread.sleep()` thật, còn test có thể dùng bản không chờ nhằm tăng tốc kiểm thử logic.
- Khi đầu bếp bị ngắt giữa chừng:
  - Món đang nấu được trả về `WAITING`, xóa tên đầu bếp và thời điểm bắt đầu.
  - Đưa món trở lại hàng đợi để không bị mất món.
  - Trạng thái đầu bếp chuyển thành `"Đã dừng"`.

#### e) Khóa trạng thái khi so sánh

- Các thao tác `generateMenu`, `addCustomerOrder`, `cancelCustomerOrder`, `startSimulation` đều kiểm tra `comparing` và bị từ chối (ném `IllegalStateException` hoặc trả `false`) khi đang so sánh, tránh thay đổi dữ liệu giữa lúc đo hiệu năng.

### 3.2. Controller và REST API

- `KitchenApiController`:
  - `POST /api/compare` trả `200` kèm `benchmarkHistory` gồm 3 kết quả; trả `409 Conflict` kèm `message` khi đang chạy phiên nấu hoặc đang so sánh dở.
  - `POST /api/start` bổ sung bắt `IllegalStateException` (đang so sánh) trả `409`; các lỗi `N < 1` vẫn trả `400`.
- `CustomerOrderApiController`:
  - Phân biệt lỗi xung đột trạng thái (`IllegalStateException`) trả `409` với lỗi dữ liệu không hợp lệ (`IllegalArgumentException`) trả `400`.

### 3.3. Giao diện Web

- `analytics.html`:
  - Nút **So sánh 1, 3, 5 đầu bếp** bị khóa trong lúc so sánh, đổi nhãn thành `Đang so sánh...`.
  - Hiển thị thông báo lỗi từ backend nếu không chạy được.
  - Chữ ký polling bổ sung `isComparing` và số lượng kết quả benchmark để giao diện tự cập nhật khi trạng thái đổi.
- `index.html`, `chefs.html`, `dishes.html`, `queue.html`:
  - Khóa nút bắt đầu/tạo menu khi đang chạy hoặc đang so sánh.
  - Hiển thị `alert` với `message` backend khi API trả `409`/`400` (không còn thất bại im lặng).
- Các trang vẫn giữ polling 500 ms; không cần tải lại trang.

### 3.4. Kiểm thử

Bổ sung test trong:

- `KitchenServiceTest`:
  - Chạy đủ `N = 1, 3, 5`: không trùng món, không sót món, log đủ số lượng, tổng thống kê khớp.
  - Chạy lại cùng menu mà không gọi `generateMenu()`: log vẫn đủ 10 và không cộng dồn.
  - So sánh 1–3–5: trả đủ 3 kết quả, không làm thay đổi trạng thái/log của phiên hiện tại, tắt cờ `isComparing`.
  - Từ chối gọi so sánh khi phiên nấu đang chạy.
- `KitchenApiControllerTest`:
  - `POST /api/compare` trả `200` và `benchmarkHistory` 3 phần tử.
  - `POST /api/compare` trả `409` khi không thể chạy.
  - `POST /api/start` trả `409` khi đang so sánh.

## 4. Đối chiếu lại theo CV sau khi bổ sung

| Mục tiêu / Giai đoạn | Hiện trạng |
|---|---|
| 1. Quản lý 10–20 món, ID/tên riêng, thời gian 1–5s, hàng đợi chung | Đạt |
| 2. Mặc định 3 đầu bếp, Runnable/Thread, lấy món, `Thread.sleep()`, thông báo hoàn thành, lấy món tiếp | Đạt |
| 3. Không trùng món, hết món thì dừng, chờ tất cả hoàn thành, trạng thái kết thúc | Đạt; dùng `awaitTermination()` |
| 4. Tùy chỉnh `N >= 1` và so sánh 1–3–5 | Đạt; so sánh chạy thật tuần tự 3 cấu hình |
| 5. Nhật ký đầy đủ trường và hiển thị Web | Đạt |
| 6. Thống kê bằng `ReentrantLock`, tránh race condition, bảng cuối phiên | Đạt |
| Giai đoạn 1 & Checkpoint 1 | Đạt; có test model/menu/thống kê đồng thời |
| Giai đoạn 2 & Checkpoint 2 | Đạt; có test chạy `N = 1, 3, 5` và so sánh thật |
| Giai đoạn 3 & Checkpoint 3 | Đạt ở mức test controller/MockMvc; API trả JSON đúng và có mã lỗi rõ ràng |
| Giai đoạn 4 & Checkpoint 4 | Đạt về code giao diện; 6 trang polling, khóa nút và hiển thị lỗi khi so sánh |
| Giai đoạn 5 & Checkpoint 5 | Đạt các yêu cầu chính: `N <= 0`, chạy lại nhiều lần, so sánh logic theo thời gian thực |

## 5. Kết quả kiểm thử

Chạy bằng Maven tại thư mục gốc:

```powershell
& "C:\Program Files\JetBrains\IntelliJ IDEA 2025.3.1\plugins\maven\lib\maven3\bin\mvn.cmd" test
```

Kết quả:

- `KitchenServiceTest`: **16/16** test đạt.
- `KitchenApiControllerTest`: **10/10** test đạt.
- Tổng: **26/26 test đạt**, 0 failure, 0 error.

## 6. Điểm khác biệt còn lại có chủ đích

1. **Cấu trúc `static/`**: CV mô tả `src/main/resources/static/` chứa CSS/JS, nhưng project hiện viết CSS/JS inline trong các file `templates/*.html`. Chức năng và polling vẫn hoạt động đầy đủ; việc tách file không ảnh hưởng logic mô phỏng nên được giữ nguyên để tránh rủi ro lớn cho giao diện.
2. **Tên package**: CV ghi `com.example.restaurantmanagement`, thực tế là `com.example.restaurantmanagementsystem`. Đổi package sẽ phá vỡ toàn bộ import/cấu hình nên giữ nguyên.
3. **Tính năng ngoài CV**: đăng nhập/đăng ký, Spring Security, H2, quản lý đơn khách hàng và các entity/repository vẫn được giữ nguyên, không ảnh hưởng phần mô phỏng bếp.
4. **CSRF khi gọi API bằng Postman**: các API `POST` cần CSRF token. Khi thao tác trên trình duyệt, token được lấy tự động từ meta tag trong template; nếu test bằng Postman cần lấy token/session tương ứng hoặc test qua trình duyệt.
5. **Thời gian so sánh thật**: `POST /api/compare` sẽ chạy tuần tự 3 lần mô phỏng có `Thread.sleep()` thật nên có thể mất vài chục giây tùy thời gian nấu của menu. Đây là hành vi đúng theo yêu cầu "chạy thật 1–3–5 đầu bếp"; giao diện đã hiển thị trạng thái `Đang so sánh...` trong lúc chờ.
6. **Kiểm thử trình duyệt tự động**: project hiện kiểm thử ở mức Service và MockMvc; chưa tích hợp Selenium/Playwright. Có thể nghiệm thu thủ công theo quy trình ở mục 7.

## 7. Quy trình kiểm tra thủ công gợi ý

1. Chạy ứng dụng bằng `mvn spring-boot:run` (hoặc chạy `RestaurantManagementSystemApplication` trong IDE).
2. Đăng ký/đăng nhập tài khoản.
3. Vào **Quản lý món ăn** (`/dishes.html`): tạo menu 10–20 món, kiểm tra tên, thời gian 1–5 giây, lọc/tìm kiếm/phân trang.
4. Vào **Quản lý đầu bếp** (`/chefs.html`): nhập `0` hoặc chữ để thấy cảnh báo; chạy thử các preset 1, 3, 5.
5. Quan sát **Tổng quan** (`/index.html`) và **Hàng đợi** (`/queue.html`): trạng thái cập nhật không cần tải lại trang, không có món trùng, kết thúc đủ món.
6. Vào **Nhật ký** (`/logs.html`) và **Thống kê** (`/analytics.html`): log đủ trường, bảng thống kê khớp, bấm **So sánh 1, 3, 5 đầu bếp** để chạy so sánh thật.
7. Sau khi phiên kết thúc, bấm **Bắt đầu mô phỏng** lần nữa trên cùng menu để kiểm tra chạy lại: log và thống kê phải là dữ liệu mới, không cộng dồn.

## 8. Danh sách file đã thay đổi

- `src/main/java/com/example/restaurantmanagementsystem/service/KitchenService.java`
- `src/main/java/com/example/restaurantmanagementsystem/controller/KitchenApiController.java`
- `src/main/java/com/example/restaurantmanagementsystem/controller/CustomerOrderApiController.java`
- `src/main/resources/templates/analytics.html`
- `src/main/resources/templates/chefs.html`
- `src/main/resources/templates/dishes.html`
- `src/main/resources/templates/index.html`
- `src/main/resources/templates/queue.html`
- `src/test/java/com/example/restaurantmanagementsystem/service/KitchenServiceTest.java`
- `src/test/java/com/example/restaurantmanagementsystem/controller/KitchenApiControllerTest.java`
- `BAO_CAO_BO_SUNG_CV.md` (báo cáo này)

Không thay đổi `CV (1).md`.
