# Lộ trình hệ thống phân tán

## Mục tiêu

Tách xử lý HTTP khỏi xử lý bếp, cho phép tăng số tiến trình worker và số consumer thread độc lập. PostgreSQL là nguồn dữ liệu chuẩn; RabbitMQ chuyển việc giữa các tiến trình. Thiết kế chấp nhận giao nhận ít nhất một lần (at-least-once), vì vậy worker phải xử lý thông điệp trùng mà không làm sai trạng thái đơn.

## Trạng thái hiện tại trong dự án

- `app` chạy vai trò API; `kitchen-worker` chạy cùng ứng dụng ở vai trò worker, không mở HTTP server.
- API ghi đơn và sự kiện vào PostgreSQL; outbox publisher chuyển sự kiện sang RabbitMQ sau khi transaction DB đã tạo dữ liệu.
- Worker nhận tác vụ qua queue bền vững, có dead-letter queue, prefetch 1 và concurrency cấu hình được.
- Worker khóa dòng món trong PostgreSQL khi bắt đầu/tiếp tục nấu và khi hoàn tất. Điều này giúp nhiều worker cùng nhận lại một message mà không nấu trùng trạng thái.
- VNPay, reservation thanh toán và bảng đơn hiện vẫn dùng chung ứng dụng/API; chưa tách thành dịch vụ triển khai độc lập.

### Chạy một Web Service trên Render

Render deployments that run only the web service can process kitchen tasks in the API process. This mode is enabled by default with `APP_KITCHEN_EMBEDDED_WORKER_ENABLED=true`; it polls the database queue and starts cooking tasks after the order transaction commits. Set the variable to `false` when deploying a separate RabbitMQ worker, as in Docker Compose.

## Các giai đoạn

### Giai đoạn 1 — Tách tiến trình và xử lý bếp song song (đã có nền tảng)

Giữ API stateless, để PostgreSQL lưu trạng thái, và chuyển tác vụ bếp qua outbox + RabbitMQ. Tăng tải bằng cách nhân bản worker:

```powershell
docker compose up -d --build --scale kitchen-worker=3
```

`KITCHEN_CONCURRENCY` là số consumer thread trong mỗi worker process. Ví dụ 3 worker với concurrency 3 tạo tối đa 9 consumer đồng thời. Chọn giá trị theo khả năng DB và năng lực bếp, không chỉ theo số CPU.

### Giai đoạn 2 — Làm chắc tính tin cậy khi chạy nhiều replica

1. Bổ sung integration tests với PostgreSQL và RabbitMQ thật (Testcontainers): publish/consume, retry, dead-letter, worker restart, và hai worker nhận cùng một item.
2. Đặt giới hạn retry có backoff và chính sách xử lý DLQ; hiện queue có DLQ nhưng chưa có luồng vận hành/replay.
3. Theo dõi tuổi sự kiện outbox cũ nhất, số message ready/unacked, số lần retry và độ trễ nấu.
4. Kiểm tra lại mức cô lập và khóa cho mọi thao tác cạnh tranh như đặt bàn, xác nhận thanh toán và mở bàn; bảo đảm ghi DB có điều kiện/idempotency key.
5. Tạo chỉ mục và cảnh báo dựa trên tải đo thực tế; không tăng concurrency vượt giới hạn kết nối PostgreSQL.

### Giai đoạn 3 — Tách bounded context thành dịch vụ

Tách dần theo năng lực và hợp đồng sự kiện, không tách chỉ để tăng số tiến trình:

1. `order-service`: nhận đơn, kiểm tra bàn, ghi đơn và outbox.
2. `kitchen-worker`: tiêu thụ sự kiện và cập nhật tiến độ món.
3. `payment-service`: tích hợp VNPay, xử lý callback idempotent, phát sự kiện thanh toán.
4. `table-service` hoặc phần bàn trong order-service: quản lý session bàn và khóa/mở bàn.

Mỗi dịch vụ cần sở hữu dữ liệu của mình hoặc có ranh giới ghi rõ ràng, API/event có version, timeout, retry và correlation ID. Chỉ chuyển sang database riêng khi đã xác định được giao dịch liên dịch vụ và cách đồng bộ; không cho nhiều dịch vụ cùng ghi tùy tiện vào một schema.

### Giai đoạn 4 — Vận hành và mở rộng

- Thêm health/readiness checks cho DB và broker, graceful shutdown, log có `correlationId`/`eventId`, metrics và tracing.
- Chạy API nhiều replica sau reverse proxy/load balancer; giữ session/token và dữ liệu giỏ hàng ở nơi dùng chung nếu cần.
- Chạy worker theo tải queue; đặt giới hạn tài nguyên, kết nối DB và chính sách rolling update.
- Thiết lập backup/restore PostgreSQL, lưu trữ RabbitMQ phù hợp, kiểm thử phục hồi và quy trình xử lý DLQ.

## Nguyên tắc triển khai

- Không dùng thread in-memory làm hàng đợi công việc giữa các process.
- Không giữ transaction DB mở trong lúc gọi mạng hoặc chờ nấu. Transaction chỉ khóa/cập nhật trạng thái; thời gian nấu xảy ra ngoài transaction.
- Coi message có thể tới nhiều lần; DB là chốt idempotency cuối cùng.
- Mở rộng theo phép đo: throughput, queue depth, độ trễ, lỗi, CPU/RAM và pool kết nối DB.

## Liên quan đến trang thanh toán

`src/main/resources/templates/thanhtoanthanhcong.html` là giao diện biên nhận sau VNPay; nó đọc trạng thái giao dịch từ API. Trang này không định nghĩa kiến trúc hoặc lộ trình phân tán. Phần thanh toán phân tán cần hoàn thiện ở backend: callback idempotent, reservation có hết hạn, đối soát và phát sự kiện sau commit.
