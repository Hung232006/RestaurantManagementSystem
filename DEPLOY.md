# Chạy bằng Docker Compose

1. Cài Docker Engine và Docker Compose trên máy chủ.
2. Tạo file cấu hình môi trường:

   ```powershell
   Copy-Item .env.example .env
   ```

   Sửa `.env`: thay `POSTGRES_PASSWORD` và `REMEMBER_ME_KEY` bằng hai chuỗi ngẫu nhiên riêng biệt. Không đưa `.env` lên Git.

3. Build và chạy ứng dụng:

   ```powershell
   docker compose up -d --build
   docker compose ps
   docker compose logs -f app
   ```

Sau khi workflow CI/CD đã publish image lên GitHub Container Registry, máy chủ có thể cập nhật bằng:

```powershell
docker compose pull app
docker compose up -d
```

Nếu package GHCR đang để private, đăng nhập `ghcr.io` trên máy chủ trước khi pull; hoặc đổi visibility của package sang public.

   Ứng dụng được mở trên cổng `APP_PORT` (mặc định `8080`). Database chỉ truy cập được từ mạng nội bộ Docker và dữ liệu lưu trong volume `postgres_data`.

`restaurant_simulation.sql` chỉ được nạp khi volume PostgreSQL còn trống lần đầu. Nếu volume đã có database, Compose giữ nguyên dữ liệu hiện tại.

Khi deploy phiên bản có lưu doanh thu, Flyway tự tạo bảng giao dịch thanh toán trên PostgreSQL lúc ứng dụng khởi động. Với database đã có sẵn, Flyway tạo baseline ở phiên bản `0` rồi chạy migration mới; database Docker mới đã có bảng trong `restaurant_simulation.sql`.

Để đưa lên internet, trỏ DNS của tên miền về máy chủ và đặt ứng dụng sau reverse proxy có HTTPS. Nếu bật VNPay, đặt `VNPAY_TMN_CODE`, `VNPAY_HASH_SECRET` và `VNPAY_RETURN_URL` trong `.env`; khai báo endpoint `https://<tên-miền>/api/payments/vnpay/ipn` trong cấu hình IPN của merchant VNPay.

### VNPay Sandbox trên Render

Trong **Render Dashboard → Web Service → Environment**, thêm các biến:

```text
VNPAY_TMN_CODE=<mã TmnCode VNPay cấp>
VNPAY_HASH_SECRET=<Secret Key VNPay cấp>
VNPAY_PAYMENT_URL=https://sandbox.vnpayment.vn/paymentv2/vpcpay.html
VNPAY_RETURN_URL=https://<tên-web-service>.onrender.com/api/payments/vnpay/return
```

Không đưa `VNPAY_HASH_SECRET` vào Git. Return URL phải là URL công khai của web service và có đường dẫn `/api/payments/vnpay/return`.

Trong trang quản lý merchant VNPay Sandbox, khai báo IPN URL riêng:

```text
https://<tên-web-service>.onrender.com/api/payments/vnpay/ipn
```

VNPay dùng Return URL để đưa khách hàng về website; IPN URL là endpoint máy chủ gọi để xác nhận giao dịch. Cả hai URL đều phải trỏ tới web service đang chạy. Sau khi đổi Environment trên Render, deploy lại để ứng dụng nhận cấu hình mới.
