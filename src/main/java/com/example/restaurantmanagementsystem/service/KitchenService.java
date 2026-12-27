package com.example.restaurantmanagementsystem.service;

import com.example.restaurantmanagementsystem.dto.CustomerOrderItemRequest;
import com.example.restaurantmanagementsystem.entity.KitchenDashboardSnapshotEntity;
import com.example.restaurantmanagementsystem.model.ChefStat;
import com.example.restaurantmanagementsystem.model.CookingLog;
import com.example.restaurantmanagementsystem.model.Dish;
import com.example.restaurantmanagementsystem.repository.KitchenDashboardSnapshotRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

@Service
public class KitchenService {

    private static final Map<String, Long> MENU_PRICES_VND = Map.ofEntries(
        Map.entry("Phở Bò Tái Lăn", 55_000L),
        Map.entry("Bún Chả Hà Nội", 50_000L),
        Map.entry("Cơm Tấm Sườn Bì", 60_000L),
        Map.entry("Bánh Mì Thịt Nướng", 35_000L),
        Map.entry("Gỏi Cuốn Tôm Thịt", 40_000L),
        Map.entry("Bún Bò Huế", 60_000L),
        Map.entry("Mì Xào Hải Sản", 65_000L),
        Map.entry("Cơm Chiên Dương Châu", 50_000L),
        Map.entry("Cà Ri Gà Nước Cốt Dừa", 70_000L),
        Map.entry("Sườn Xào Chua Ngọt", 75_000L),
        Map.entry("Combo 2 người - Bún Chả & Gỏi Cuốn", 82_000L),
        Map.entry("Combo 3 người - Cơm Tấm, Bún Bò & Gỏi Cuốn", 145_000L),
        Map.entry("Bò Lúc Lắc", 95_000L),
        Map.entry("Gà Nướng Mật Ong", 110_000L),
        Map.entry("Hủ Tiếu Nam Vang", 60_000L),
        Map.entry("Bún Riêu Cua", 55_000L),
        Map.entry("Cá Kho Tộ", 85_000L),
        Map.entry("Trà Đào Cam Sả", 35_000L),
        Map.entry("Trà Tắc Mật Ong", 25_000L),
        Map.entry("Cà Phê Sữa Đá", 25_000L),
        Map.entry("Nước Ép Cam Tươi", 35_000L),
        Map.entry("Nước Ép Dưa Hấu", 30_000L),
        Map.entry("Nước Ép Ổi", 30_000L),
        Map.entry("Nước Chanh Dây", 30_000L),
        Map.entry("Soda Chanh", 30_000L),
        Map.entry("Coca-Cola", 20_000L),
        Map.entry("Nước Suối", 15_000L),
        Map.entry("Lẩu Thái Hải Sản", 289_000L),
        Map.entry("Lẩu Gà Lá É", 249_000L),
        Map.entry("Lẩu Bò Nhúng Dấm", 299_000L),
        Map.entry("Lẩu Riêu Cua Bắp Bò", 289_000L),
        Map.entry("Lẩu Nấm Thập Cẩm", 239_000L),
        Map.entry("Lẩu Cá Kèo Lá Giang", 269_000L),
        Map.entry("Lẩu Mắm Miền Tây", 299_000L),
        Map.entry("Lẩu Gà Ớt Hiểm", 269_000L),
        Map.entry("Lẩu Hải Sản Chua Cay", 319_000L),
        Map.entry("Lẩu Chay Rau Nấm", 229_000L),
        Map.entry("Rau Muống Xào Tỏi", 45_000L),
        Map.entry("Cải Thìa Xào Nấm", 55_000L),
        Map.entry("Bông Cải Xào Dầu Hào", 65_000L),
        Map.entry("Đậu Que Xào Tỏi", 50_000L),
        Map.entry("Rau Củ Xào Thập Cẩm", 55_000L)
    );
    private static final Map<String, Long> MENU_ALIASES_VND = Map.of(
        "Pho Bo", 55_000L,
        "Bun Cha", 50_000L
    );

    private static final List<String> MENU_NAMES = List.of(
        "Phở Bò Tái Lăn", "Bún Chả Hà Nội", "Cơm Tấm Sườn Bì", "Bánh Mì Thịt Nướng",
        "Gỏi Cuốn Tôm Thịt", "Bún Bò Huế", "Mì Xào Hải Sản", "Cơm Chiên Dương Châu",
        "Cà Ri Gà Nước Cốt Dừa", "Sườn Xào Chua Ngọt", "Bún Riêu Cua", "Mì Quảng Gà",
        "Chả Giò Hải Sản", "Canh Chua Cá", "Gà Nướng Mật Ong", "Bò Lúc Lắc",
        "Hủ Tiếu Nam Vang", "Cá Kho Tộ", "Rau Muống Xào Tỏi", "Chè Khúc Bạch"
    );

    private final CopyOnWriteArrayList<String> benchmarkHistory = new CopyOnWriteArrayList<>();
    private final Sleeper sleeper;
    private final DiningTableService tableService;
    private final KitchenDashboardSnapshotRepository snapshotRepository;
    private final ObjectMapper objectMapper;
    private volatile String lastPersistedSnapshot = "";
    private volatile List<Dish> dishes = new ArrayList<>();
    private volatile ConcurrentLinkedQueue<Dish> queue = new ConcurrentLinkedQueue<>();
    private volatile ChefStat.StatsStore statsStore = new ChefStat.StatsStore();
    private volatile boolean running;
    private volatile boolean finished;
    private volatile boolean comparing;
    private volatile int chefCount = 3;
    private volatile long startedAtNanos;
    private volatile long endedAtNanos;

    public KitchenService() { this(Thread::sleep, null); }

    public KitchenService(Sleeper sleeper) { this(sleeper, null); }

    @Autowired
    public KitchenService(DiningTableService tableService, KitchenDashboardSnapshotRepository snapshotRepository,
            ObjectMapper objectMapper) {
        this(Thread::sleep, tableService, snapshotRepository, objectMapper);
    }

    public KitchenService(Sleeper sleeper, DiningTableService tableService) {
        this(sleeper, tableService, null, new ObjectMapper());
    }

    public KitchenService(Sleeper sleeper, DiningTableService tableService,
            KitchenDashboardSnapshotRepository snapshotRepository, ObjectMapper objectMapper) {
        this.sleeper = Objects.requireNonNull(sleeper, "sleeper");
        this.tableService = tableService;
        this.snapshotRepository = snapshotRepository;
        this.objectMapper = Objects.requireNonNull(objectMapper, "objectMapper");
        statsStore.reset(chefNames(chefCount));
        restoreSnapshot();
    }

    public Long getMenuPriceVnd(String itemName) {
        if (itemName == null) return null;
        Long price = MENU_PRICES_VND.get(itemName.trim());
        return price == null ? MENU_ALIASES_VND.get(itemName.trim()) : price;
    }

    public List<Map<String, Object>> getMenuCatalog() {
        return MENU_PRICES_VND.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(entry -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("name", entry.getKey());
                    item.put("priceVnd", entry.getValue());
                    item.put("category", classifyMenuCategory(entry.getKey()));
                    return item;
                })
                .toList();
    }

    private String classifyMenuCategory(String name) {
        String lower = name.toLowerCase(java.util.Locale.ROOT);
        if (lower.startsWith("combo")) return "Combo";
        if (lower.startsWith("lẩu")) return "Lẩu";
        if (lower.contains("xào tỏi") || lower.contains("xào nấm") || lower.contains("xào dầu hào") || lower.contains("rau củ")) return "Rau xào";
        if (lower.startsWith("trà") || lower.startsWith("nước") || lower.startsWith("cà phê") || lower.startsWith("soda") || lower.startsWith("coca")) return "Nước uống";
        if (lower.startsWith("phở") || lower.startsWith("bún") || lower.startsWith("hủ tiếu") || lower.startsWith("mì ")) return "Phở · Bún · Mì";
        if (lower.startsWith("cơm")) return "Cơm";
        if (lower.startsWith("gỏi")) return "Khai vị";
        return "Món chính";
    }

    public synchronized Map<String, Object> generateMenu(int count) {
        if (running || comparing) {
            throw new IllegalStateException("Không thể tạo thực đơn khi phiên nấu đang chạy.");
        }
        if (dishes.stream().anyMatch(dish -> dish.getCustomerOrderId() != null && !dish.isCustomerOrderPaid())) {
            throw new IllegalStateException("Không thể thay thực đơn khi còn đơn hàng chưa thanh toán.");
        }
        if (count < 10 || count > 20) {
            throw new IllegalArgumentException("Số món phải nằm trong khoảng 10 đến 20.");
        }

        createMenu(count);
        finished = false;
        endedAtNanos = 0;
        queue.clear();
        statsStore.reset(chefNames(chefCount));
        benchmarkHistory.clear();
        persistSnapshot();
        return getStatus();
    }

    public synchronized int resetKitchen() {
        if (running || comparing) {
            throw new IllegalStateException("Không thể xóa trắng bếp khi phiên nấu đang chạy.");
        }

        int removedDishCount = dishes.size();
        dishes = new ArrayList<>();
        queue.clear();
        finished = false;
        startedAtNanos = 0;
        endedAtNanos = 0;
        statsStore.reset(chefNames(chefCount));
        benchmarkHistory.clear();
        persistSnapshot();
        return removedDishCount;
    }

    public synchronized Map<String, Object> addCustomerOrder(List<CustomerOrderItemRequest> items) {
        if (running || comparing) {
            throw new IllegalStateException("Bếp đang chạy. Vui lòng gửi đơn sau khi phiên hiện tại kết thúc.");
        }
        if (items == null || items.isEmpty()) {
            throw new IllegalArgumentException("Đơn hàng chưa có món.");
        }
        if (items.stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException("Thông tin món ăn không hợp lệ.");
        }
        boolean includesTableContext = items.stream()
                .anyMatch(item -> item.tableId() != null || item.tableSessionId() != null);
        if (includesTableContext && items.stream().anyMatch(item -> item.tableId() == null
                || item.tableSessionId() == null || item.tableSessionId().isBlank())) {
            throw new IllegalArgumentException("Mọi món trong một lượt phải thuộc cùng một bàn.");
        }
        if (includesTableContext && (items.stream().map(CustomerOrderItemRequest::tableId).distinct().count() != 1
                || items.stream().map(CustomerOrderItemRequest::tableSessionId).distinct().count() != 1)) {
            throw new IllegalArgumentException("Mỗi lượt gọi món chỉ được gắn với một bàn.");
        }
        Set<String> submittedOrderIds = new HashSet<>();
        for (CustomerOrderItemRequest item : items) {
            if (item.orderId() == null || item.orderId().isBlank() || !submittedOrderIds.add(item.orderId())
                    || dishes.stream().anyMatch(dish -> item.orderId().equals(dish.getCustomerOrderId()))) {
                throw new IllegalArgumentException("Mã đơn hàng không hợp lệ hoặc đã được sử dụng.");
            }
        }

        List<Dish> updatedDishes = new ArrayList<>(dishes);
        int nextId = updatedDishes.stream()
            .map(Dish::getId)
            .mapToInt(id -> {
                try {
                    return Integer.parseInt(id);
                } catch (NumberFormatException ignored) {
                    return 0;
                }
            })
            .max()
            .orElse(0) + 1;

        for (CustomerOrderItemRequest item : items) {
            if (item == null || item.orderId() == null || item.orderId().isBlank()
                    || item.name() == null || item.name().isBlank()) {
                throw new IllegalArgumentException("Tên món không hợp lệ.");
            }
            if ((item.tableId() == null) != (item.tableSessionId() == null)) {
                throw new IllegalArgumentException("Thông tin bàn đặt món không hợp lệ.");
            }
            if (item.tableId() != null && (tableService == null
                    || !tableService.isActiveSession(item.tableId(), item.tableSessionId()))) {
                throw new IllegalStateException("Bàn đã được khóa hoặc chuyển sang lượt sử dụng khác.");
            }
            Long priceVnd = MENU_PRICES_VND.get(item.name().trim());
            if (priceVnd == null) priceVnd = MENU_ALIASES_VND.get(item.name().trim());
            if (priceVnd == null) {
                throw new IllegalArgumentException("Món ăn không có trong thực đơn.");
            }
            if (item.quantity() < 1 || item.quantity() > 4) {
                throw new IllegalArgumentException("Số lượng mỗi món phải từ 1 đến 4.");
            }
            if (item.cookSeconds() < 1 || item.cookSeconds() > 5) {
                throw new IllegalArgumentException("Thời gian nấu phải từ 1 đến 5 giây.");
            }
            for (int unit = 0; unit < item.quantity(); unit++) {
                Dish orderedDish = new Dish(
                    String.valueOf(nextId++),
                    item.name().trim(),
                    item.cookSeconds(),
                    priceVnd,
                    item.tableId(),
                    item.tableSessionId()
                );
                orderedDish.setCustomerOrderId(item.orderId());
                updatedDishes.add(orderedDish);
            }
        }

        dishes = updatedDishes;
        finished = false;
        startedAtNanos = 0;
        endedAtNanos = 0;
        queue.clear();
        persistSnapshot();
        return getStatus();
    }

    public Map<String, Object> getCustomerOrderStatus(String orderId) {
        List<Dish> matching = dishes.stream()
            .filter(dish -> orderId.equals(dish.getCustomerOrderId()))
            .toList();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("orderId", orderId);
        result.put("found", !matching.isEmpty());
        if (matching.isEmpty()) return result;
        result.put("tableId", matching.get(0).getTableId());
        result.put("tableSessionId", matching.get(0).getTableSessionId());

        List<Dish> cooking = matching.stream()
            .filter(dish -> dish.getStatus() == Dish.Status.COOKING)
            .toList();
        boolean allDone = matching.stream().allMatch(dish -> dish.getStatus() == Dish.Status.DONE);
        int completedCount = (int) matching.stream()
            .filter(dish -> dish.getStatus() == Dish.Status.DONE)
            .count();
        int progressTotal = 0;
        int remainingSeconds = Integer.MAX_VALUE;
        for (Dish dish : matching) {
            if (dish.getStatus() == Dish.Status.DONE) {
                progressTotal += 100;
            } else if (dish.getStatus() == Dish.Status.COOKING) {
                long durationMillis = dish.getCookingTimeSeconds() * 1000L;
                long elapsedMillis = Math.max(0, System.currentTimeMillis() - dish.getCookingStartedAtMillis());
                progressTotal += (int) Math.min(100, Math.round(elapsedMillis * 100.0 / durationMillis));
                int remaining = (int) Math.max(0, Math.ceil((durationMillis - elapsedMillis) / 1000.0));
                remainingSeconds = Math.min(remainingSeconds, remaining);
            }
        }

        result.put("status", allDone ? "DONE" : cooking.isEmpty() ? "WAITING" : "COOKING");
        result.put("quantity", matching.size());
        result.put("completedQuantity", completedCount);
        result.put("progress", Math.round(progressTotal / (double) matching.size()));
        result.put("remainingSeconds", remainingSeconds == Integer.MAX_VALUE ? 0 : remainingSeconds);
        result.put("paymentStatus", matching.stream().allMatch(Dish::isCustomerOrderPaid) ? "PAID" : "UNPAID");
        result.put("amountVnd", matching.stream().mapToLong(Dish::getPriceVnd).sum());
        result.put("chefNames", cooking.stream()
            .map(Dish::getChefName)
            .filter(name -> name != null && !name.isBlank())
            .distinct()
            .toList());
        result.put("chefCount", chefCount);
        result.put("activeDishCount", (int) dishes.stream()
            .filter(dish -> dish.getStatus() == Dish.Status.COOKING)
            .count());
        return result;
    }

    public List<Map<String, Object>> getTableOrderSummaries(int tableId, String tableSessionId) {
        Map<String, List<Dish>> grouped = new LinkedHashMap<>();
        dishes.stream()
            .filter(dish -> Objects.equals(dish.getTableId(), tableId)
                && Objects.equals(dish.getTableSessionId(), tableSessionId)
                && dish.getCustomerOrderId() != null)
            .forEach(dish -> grouped.computeIfAbsent(dish.getCustomerOrderId(), ignored -> new ArrayList<>()).add(dish));

        return grouped.entrySet().stream().map(entry -> {
            Dish firstDish = entry.getValue().get(0);
            Map<String, Object> status = getCustomerOrderStatus(entry.getKey());
            String serverStatus = String.valueOf(status.get("status"));
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", entry.getKey());
            item.put("name", firstDish.getName());
            item.put("qty", entry.getValue().size());
            item.put("price", firstDish.getPriceVnd());
            item.put("status", "DONE".equals(serverStatus)
                    ? "completed" : "COOKING".equals(serverStatus) ? "cooking" : "preparing");
            item.put("progress", status.get("progress"));
            item.put("remaining", status.get("remainingSeconds"));
            item.put("chefNames", status.get("chefNames"));
            item.put("paymentStatus", status.get("paymentStatus"));
            return item;
        }).toList();
    }

    public synchronized boolean hasUnpaidOrdersForTableSession(int tableId, String tableSessionId) {
        return dishes.stream()
            .anyMatch(dish -> Objects.equals(dish.getTableId(), tableId)
                && Objects.equals(dish.getTableSessionId(), tableSessionId)
                && dish.getCustomerOrderId() != null
                && !dish.isCustomerOrderPaid());
    }

    public synchronized void clearTableSessionOrders(int tableId, String tableSessionId) {
        dishes = dishes.stream()
            .filter(dish -> !Objects.equals(dish.getTableId(), tableId)
                || !Objects.equals(dish.getTableSessionId(), tableSessionId))
            .toList();
        queue.removeIf(dish -> Objects.equals(dish.getTableId(), tableId)
            && Objects.equals(dish.getTableSessionId(), tableSessionId));
    }

    public synchronized boolean releasePaidTableSession(int tableId, String tableSessionId) {
        if (!tableService.isActiveSession(tableId, tableSessionId)
                || hasUnpaidOrdersForTableSession(tableId, tableSessionId)) {
            return false;
        }
        if (!tableService.releasePaidSession(tableId, tableSessionId)) return false;
        clearTableSessionOrders(tableId, tableSessionId);
        return true;
    }

    public synchronized void approveTableUnlock(int tableId, String tableSessionId, Runnable releaseTable) {
        if (hasUnpaidOrdersForTableSession(tableId, tableSessionId)) {
            throw new IllegalStateException("Bàn còn hóa đơn chưa thanh toán. Cần thanh toán trước khi mở bàn.");
        }
        releaseTable.run();
        clearTableSessionOrders(tableId, tableSessionId);
    }

    public Map<String, Object> getPublicKitchenSummary() {
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("isRunning", running);
        summary.put("chefCount", chefCount);
        summary.put("activeDishCount", (int) dishes.stream()
            .filter(dish -> dish.getStatus() == Dish.Status.COOKING)
            .count());
        return summary;
    }

    public synchronized CustomerPaymentQuote prepareCustomerPayment(List<String> requestedOrderIds) {
        return prepareCustomerPayment(requestedOrderIds, null, null);
    }

    public synchronized CustomerPaymentQuote prepareCustomerPayment(
            List<String> requestedOrderIds,
            Integer tableId,
            String tableSessionId
    ) {
        if (requestedOrderIds == null || requestedOrderIds.isEmpty()) {
            throw new IllegalArgumentException("Hóa đơn chưa có đơn hàng.");
        }
        if ((tableId == null) != (tableSessionId == null)) {
            throw new IllegalArgumentException("Thông tin bàn thanh toán không hợp lệ.");
        }
        if (tableId != null && !tableService.isActiveSession(tableId, tableSessionId)) {
            throw new IllegalStateException("Bàn đã được khóa hoặc chuyển sang lượt sử dụng khác.");
        }
        if (requestedOrderIds.stream().anyMatch(id -> id == null || id.isBlank())
                || new HashSet<>(requestedOrderIds).size() != requestedOrderIds.size()) {
            throw new IllegalArgumentException("Danh sách đơn hàng thanh toán không hợp lệ.");
        }

        if (tableId != null) {
            List<Dish> unpaidTableDishes = dishes.stream()
                    .filter(dish -> Objects.equals(dish.getTableId(), tableId)
                            && Objects.equals(dish.getTableSessionId(), tableSessionId)
                            && dish.getCustomerOrderId() != null
                            && !dish.isCustomerOrderPaid())
                    .toList();
            if (unpaidTableDishes.stream().anyMatch(dish -> dish.getStatus() != Dish.Status.DONE)) {
                throw new IllegalStateException("Chỉ có thể thanh toán sau khi tất cả món trong hóa đơn đã hoàn thành.");
            }
            Set<String> unpaidOrderIds = unpaidTableDishes.stream()
                    .map(Dish::getCustomerOrderId)
                    .collect(java.util.stream.Collectors.toSet());
            if (!unpaidOrderIds.equals(new HashSet<>(requestedOrderIds))) {
                throw new IllegalStateException("Thanh toán cần bao gồm toàn bộ đơn chưa thanh toán của bàn.");
            }
        }

        long amountVnd = 0;
        for (String orderId : requestedOrderIds) {
            List<Dish> matching = dishes.stream()
                .filter(dish -> orderId.equals(dish.getCustomerOrderId()))
                .toList();
            if (matching.isEmpty()) {
                throw new IllegalArgumentException("Không tìm thấy đơn hàng " + orderId + ".");
            }
            if (tableId != null && matching.stream().anyMatch(dish -> !Objects.equals(dish.getTableId(), tableId)
                    || !Objects.equals(dish.getTableSessionId(), tableSessionId))) {
                throw new IllegalArgumentException("Hóa đơn chỉ được thanh toán các món thuộc cùng một bàn.");
            }
            if (matching.stream().anyMatch(dish -> dish.getStatus() != Dish.Status.DONE)) {
                throw new IllegalStateException("Chỉ có thể thanh toán sau khi tất cả món đã hoàn thành.");
            }
            if (matching.stream().anyMatch(Dish::isCustomerOrderPaid)) {
                throw new IllegalStateException("Đơn hàng đã được thanh toán.");
            }
            amountVnd = Math.addExact(amountVnd, matching.stream().mapToLong(Dish::getPriceVnd).sum());
        }
        return new CustomerPaymentQuote(amountVnd, List.copyOf(requestedOrderIds));
    }

    public synchronized void markCustomerOrdersPaid(List<String> orderIds) {
        List<Dish> ordersToMarkPaid = new ArrayList<>();
        for (String orderId : orderIds) {
            List<Dish> matching = dishes.stream()
                .filter(dish -> orderId.equals(dish.getCustomerOrderId()))
                .toList();
            if (matching.isEmpty() || matching.stream().anyMatch(dish -> dish.getStatus() != Dish.Status.DONE)) {
                throw new IllegalStateException("Không thể xác nhận thanh toán cho đơn hàng chưa hoàn thành.");
            }
            ordersToMarkPaid.addAll(matching);
        }
        ordersToMarkPaid.forEach(dish -> dish.setCustomerOrderPaid(true));
    }

    public synchronized boolean markCustomerOrdersPaidAndReleaseTable(
            List<String> orderIds,
            int tableId,
            String tableSessionId
    ) {
        markCustomerOrdersPaid(orderIds);
        return releasePaidTableSession(tableId, tableSessionId);
    }

    public synchronized boolean cancelCustomerOrder(String orderId) {
        return cancelCustomerOrder(orderId, null, null);
    }

    public synchronized boolean cancelCustomerOrder(String orderId, Integer tableId, String tableSessionId) {
        if (running || comparing) return false;
        if (tableId != null && !tableService.isActiveSession(tableId, tableSessionId)) return false;
        List<Dish> matching = dishes.stream()
            .filter(dish -> orderId.equals(dish.getCustomerOrderId()))
            .toList();
        if (tableId != null && matching.stream().anyMatch(dish -> !Objects.equals(dish.getTableId(), tableId)
                || !Objects.equals(dish.getTableSessionId(), tableSessionId))) return false;
        if (matching.isEmpty() || matching.stream().anyMatch(dish -> dish.getStatus() != Dish.Status.WAITING)) {
            return false;
        }
        dishes = dishes.stream()
            .filter(dish -> !orderId.equals(dish.getCustomerOrderId()))
            .toList();
        return true;
    }

    public synchronized boolean startSimulation(int requestedChefCount) {
        if (requestedChefCount < 1 || requestedChefCount > 30) {
            throw new IllegalArgumentException("Số đầu bếp phải nằm trong khoảng 1 đến 30.");
        }
        if (running || comparing) {
            return false;
        }

        if (dishes.stream().anyMatch(dish -> dish.getTableId() != null
                && dish.getStatus() == Dish.Status.WAITING)) {
            throw new IllegalStateException("Đơn của bàn phải được bắt đầu từ hóa đơn riêng của bàn.");
        }

        chefCount = requestedChefCount;
        for (Dish dish : dishes) {
            if (dish.getCustomerOrderId() == null) {
                dish.setStatus(Dish.Status.WAITING);
                dish.setChefName(null);
                dish.setCookingStartedAtMillis(0);
            }
        }
        return startCooking(dishes.stream()
                .filter(dish -> dish.getStatus() == Dish.Status.WAITING)
                .toList(), chefCount);
    }

    public synchronized boolean startTableInvoice(
            Integer tableId,
            String tableSessionId,
            int requestedChefCount
    ) {
        if (requestedChefCount < 1 || requestedChefCount > 30) {
            throw new IllegalArgumentException("Số đầu bếp phải nằm trong khoảng 1 đến 30.");
        }
        if ((tableId == null) != (tableSessionId == null)
                || tableSessionId != null && tableSessionId.isBlank()) {
            throw new IllegalArgumentException("Thông tin hóa đơn của bàn không hợp lệ.");
        }
        if (running || comparing) {
            return false;
        }
        if (tableId != null && !tableService.isActiveSession(tableId, tableSessionId)) {
            throw new IllegalStateException("Bàn đã được khóa hoặc chuyển sang lượt sử dụng khác.");
        }

        Dish firstWaitingDish = dishes.stream()
                .filter(dish -> dish.getStatus() == Dish.Status.WAITING)
                .findFirst()
                .orElse(null);
        if (firstWaitingDish == null) return false;
        if (!Objects.equals(firstWaitingDish.getTableId(), tableId)
                || !Objects.equals(firstWaitingDish.getTableSessionId(), tableSessionId)) {
            String earlierInvoice = firstWaitingDish.getTableId() == null
                    ? "đơn không gắn bàn"
                    : "hóa đơn Bàn " + firstWaitingDish.getTableId();
            throw new IllegalStateException("Vui lòng bắt đầu " + earlierInvoice + " trước.");
        }

        List<Dish> invoiceDishes = dishes.stream()
                .filter(dish -> dish.getStatus() == Dish.Status.WAITING
                        && Objects.equals(dish.getTableId(), tableId)
                        && Objects.equals(dish.getTableSessionId(), tableSessionId))
                .toList();
        if (invoiceDishes.isEmpty()) return false;
        return startCooking(invoiceDishes, requestedChefCount);
    }

    private boolean startCooking(List<Dish> dishesToCook, int requestedChefCount) {
        if (dishesToCook.isEmpty()) return false;
        chefCount = requestedChefCount;
        List<String> names = chefNames(chefCount);
        ChefStat.StatsStore runStats = new ChefStat.StatsStore();
        runStats.reset(names);
        statsStore = runStats;
        queue = new ConcurrentLinkedQueue<>(dishesToCook);
        finished = false;
        running = true;
        startedAtNanos = System.nanoTime();
        endedAtNanos = 0;

        AtomicInteger workersLeft = new AtomicInteger(chefCount);
        ExecutorService workers = Executors.newFixedThreadPool(chefCount);
        for (String chefName : names) {
            workers.submit(() -> cookLoop(chefName, runStats, workersLeft, workers));
        }
        persistSnapshot();
        return true;
    }

    public Map<String, Object> getStatus() {
        List<Dish> dishSnapshot = new ArrayList<>(dishes);
        List<Map<String, Object>> dishData = dishSnapshot.stream()
            .map(this::dishToMap)
            .toList();

        List<Map<String, Object>> chefData = statsStore.getChefStatsSnapshot().stream()
            .map(this::chefToMap)
            .toList();

        List<Map<String, Object>> logData = statsStore.getLogsSnapshot().stream()
            .map(this::logToMap)
            .toList();

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("isRunning", running);
        result.put("isComparing", comparing);
        result.put("isFinished", finished);
        result.put("state", running ? "RUNNING" : finished ? "COMPLETED" : "PREPARING");
        result.put("chefCount", chefCount);
        result.put("elapsedSeconds", elapsedSeconds());
        result.put("dishes", dishData);
        result.put("chefStats", chefData);
        result.put("logs", logData);
        result.put("benchmarkHistory", new ArrayList<>(benchmarkHistory));
        persistSnapshot(result);
        return result;
    }

    public synchronized List<String> compareChefCounts() {
        if (running || comparing) {
            throw new IllegalStateException("Không thể so sánh khi phiên nấu đang chạy.");
        }
        comparing = true;
        try {
            List<Dish> menuSnapshot = new ArrayList<>(dishes);
            List<String> results = new ArrayList<>();
            for (int cooks : List.of(1, 3, 5)) {
                double[] workload = new double[cooks];
                for (Dish dish : menuSnapshot) {
                    int leastBusy = 0;
                    for (int i = 1; i < workload.length; i++) {
                        if (workload[i] < workload[leastBusy]) leastBusy = i;
                    }
                    workload[leastBusy] += dish.getCookingTimeSeconds();
                }
                double totalSeconds = 0;
                for (double seconds : workload) totalSeconds = Math.max(totalSeconds, seconds);
                results.add(String.format(
                    java.util.Locale.ROOT,
                    "Chế độ %d đầu bếp hoàn thành trong %.1f giây",
                    cooks,
                    totalSeconds
                ));
            }
            benchmarkHistory.clear();
            benchmarkHistory.addAll(results);
            persistSnapshot();
            return new ArrayList<>(benchmarkHistory);
        } finally {
            comparing = false;
        }
    }

    private void cookLoop(
            String chefName,
            ChefStat.StatsStore runStats,
            AtomicInteger workersLeft,
            ExecutorService workers
    ) {
        boolean completedNormally = true;
        try {
            Dish dish;
            while ((dish = queue.poll()) != null) {
                dish.setChefName(chefName);
                dish.setStatus(Dish.Status.COOKING);
                dish.setCookingStartedAtMillis(System.currentTimeMillis());
                runStats.updateCurrentDish(
                    chefName,
                    dish.getName() + " (" + dish.getCookingTimeSeconds() + "s)"
                );

                LocalTime start = LocalTime.now();
                sleeper.sleep(dish.getCookingTimeSeconds() * 1000L);
                LocalTime end = LocalTime.now();

                dish.setStatus(Dish.Status.DONE);
                runStats.recordCompletedDish(chefName, dish, start, end);
                persistSnapshot();
            }
        } catch (InterruptedException exception) {
            completedNormally = false;
            Thread.currentThread().interrupt();
        } finally {
            if (completedNormally && queue.isEmpty()) {
                runStats.markChefFinished(chefName);
            }
            if (workersLeft.decrementAndGet() == 0) {
                synchronized (this) {
                    finished = dishes.stream().allMatch(d -> d.getStatus() == Dish.Status.DONE);
                    endedAtNanos = System.nanoTime();
                    running = false;
                }
                workers.shutdown();
            }
        }
    }

    private synchronized void createMenu(int count) {
        List<String> names = new ArrayList<>(MENU_NAMES);
        Collections.shuffle(names);
        List<Dish> created = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            created.add(new Dish(
                String.valueOf(i + 1),
                names.get(i),
                Dish.randomCookingTimeSeconds()
            ));
        }
        dishes = created;
    }

    private List<String> chefNames(int count) {
        List<String> names = new ArrayList<>(count);
        for (int i = 1; i <= count; i++) names.add("Đầu bếp " + i);
        return names;
    }

    private Map<String, Object> dishToMap(Dish dish) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", dish.getId());
        item.put("name", dish.getName());
        item.put("cookTimeSeconds", dish.getCookingTimeSeconds());
        item.put("status", dish.getStatus().name());
        item.put("chefName", dish.getChefName());
        item.put("customerOrderId", dish.getCustomerOrderId());
        item.put("tableId", dish.getTableId());
        item.put("tableSessionId", dish.getTableSessionId());
        item.put("priceVnd", dish.getPriceVnd());
        item.put("customerOrderPaid", dish.isCustomerOrderPaid());
        item.put("cookingStartedAtMillis", dish.getCookingStartedAtMillis());
        return item;
    }

    private Map<String, Object> chefToMap(ChefStat stat) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("chefName", stat.getChefName());
        item.put("currentDish", stat.getCurrentDish());
        item.put("dishesCooked", stat.getCookedCount());
        item.put("totalCookTimeSeconds", stat.getTotalCookingSeconds());
        return item;
    }

    private Map<String, Object> logToMap(CookingLog log) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("chefName", log.getChefName());
        item.put("dishId", log.getDishId());
        item.put("dishName", log.getDishName());
        item.put("startTime", log.getStartTime());
        item.put("endTime", log.getEndTime());
        item.put("durationSeconds", log.getDurationSeconds());
        item.put("status", "DONE");
        return item;
    }

    private void restoreSnapshot() {
        if (snapshotRepository == null) return;
        snapshotRepository.findById(1).ifPresent(saved -> {
            try {
                JsonNode root = objectMapper.readTree(saved.getSnapshotJson());
                chefCount = Math.max(1, root.path("chefCount").asInt(3));
                List<Dish> restoredDishes = new ArrayList<>();
                for (JsonNode item : root.path("dishes")) {
                    Dish dish = new Dish(item.path("id").asText(), item.path("name").asText(),
                            item.path("cookTimeSeconds").asInt(1), item.path("priceVnd").asLong(0),
                            item.path("tableId").isNull() ? null : item.path("tableId").asInt(),
                            item.path("tableSessionId").isNull() ? null : item.path("tableSessionId").asText());
                    String savedStatus = item.path("status").asText("WAITING");
                    dish.setStatus("DONE".equals(savedStatus) ? Dish.Status.DONE : Dish.Status.WAITING);
                    dish.setChefName("DONE".equals(savedStatus) ? item.path("chefName").asText(null) : null);
                    dish.setCustomerOrderId(item.path("customerOrderId").asText(null));
                    dish.setCustomerOrderPaid(item.path("customerOrderPaid").asBoolean(false));
                    restoredDishes.add(dish);
                }
                dishes = restoredDishes;
                queue = new ConcurrentLinkedQueue<>(restoredDishes.stream()
                        .filter(dish -> dish.getStatus() == Dish.Status.WAITING).toList());

                List<ChefStat> restoredStats = new ArrayList<>();
                for (JsonNode item : root.path("chefStats")) {
                    restoredStats.add(new ChefStat(item.path("chefName").asText(),
                            "Đang chờ", item.path("dishesCooked").asInt(), item.path("totalCookTimeSeconds").asLong()));
                }
                if (restoredStats.isEmpty()) restoredStats = chefNames(chefCount).stream()
                        .map(name -> new ChefStat(name, "Đang chờ", 0, 0)).toList();
                List<CookingLog> restoredLogs = new ArrayList<>();
                for (JsonNode item : root.path("logs")) {
                    restoredLogs.add(new CookingLog(item.path("chefName").asText(), item.path("dishId").asText(),
                            item.path("dishName").asText(),
                            LocalTime.parse(item.path("startTime").asText(), CookingLog.TIME_FORMATTER),
                            LocalTime.parse(item.path("endTime").asText(), CookingLog.TIME_FORMATTER),
                            item.path("durationSeconds").asLong()));
                }
                statsStore.restore(restoredStats, restoredLogs);
                benchmarkHistory.clear();
                root.path("benchmarkHistory").forEach(item -> benchmarkHistory.add(item.asText()));
                finished = root.path("isFinished").asBoolean(false) && queue.isEmpty();
                running = false;
                long elapsed = (long) Math.max(0, root.path("elapsedSeconds").asDouble(0));
                endedAtNanos = finished ? System.nanoTime() - (long) (elapsed * 1_000_000_000L) : 0;
                startedAtNanos = finished || elapsed == 0 ? 0
                        : System.nanoTime() - (long) (elapsed * 1_000_000_000L);
                lastPersistedSnapshot = saved.getSnapshotJson();
            } catch (Exception exception) {
                throw new IllegalStateException("Không thể khôi phục dữ liệu bếp đã lưu.", exception);
            }
        });
    }

    private synchronized void persistSnapshot() {
        if (snapshotRepository != null) persistSnapshot(getStatusWithoutPersistence());
    }

    private synchronized void persistSnapshot(Map<String, Object> snapshot) {
        if (snapshotRepository == null) return;
        try {
            String json = objectMapper.writeValueAsString(snapshot);
            if (!json.equals(lastPersistedSnapshot)) {
                snapshotRepository.save(new KitchenDashboardSnapshotEntity(1, json));
                lastPersistedSnapshot = json;
            }
        } catch (Exception exception) {
            throw new IllegalStateException("Không thể lưu dữ liệu bếp.", exception);
        }
    }

    private Map<String, Object> getStatusWithoutPersistence() {
        List<Map<String, Object>> dishData = dishes.stream().map(this::dishToMap).toList();
        List<Map<String, Object>> chefData = statsStore.getChefStatsSnapshot().stream().map(this::chefToMap).toList();
        List<Map<String, Object>> logData = statsStore.getLogsSnapshot().stream().map(this::logToMap).toList();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("isRunning", running);
        result.put("isComparing", comparing);
        result.put("isFinished", finished);
        result.put("state", running ? "RUNNING" : finished ? "COMPLETED" : "PREPARING");
        result.put("chefCount", chefCount);
        result.put("elapsedSeconds", elapsedSeconds());
        result.put("dishes", dishData);
        result.put("chefStats", chefData);
        result.put("logs", logData);
        result.put("benchmarkHistory", new ArrayList<>(benchmarkHistory));
        return result;
    }

    private double elapsedSeconds() {
        if (startedAtNanos == 0) return 0.0;
        long end = running ? System.nanoTime() : endedAtNanos;
        if (end == 0) return 0.0;
        return Math.round((end - startedAtNanos) / 100_000_000.0) / 10.0;
    }

    public record CustomerPaymentQuote(long amountVnd, List<String> orderIds) {
    }

    @FunctionalInterface
    public interface Sleeper {
        void sleep(long milliseconds) throws InterruptedException;
    }
}
