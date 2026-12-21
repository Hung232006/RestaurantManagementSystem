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

Để đưa lên internet, trỏ DNS của tên miền về máy chủ và đặt ứng dụng sau reverse proxy có HTTPS. Nếu bật VNPay, đặt `VNPAY_TMN_CODE`, `VNPAY_HASH_SECRET` và `VNPAY_RETURN_URL` trong `.env`; khai báo endpoint `https://<tên-miền>/api/payments/vnpay/ipn` trong cấu hình IPN của merchant VNPay.
