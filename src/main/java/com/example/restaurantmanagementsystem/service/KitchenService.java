package com.example.restaurantmanagementsystem.service;

import com.example.restaurantmanagementsystem.dto.CustomerOrderItemRequest;
import com.example.restaurantmanagementsystem.model.ChefStat;
import com.example.restaurantmanagementsystem.model.CookingLog;
import com.example.restaurantmanagementsystem.model.Dish;
import org.springframework.stereotype.Service;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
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
        Map.entry("Sườn Xào Chua Ngọt", 75_000L)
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
    private volatile List<Dish> dishes = new ArrayList<>();
    private volatile ConcurrentLinkedQueue<Dish> queue = new ConcurrentLinkedQueue<>();
    private volatile ChefStat.StatsStore statsStore = new ChefStat.StatsStore();
    private volatile boolean running;
    private volatile boolean finished;
    private volatile boolean comparing;
    private volatile int chefCount = 3;
    private volatile long startedAtNanos;
    private volatile long endedAtNanos;

    public KitchenService() {
        this(Thread::sleep);
    }

    public KitchenService(Sleeper sleeper) {
        this.sleeper = Objects.requireNonNull(sleeper, "sleeper");
        statsStore.reset(chefNames(chefCount));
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
        return removedDishCount;
    }

    public synchronized Map<String, Object> addCustomerOrder(List<CustomerOrderItemRequest> items) {
        if (running || comparing) {
            throw new IllegalStateException("Bếp đang chạy. Vui lòng gửi đơn sau khi phiên hiện tại kết thúc.");
        }
        if (items == null || items.isEmpty()) {
            throw new IllegalArgumentException("Đơn hàng chưa có món.");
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
                    priceVnd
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
        if (requestedOrderIds == null || requestedOrderIds.isEmpty()) {
            throw new IllegalArgumentException("Hóa đơn chưa có đơn hàng.");
        }
        if (requestedOrderIds.stream().anyMatch(id -> id == null || id.isBlank())
                || new HashSet<>(requestedOrderIds).size() != requestedOrderIds.size()) {
            throw new IllegalArgumentException("Danh sách đơn hàng thanh toán không hợp lệ.");
        }

        long amountVnd = 0;
        for (String orderId : requestedOrderIds) {
            List<Dish> matching = dishes.stream()
                .filter(dish -> orderId.equals(dish.getCustomerOrderId()))
                .toList();
            if (matching.isEmpty()) {
                throw new IllegalArgumentException("Không tìm thấy đơn hàng " + orderId + ".");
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

    public synchronized boolean cancelCustomerOrder(String orderId) {
        if (running || comparing) return false;
        List<Dish> matching = dishes.stream()
            .filter(dish -> orderId.equals(dish.getCustomerOrderId()))
            .toList();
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

        chefCount = requestedChefCount;
        for (Dish dish : dishes) {
            if (dish.getCustomerOrderId() == null) {
                dish.setStatus(Dish.Status.WAITING);
                dish.setChefName(null);
                dish.setCookingStartedAtMillis(0);
            }
        }
        List<String> names = chefNames(chefCount);
        ChefStat.StatsStore runStats = new ChefStat.StatsStore();
        runStats.reset(names);
        statsStore = runStats;
        queue = new ConcurrentLinkedQueue<>(dishes.stream()
            .filter(dish -> dish.getStatus() == Dish.Status.WAITING)
            .toList());
        finished = false;
        running = true;
        startedAtNanos = System.nanoTime();
        endedAtNanos = 0;

        AtomicInteger workersLeft = new AtomicInteger(chefCount);
        ExecutorService workers = Executors.newFixedThreadPool(chefCount);
        for (String chefName : names) {
            workers.submit(() -> cookLoop(chefName, runStats, workersLeft, workers));
        }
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
