# KẾ HOẠCH TRIỂN KHAI & KIỂM SOÁT DỰ ÁN
**Dự án:** Hệ thống Mô phỏng Quản lý Nhà bếp Đa luồng (`RestaurantManagementSystem`)  
**Công nghệ:** Java, Spring Boot (MVC), Multithreading (`Thread`, `Runnable`, `ConcurrentLinkedQueue`, `ReentrantLock`), HTML/CSS/JS

---

## 1. Mục tiêu & Phạm vi Chức năng

Hệ thống mô phỏng hoạt động của một nhà bếp chuyên nghiệp với nhiều đầu bếp làm việc đồng thời trên một hàng đợi món ăn chung, đảm bảo tính toàn vẹn dữ liệu và trực quan hóa trên giao diện Web:

1. **Quản lý danh sách món ăn:** Tạo ngẫu nhiên 10–20 món ăn (mã ID, tên món, thời gian nấu ngẫu nhiên 1–5 giây) và đưa vào hàng đợi chung.
2. **Quản lý đầu bếp & quá trình nấu:** Khởi tạo mặc định 3 đầu bếp (mỗi đầu bếp là một `Thread` hoặc `Runnable`), lấy món từ hàng đợi, mô phỏng thời gian nấu bằng `Thread.sleep()`, thông báo hoàn thành và tiếp tục lấy món kế tiếp.
3. **Tự động xử lý đến khi hết món:** Đảm bảo không lấy trùng món, tự động kết thúc luồng khi hàng đợi rỗng, chờ tất cả đầu bếp hoàn thành để chuyển trạng thái phiên sang **Đã kết thúc**.
4. **Tùy chỉnh & So sánh hiệu suất:** Cho phép nhập số đầu bếp $N$ ($N \ge 1$, mặc định 3) và chạy chế độ so sánh hiệu năng giữa **1, 3 và 5 đầu bếp**.
5. **Ghi nhật ký hoạt động (Logs):** Lưu vết chi tiết tên đầu bếp, tên món, thời điểm bắt đầu, thời điểm kết thúc, tổng thời gian nấu và hiển thị lên Web.
6. **Thống kê đồng bộ (`ReentrantLock`):** Sử dụng `ReentrantLock` để đếm số món đã nấu và tổng thời gian nấu của từng đầu bếp, ngăn chặn Race Condition và hiển thị bảng tổng kết cuối phiên.

---

## 2. Cấu trúc Thư mục Dự án

```text
RestaurantManagementSystem/
├── src/main/java/com/example/restaurantmanagement/
│   ├── controller/          # Điều hướng trang & cung cấp REST API (/api/...)
│   ├── model/
│   │   ├── Dish.java        # Thực thể món ăn & trạng thái (WAITING, COOKING, DONE)
│   │   ├── CookingLog.java  # Bản ghi nhật ký quá trình nấu
│   │   └── ChefStat.java    # Thống kê đầu bếp & khóa đồng bộ ReentrantLock
│   ├── service/
│   │   └── KitchenService.java # Lõi xử lý đa luồng, hàng đợi & so sánh 1-3-5
│   └── RestaurantManagementSystemApplication.java
└── src/main/resources/
    ├── static/              # Tài nguyên tĩnh (CSS, JS)
    └── templates/           # 6 màn hình giao diện (index, dishes, chefs, queue, logs, analytics)
```

---

## 3. Lộ trình 5 Giai đoạn & Checkpoint Kiểm soát

### Giai đoạn 1: Chuẩn hóa Model & Cơ chế Đồng bộ (`model/`)
* **Công việc:**
  * Hoàn thiện `Dish.java` với các thuộc tính: `id`, `name`, `cookSeconds` (1–5s), `status`, `chefName`.
  * Hoàn thiện `CookingLog.java` lưu thông tin: `chefName`, `dishName`, `startTime`, `endTime`, `durationSeconds`.
  * Hoàn thiện `ChefStat.java` tích hợp `ReentrantLock` để cập nhật an toàn số món hoàn thành và tổng thời gian nấu của từng đầu bếp.
* **Checkpoint 1:** Khởi tạo thành công danh sách 10–20 món mẫu; kiểm thử gọi hàm cập nhật thống kê từ nhiều luồng giả lập không xảy ra sai lệch số liệu.

### Giai đoạn 2: Xây dựng Lõi Mô phỏng Đa luồng (`KitchenService.java`)
* **Công việc:**
  * Sinh danh sách 10–20 món và nạp vào `ConcurrentLinkedQueue<Dish>`.
  * Viết logic `Runnable` / `Thread` cho $N$ đầu bếp (mặc định $N = 3$, kiểm tra $N \ge 1$).
  * Triển khai vòng lặp: lấy món $\rightarrow$ cập nhật trạng thái đang nấu $\rightarrow$ `Thread.sleep()` $\rightarrow$ ghi nhận hoàn thành qua `ReentrantLock` $\rightarrow$ lặp lại cho đến khi hết món.
  * Sử dụng cơ chế chờ luồng (`join()` hoặc `ExecutorService.awaitTermination()`) để xác định chính xác thời điểm tất cả đầu bếp hoàn thành và cập nhật trạng thái kết thúc phiên.
  * Xây dựng hàm chạy tuần tự 3 cấu hình **1, 3 và 5 đầu bếp** trên cùng bộ dữ liệu món ăn để phục vụ tính năng so sánh.
* **Checkpoint 2:** Chạy thử nghiệm trong Service với $N=1, 3, 5$: không trùng món, không sót món, log ghi nhận đủ số lượng món ban đầu.

### Giai đoạn 3: Thiết kế Controller & REST API (`controller/`)
* **Công việc:**
  * Cấu hình route điều hướng cho 6 trang giao diện (`index.html`, `dishes.html`, `chefs.html`, `queue.html`, `logs.html`, `analytics.html`).
  * Xây dựng các API endpoint:
    * `POST /api/menu` (tạo mới danh sách 10–20 món).
    * `POST /api/start?chefs={N}` (bắt đầu phiên mô phỏng với $N$ đầu bếp).
    * `GET /api/status` (trả về snapshot thời gian thực: trạng thái phiên, danh sách món, trạng thái đầu bếp, log, thống kê).
    * `POST /api/compare` (chạy và trả về kết quả so sánh 1, 3, 5 đầu bếp).
* **Checkpoint 3:** Kiểm tra tất cả endpoint bằng trình duyệt hoặc Postman, đảm bảo trả về đúng định dạng JSON và mã HTTP 200.

### Giai đoạn 4: Kết nối Giao diện Web (`templates/` & `static/js/`)
* **Công việc:**
  * **Trang Tổng quan (`index.html`):** Nối các thẻ KPI, thanh tiến trình tổng thể, bảng hoạt động đầu bếp và biểu đồ cập nhật theo thời gian thực (polling 500ms).
  * **Trang Quản lý món ăn (`dishes.html`):** Nối nút tạo danh sách món, bộ lọc trạng thái, tìm kiếm và phân trang.
  * **Trang Quản lý đầu bếp (`chefs.html`):** Nối ô nhập số lượng đầu bếp $N$ ($N \ge 1$) và các nút chạy thử nhanh 1, 3, 5 đầu bếp.
  * **Trang Hàng đợi (`queue.html`):** Đồng bộ 3 cột *Hàng đợi – Đang xử lý – Đã hoàn thành*.
  * **Trang Nhật ký (`logs.html`) & Thống kê (`analytics.html`):** Hiển thị bảng log chi tiết, bảng thống kê cuối phiên từ `ReentrantLock` và biểu đồ so sánh 1–3–5 đầu bếp.
* **Checkpoint 4:** Thao tác trọn vẹn trên trình duyệt từ lúc tạo món, chạy mô phỏng đến khi kết thúc phiên; giao diện cập nhật mượt mà không cần tải lại trang.

### Giai đoạn 5: Kiểm thử Tình huống Biên (Edge-Cases) & Nghiệm thu
* **Công việc:**
  * Kiểm thử nhập $N \le 0$ hoặc ký tự không hợp lệ (hệ thống tự động cảnh báo hoặc chuẩn hóa về $N \ge 1$).
  * Kiểm thử chạy lại mô phỏng nhiều lần liên tiếp (đảm bảo dữ liệu phiên cũ được làm sạch hoàn toàn, không cộng dồn log/thống kê).
  * Đối chiếu kết quả so sánh 1, 3 và 5 đầu bếp để đảm bảo tính logic về thời gian thực thi.
* **Checkpoint 5:** Hoàn tất toàn bộ checklist chức năng, sẵn sàng đóng gói và trình bày.

---

## 4. Gợi ý Phân công Công việc trong Nhóm

| Vai trò / Thành viên | Phạm vi phụ trách chính | Tệp tin liên quan |
| :--- | :--- | :--- |
| **Thành viên 1 (Core & Concurrency)** | Thiết kế Model, cơ chế khóa `ReentrantLock`, hàng đợi và luồng xử lý đa luồng của đầu bếp. | `Dish.java`, `CookingLog.java`, `ChefStat.java`, `KitchenService.java` |
| **Thành viên 2 (Backend API & Controller)** | Xây dựng REST API, điều hướng trang MVC, xử lý tham số đầu vào và tính năng so sánh 1–3–5 đầu bếp. | `KitchenController.java`, `KitchenService.java` |
| **Thành viên 3 (Frontend Integration & QA)** | Nối dữ liệu API vào 6 trang HTML/JS, kiểm thử luồng real-time, kiểm thử các trường hợp biên và tổng hợp báo cáo. | `templates/*.html`, `static/js/*`, `static/css/*` |

---

## 5. Quy tắc Phối hợp & Quản lý Source Code
* **Không tính toán giả ở Frontend:** Toàn bộ số liệu thống kê (số món đã nấu, tổng thời gian nấu) phải được tính toán tại Backend dưới sự bảo vệ của `ReentrantLock` và gửi qua API.
* **Quản lý trạng thái luồng:** Luôn sử dụng `try { ... } finally { lock.unlock(); }` khi thao tác với `ReentrantLock` và xử lý `InterruptedException` đúng chuẩn trong `Thread.sleep()`.
* **Đồng bộ tiến độ:** Cập nhật trạng thái hoàn thành theo từng **Checkpoint** trước khi ghép nối sang phần tiếp theo.