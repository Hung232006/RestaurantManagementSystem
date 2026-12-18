package com.example.restaurantmanagementsystem.service;

import com.example.restaurantmanagementsystem.entity.SessionStatus;
import com.example.restaurantmanagementsystem.model.ChefStat;
import com.example.restaurantmanagementsystem.model.Dish;
import com.example.restaurantmanagementsystem.model.SimulationStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Lõi mô phỏng nhà bếp đa luồng.
 *
 * Mỗi đầu bếp là một Thread chạy Runnable, lấy món từ hàng đợi chung
 * (ConcurrentLinkedQueue) nên không bao giờ lấy trùng món. Thời gian nấu được
 * mô phỏng bằng Thread.sleep(); kết quả từng món được ghi nhận vào StatsStore
 * dưới sự bảo vệ của ReentrantLock. Một thread điều phối join() toàn bộ thread
 * đầu bếp rồi mới đánh dấu phiên mô phỏng kết thúc.
 */
@Service
public class KitchenService {

    private static final Logger log = LoggerFactory.getLogger(KitchenService.class);

    public static final int DEFAULT_CHEF_COUNT = 3;
    public static final int DEFAULT_DISH_COUNT = 15;
    public static final int MIN_DISH_COUNT = 10;
    public static final int MAX_DISH_COUNT = 20;

    private static final String CHEF_FINISHED = "Đã hoàn thành";
    private static final String CHEF_STOPPED = "Đã dừng";

    private static final List<String> DISH_NAMES = List.of(
            "Phở bò",
            "Phở gà",
            "Bún chả",
            "Cơm tấm sườn bì chả",
            "Bánh mì thịt nướng",
            "Bún bò Huế",
            "Cao lầu",
            "Mì Quảng",
            "Bánh xèo",
            "Gỏi cuốn",
            "Chả giò",
            "Cơm chiên Dương Châu",
            "Thịt kho trứng",
            "Canh chua cá lóc",
            "Cá kho tộ",
            "Bánh cuốn",
            "Xôi gà",
            "Hủ tiếu Nam Vang",
            "Bò lúc lắc",
            "Lẩu Thái hải sản"
    );

    @FunctionalInterface
    interface Sleeper {
        void sleep(long millis) throws InterruptedException;
    }

    private final Sleeper sleeper;
    private final ChefStat.StatsStore statsStore = new ChefStat.StatsStore();
    private final Object lifecycleLock = new Object();

    private List<Dish> menu = List.of();
    private List<Dish> activeDishes = List.of();
    private int chefCount = DEFAULT_CHEF_COUNT;
    private SessionStatus sessionStatus = SessionStatus.PREPARING;
    private long startedNanos;
    private long endedNanos;

    public KitchenService() {
        this(millis -> Thread.sleep(millis));
    }

    KitchenService(Sleeper sleeper) {
        this.sleeper = sleeper;
    }

    /**
     * Tạo danh sách món ăn mới (10-20 món) và đưa vào hàng đợi chung ở trạng thái chờ.
     * Không cho phép thay đổi danh sách khi một phiên đang chạy.
     */
    public void generateMenu(int count) {
        if (count < MIN_DISH_COUNT || count > MAX_DISH_COUNT) {
            throw new IllegalArgumentException(
                    "Số lượng món ăn phải từ " + MIN_DISH_COUNT + " đến " + MAX_DISH_COUNT + "."
            );
        }
        synchronized (lifecycleLock) {
            if (sessionStatus == SessionStatus.RUNNING) {
                throw new IllegalStateException("Không thể tạo lại danh sách món khi phiên mô phỏng đang chạy.");
            }
            generateMenuLocked(count);
        }
    }

    private void generateMenuLocked(int count) {
        int startIndex = ThreadLocalRandom.current().nextInt(DISH_NAMES.size() - count + 1);
        List<Dish> templates = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            templates.add(new Dish(
                    String.valueOf(i + 1),
                    DISH_NAMES.get(startIndex + i),
                    Dish.randomCookingTimeSeconds()
            ));
        }
        menu = List.copyOf(templates);
        activeDishes = menu.stream().map(Dish::copyForNewRun).toList();
        chefCount = DEFAULT_CHEF_COUNT;
        sessionStatus = SessionStatus.PREPARING;
        startedNanos = 0L;
        endedNanos = 0L;
        statsStore.reset(List.of());
    }

    /**
     * Bắt đầu phiên mô phỏng với N đầu bếp (mặc định 3 nếu null).
     * Trả về ngay sau khi khởi tạo các luồng; trạng thái hoàn tất được cập nhật
     * bởi thread điều phối sau khi tất cả đầu bếp kết thúc.
     */
    public void startSimulation(Integer requestedChefCount) {
        int n = requestedChefCount == null ? DEFAULT_CHEF_COUNT : requestedChefCount;
        if (n < 1) {
            throw new IllegalArgumentException("Số lượng đầu bếp N phải lớn hơn hoặc bằng 1.");
        }

        synchronized (lifecycleLock) {
            if (sessionStatus == SessionStatus.RUNNING) {
                throw new IllegalStateException("Phiên mô phỏng đang chạy, không thể bắt đầu phiên mới.");
            }
            if (menu.isEmpty()) {
                generateMenuLocked(DEFAULT_DISH_COUNT);
            }

            List<Dish> runDishes = menu.stream().map(Dish::copyForNewRun).toList();
            List<String> chefNames = new ArrayList<>(n);
            for (int i = 1; i <= n; i++) {
                chefNames.add("Đầu bếp " + i);
            }

            statsStore.reset(chefNames);
            activeDishes = runDishes;
            chefCount = n;
            endedNanos = 0L;
            startedNanos = System.nanoTime();
            sessionStatus = SessionStatus.RUNNING;

            Queue<Dish> queue = new ConcurrentLinkedQueue<>(runDishes);
            List<Thread> chefThreads = new ArrayList<>(n);
            for (String chefName : chefNames) {
                Thread chefThread = new Thread(new ChefWorker(chefName, queue), chefName);
                chefThread.setDaemon(true);
                chefThreads.add(chefThread);
            }

            for (Thread chefThread : chefThreads) {
                chefThread.start();
            }

            Thread coordinator = new Thread(() -> awaitAllChefsAndFinish(chefThreads), "kitchen-coordinator");
            coordinator.setDaemon(true);
            coordinator.start();

            log.info("Bắt đầu phiên mô phỏng với {} đầu bếp và {} món ăn.", n, runDishes.size());
        }
    }

    /**
     * Trả về snapshot trạng thái hiện tại cho giao diện web.
     */
    public SimulationStatus getStatus() {
        synchronized (lifecycleLock) {
            List<SimulationStatus.DishView> dishViews = activeDishes.stream()
                    .map(dish -> new SimulationStatus.DishView(
                            dish.getId(),
                            dish.getName(),
                            dish.getStatus().name(),
                            dish.getCookingTimeSeconds(),
                            dish.getChefName()
                    ))
                    .toList();

            List<SimulationStatus.ChefStatView> chefStats = statsStore.getChefStatsSnapshot().stream()
                    .map(stat -> new SimulationStatus.ChefStatView(
                            stat.getChefName(),
                            stat.getCurrentDish(),
                            stat.getCookedCount(),
                            stat.getTotalCookingSeconds()
                    ))
                    .toList();

            return new SimulationStatus(
                    sessionStatus == SessionStatus.RUNNING,
                    sessionStatus == SessionStatus.COMPLETED,
                    sessionStatus.name(),
                    chefCount,
                    elapsedSecondsLocked(),
                    dishViews,
                    chefStats,
                    statsStore.getLogsSnapshot(),
                    List.of()
            );
        }
    }

    private double elapsedSecondsLocked() {
        if (startedNanos == 0L) {
            return 0.0;
        }
        long end;
        if (sessionStatus == SessionStatus.RUNNING) {
            end = System.nanoTime();
        } else if (endedNanos > 0L) {
            end = endedNanos;
        } else {
            end = startedNanos;
        }
        double seconds = Math.max(0L, end - startedNanos) / 1_000_000_000.0;
        return Math.round(seconds * 10.0) / 10.0;
    }

    private void awaitAllChefsAndFinish(List<Thread> chefThreads) {
        boolean interrupted = false;
        for (Thread chefThread : chefThreads) {
            while (true) {
                try {
                    chefThread.join();
                    break;
                } catch (InterruptedException exception) {
                    interrupted = true;
                }
            }
        }

        synchronized (lifecycleLock) {
            endedNanos = System.nanoTime();
            sessionStatus = SessionStatus.COMPLETED;
            log.info(
                    "Tất cả đầu bếp đã hoàn thành. Phiên mô phỏng kết thúc sau {} giây.",
                    elapsedSecondsLocked()
            );
        }

        if (interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    private final class ChefWorker implements Runnable {

        private final String chefName;
        private final Queue<Dish> queue;

        private ChefWorker(String chefName, Queue<Dish> queue) {
            this.chefName = chefName;
            this.queue = queue;
        }

        @Override
        public void run() {
            try {
                while (!Thread.currentThread().isInterrupted()) {
                    Dish dish = queue.poll();
                    if (dish == null) {
                        break;
                    }

                    dish.setChefName(chefName);
                    dish.setStatus(Dish.Status.COOKING);
                    statsStore.updateCurrentDish(
                            chefName,
                            dish.getName() + " (" + dish.getCookingTimeSeconds() + "s)"
                    );
                    log.info(
                            "{} bắt đầu nấu món {} ({} giây).",
                            chefName,
                            dish.getName(),
                            dish.getCookingTimeSeconds()
                    );

                    LocalTime startTime = LocalTime.now();
                    try {
                        sleeper.sleep(dish.getCookingTimeSeconds() * 1000L);
                    } catch (InterruptedException exception) {
                        Thread.currentThread().interrupt();
                        dish.setStatus(Dish.Status.WAITING);
                        dish.setChefName(null);
                        queue.offer(dish);
                        statsStore.updateCurrentDish(chefName, CHEF_STOPPED);
                        log.warn("{} bị dừng khi đang nấu món {}.", chefName, dish.getName());
                        return;
                    }

                    LocalTime endTime = LocalTime.now();
                    statsStore.recordCompletedDish(chefName, dish, startTime, endTime);
                    dish.setStatus(Dish.Status.DONE);
                    log.info(
                            "{} hoàn thành món {} sau {} giây.",
                            chefName,
                            dish.getName(),
                            dish.getCookingTimeSeconds()
                    );
                }

                if (!Thread.currentThread().isInterrupted()) {
                    statsStore.updateCurrentDish(chefName, CHEF_FINISHED);
                    log.info("{} kết thúc công việc vì hàng đợi đã hết món.", chefName);
                }
            } catch (RuntimeException exception) {
                statsStore.updateCurrentDish(chefName, CHEF_STOPPED);
                log.error("{} gặp lỗi không mong muốn khi đang làm việc.", chefName, exception);
            }
        }
    }
}
