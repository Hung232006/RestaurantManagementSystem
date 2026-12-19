package com.example.restaurantmanagementsystem.service;

import com.example.restaurantmanagementsystem.dto.CustomerOrderItemRequest;
import com.example.restaurantmanagementsystem.model.ChefStat;
import com.example.restaurantmanagementsystem.model.CookingLog;
import com.example.restaurantmanagementsystem.model.Dish;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

@Service
public class KitchenService {

    private static final Logger log = LoggerFactory.getLogger(KitchenService.class);
    private static final String CHEF_FINISHED = "Đã hoàn thành";
    private static final String CHEF_STOPPED = "Đã dừng";

    @FunctionalInterface
    interface Sleeper {
        void sleep(long millis) throws InterruptedException;
    }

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
        this(millis -> Thread.sleep(millis));
    }

    KitchenService(Sleeper sleeper) {
        this.sleeper = sleeper;
        createMenu(15);
        statsStore.reset(chefNames(chefCount));
    }

    public synchronized Map<String, Object> generateMenu(int count) {
        if (running) {
            throw new IllegalStateException("Không thể tạo thực đơn khi phiên nấu đang chạy.");
        }
        if (comparing) {
            throw new IllegalStateException("Không thể tạo thực đơn khi đang so sánh hiệu năng.");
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

    public synchronized Map<String, Object> addCustomerOrder(List<CustomerOrderItemRequest> items) {
        if (running) {
            throw new IllegalStateException("Bếp đang chạy. Vui lòng gửi đơn sau khi phiên hiện tại kết thúc.");
        }
        if (comparing) {
            throw new IllegalStateException("Đang so sánh hiệu năng. Vui lòng gửi đơn sau.");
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
                    item.cookSeconds()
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
        if (requestedChefCount < 1) {
            throw new IllegalArgumentException("Số đầu bếp phải lớn hơn hoặc bằng 1.");
        }
        if (running) {
            return false;
        }
        if (comparing) {
            throw new IllegalStateException("Đang so sánh hiệu năng, vui lòng chờ hoàn tất.");
        }
        if (dishes.isEmpty()) {
            createMenu(15);
        }
        prepareReplayIfNeeded();

        chefCount = requestedChefCount;
        List<String> names = chefNames(chefCount);
        ChefStat.StatsStore runStats = new ChefStat.StatsStore();
        runStats.reset(names);
        statsStore = runStats;
        ConcurrentLinkedQueue<Dish> runQueue = new ConcurrentLinkedQueue<>(dishes.stream()
            .filter(dish -> dish.getStatus() == Dish.Status.WAITING)
            .toList());
        queue = runQueue;
        finished = false;
        running = true;
        startedAtNanos = System.nanoTime();
        endedAtNanos = 0;

        ExecutorService workers = Executors.newFixedThreadPool(chefCount);
        for (String chefName : names) {
            workers.submit(() -> cookLoop(chefName, runQueue, runStats));
        }
        workers.shutdown();

        Thread coordinator = new Thread(() -> finishWhenWorkersDone(workers), "kitchen-coordinator");
        coordinator.setDaemon(true);
        coordinator.start();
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
        result.put("isFinished", finished);
        result.put("isComparing", comparing);
        result.put("state", running ? "RUNNING" : finished ? "COMPLETED" : "PREPARING");
        result.put("chefCount", chefCount);
        result.put("elapsedSeconds", elapsedSeconds());
        result.put("dishes", dishData);
        result.put("chefStats", chefData);
        result.put("logs", logData);
        result.put("benchmarkHistory", new ArrayList<>(benchmarkHistory));
        return result;
    }

    public List<String> compareChefCounts() {
        List<Dish> menuSnapshot;
        // Chỉ giữ khóa trong lúc kiểm tra trạng thái và chụp dữ liệu.
        // Không giữ khóa trong suốt quá trình mô phỏng để API trạng thái vẫn phản hồi.
        synchronized (this) {
            if (running) {
                throw new IllegalStateException("Không thể so sánh khi phiên nấu đang chạy.");
            }
            if (comparing) {
                throw new IllegalStateException("Đang chạy so sánh hiệu năng, vui lòng chờ hoàn tất.");
            }
            if (dishes.isEmpty()) {
                createMenu(15);
            }
            menuSnapshot = dishes.stream()
                .map(Dish::copyForNewRun)
                .toList();
            comparing = true;
        }
        try {
            List<String> results = new ArrayList<>();
            for (int cooks : List.of(1, 3, 5)) {
                double elapsed = runComparisonConfig(menuSnapshot, cooks);
                results.add(String.format(
                    java.util.Locale.ROOT,
                    "Chế độ %d đầu bếp hoàn thành trong %.1f giây",
                    cooks,
                    elapsed
                ));
            }
            synchronized (this) {
                benchmarkHistory.clear();
                benchmarkHistory.addAll(results);
            }
            return results;
        } finally {
            synchronized (this) {
                comparing = false;
            }
        }
    }

    /**
     * Chạy thật một cấu hình N đầu bếp trên bản sao của menu hiện tại.
     * Dùng queue và StatsStore cục bộ để không làm thay đổi phiên đang hiển thị.
     */
    private double runComparisonConfig(List<Dish> menuSnapshot, int cooks) {
        List<String> names = chefNames(cooks);
        ChefStat.StatsStore localStats = new ChefStat.StatsStore();
        localStats.reset(names);
        ConcurrentLinkedQueue<Dish> localQueue = new ConcurrentLinkedQueue<>(menuSnapshot.stream()
            .map(Dish::copyForNewRun)
            .toList());

        ExecutorService pool = Executors.newFixedThreadPool(cooks);
        long startNanos = System.nanoTime();
        for (String chefName : names) {
            pool.submit(() -> cookLoop(chefName, localQueue, localStats));
        }
        pool.shutdown();

        try {
            while (!pool.awaitTermination(1, TimeUnit.DAYS)) {
                // Chờ đến khi toàn bộ đầu bếp của cấu hình hiện tại kết thúc.
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            pool.shutdownNow();
        }

        long endNanos = System.nanoTime();
        return Math.round((endNanos - startNanos) / 100_000_000.0) / 10.0;
    }

    private void prepareReplayIfNeeded() {
        boolean hasWaitingDish = dishes.stream()
            .anyMatch(dish -> dish.getStatus() == Dish.Status.WAITING);
        if (hasWaitingDish) {
            return;
        }

        List<Dish> replayed = new ArrayList<>(dishes.size());
        for (Dish dish : dishes) {
            if (dish.getStatus() == Dish.Status.DONE && dish.getCustomerOrderId() == null) {
                replayed.add(dish.copyForNewRun());
            } else {
                replayed.add(dish);
            }
        }
        dishes = replayed;
    }

    private void finishWhenWorkersDone(ExecutorService workers) {
        try {
            while (!workers.awaitTermination(1, TimeUnit.DAYS)) {
                // Tiếp tục chờ cho đến khi tất cả worker kết thúc.
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            workers.shutdownNow();
        } finally {
            synchronized (this) {
                running = false;
                finished = dishes.stream().allMatch(dish -> dish.getStatus() == Dish.Status.DONE);
                endedAtNanos = System.nanoTime();
            }
            log.info("Phiên mô phỏng kết thúc.");
        }
    }

    private void cookLoop(
            String chefName,
            ConcurrentLinkedQueue<Dish> workQueue,
            ChefStat.StatsStore runStats
    ) {
        Dish currentDish = null;
        try {
            while ((currentDish = workQueue.poll()) != null) {
                dishStart(chefName, currentDish, runStats);

                LocalTime start = LocalTime.now();
                log.info(
                    "{} bắt đầu nấu món {} ({} giây).",
                    chefName,
                    currentDish.getName(),
                    currentDish.getCookingTimeSeconds()
                );
                sleeper.sleep(currentDish.getCookingTimeSeconds() * 1000L);
                LocalTime end = LocalTime.now();

                currentDish.setStatus(Dish.Status.DONE);
                runStats.recordCompletedDish(chefName, currentDish, start, end);
                log.info(
                    "{} hoàn thành món {} sau {} giây.",
                    chefName,
                    currentDish.getName(),
                    currentDish.getCookingTimeSeconds()
                );
            }
            runStats.updateCurrentDish(chefName, CHEF_FINISHED);
            log.info("{} kết thúc công việc vì hàng đợi đã hết món.", chefName);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            if (currentDish != null && currentDish.getStatus() == Dish.Status.COOKING) {
                currentDish.setStatus(Dish.Status.WAITING);
                currentDish.setChefName(null);
                currentDish.setCookingStartedAtMillis(0);
                workQueue.offer(currentDish);
            }
            runStats.updateCurrentDish(chefName, CHEF_STOPPED);
            log.warn("{} bị dừng khi đang nấu món {}.", chefName,
                currentDish == null ? "(không có)" : currentDish.getName());
        }
    }

    private void dishStart(String chefName, Dish dish, ChefStat.StatsStore runStats) {
        dish.setChefName(chefName);
        dish.setStatus(Dish.Status.COOKING);
        dish.setCookingStartedAtMillis(System.currentTimeMillis());
        runStats.updateCurrentDish(
            chefName,
            dish.getName() + " (" + dish.getCookingTimeSeconds() + "s)"
        );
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
}
