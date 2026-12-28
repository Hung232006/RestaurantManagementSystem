package com.example.restaurantmanagementsystem.service;

import com.example.restaurantmanagementsystem.entity.CustomerOrderItemEntity;
import com.example.restaurantmanagementsystem.entity.PaymentTransactionEntity;
import com.example.restaurantmanagementsystem.repository.AppUserRepository;
import com.example.restaurantmanagementsystem.repository.CustomerOrderItemRepository;
import com.example.restaurantmanagementsystem.repository.PaymentTransactionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class DashboardService {

    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter DAY_LABEL = DateTimeFormatter.ofPattern("dd/MM");
    private static final DateTimeFormatter MONTH_LABEL = DateTimeFormatter.ofPattern("MM/yyyy");

    private final PaymentTransactionRepository paymentTransactions;
    private final CustomerOrderItemRepository orderItems;
    private final DiningTableService diningTableService;
    private final KitchenService kitchenService;
    private final AppUserRepository appUsers;

    public DashboardService(
            PaymentTransactionRepository paymentTransactions,
            CustomerOrderItemRepository orderItems,
            DiningTableService diningTableService,
            KitchenService kitchenService,
            AppUserRepository appUsers
    ) {
        this.paymentTransactions = paymentTransactions;
        this.orderItems = orderItems;
        this.diningTableService = diningTableService;
        this.kitchenService = kitchenService;
        this.appUsers = appUsers;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getSummary(boolean isAdmin) {
        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        YearMonth currentMonth = YearMonth.from(today);

        // Dining tables summary (non-sensitive counts for all authenticated staff; PII only for admin)
        List<Map<String, Object>> tables = isAdmin
                ? diningTableService.getAdminTables()
                : diningTableService.getTables().stream().map(t -> {
                    Map<String, Object> safe = new LinkedHashMap<>(t);
                    safe.remove("sessionId");
                    return safe;
                }).toList();

        long tablesFree = tables.stream().filter(t -> "FREE".equals(t.get("status"))).count();
        long tablesInUse = tables.stream().filter(t -> "IN_USE".equals(t.get("status"))).count();
        long tablesReserved = tables.stream().filter(t -> "RESERVED".equals(t.get("status"))).count();

        // Real customer order items grouped by orderId
        List<CustomerOrderItemEntity> allOrderItems = orderItems.findAllByOrderByIdAsc();
        List<Map<String, Object>> groupedOrders = groupOrders(allOrderItems);

        long totalOrders = groupedOrders.size();
        long doneOrders = groupedOrders.stream().filter(o -> "DONE".equals(o.get("status"))).count();
        long cookingOrders = groupedOrders.stream().filter(o -> "COOKING".equals(o.get("status"))).count();
        long waitingOrders = groupedOrders.stream().filter(o -> "WAITING".equals(o.get("status"))).count();
        long cancelledOrders = groupedOrders.stream().filter(o -> "CANCELLED".equals(o.get("status"))).count();
        long paidOrders = groupedOrders.stream().filter(o -> Boolean.TRUE.equals(o.get("paid"))).count();
        long processingOrders = cookingOrders + waitingOrders;

        // Daily order counts (last 14 days)
        Map<LocalDate, Long> ordersByDay = new LinkedHashMap<>();
        for (int i = 13; i >= 0; i--) {
            ordersByDay.put(today.minusDays(i), 0L);
        }
        for (Map<String, Object> order : groupedOrders) {
            Object createdAtObj = order.get("createdAt");
            if (createdAtObj instanceof OffsetDateTime createdAt) {
                LocalDate day = createdAt.atZoneSameInstant(BUSINESS_ZONE).toLocalDate();
                if (ordersByDay.containsKey(day)) {
                    ordersByDay.put(day, ordersByDay.get(day) + 1L);
                }
            }
        }
        List<Map<String, Object>> dailyOrders = ordersByDay.entrySet().stream()
                .map(entry -> Map.<String, Object>of(
                        "date", entry.getKey().toString(),
                        "label", entry.getKey().format(DAY_LABEL),
                        "orderCount", entry.getValue()
                ))
                .toList();

        // Kitchen snapshot
        Map<String, Object> kitchenStatus = kitchenService.getStatus();
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> simDishes = kitchenStatus.get("dishes") instanceof List<?> list
                ? (List<Map<String, Object>>) list : List.of();
        long simDone = simDishes.stream().filter(d -> "DONE".equals(d.get("status"))).count();
        long simCooking = simDishes.stream().filter(d -> "COOKING".equals(d.get("status"))).count();
        long simWaiting = simDishes.stream().filter(d -> "WAITING".equals(d.get("status"))).count();

        Map<String, Object> kitchen = new LinkedHashMap<>();
        boolean kitchenRunning = Boolean.TRUE.equals(kitchenStatus.get("isRunning")) || cookingOrders > 0;
        boolean hasPendingOrders = waitingOrders > 0;
        kitchen.put("isRunning", kitchenRunning);
        kitchen.put("hasPendingOrders", hasPendingOrders);
        kitchen.put("isBusy", kitchenRunning || hasPendingOrders);
        kitchen.put("isFinished", Boolean.TRUE.equals(kitchenStatus.get("isFinished")));
        kitchen.put("chefCount", kitchenStatus.getOrDefault("chefCount", 3));
        kitchen.put("elapsedSeconds", kitchenStatus.getOrDefault("elapsedSeconds", 0.0));
        kitchen.put("dishesTotal", simDishes.size());
        kitchen.put("dishesDone", simDone);
        kitchen.put("dishesCooking", simCooking);
        kitchen.put("dishesWaiting", simWaiting);
        kitchen.put("chefStats", kitchenStatus.getOrDefault("chefStats", List.of()));

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("isAdmin", isAdmin);
        result.put("generatedAt", OffsetDateTime.now(BUSINESS_ZONE));

        Map<String, Object> kpis = new LinkedHashMap<>();
        kpis.put("tablesTotal", tables.size());
        kpis.put("tablesFree", tablesFree);
        kpis.put("tablesInUse", tablesInUse);
        kpis.put("tablesReserved", tablesReserved);
        kpis.put("totalOrders", totalOrders);
        kpis.put("processingOrders", processingOrders);
        kpis.put("completedOrders", doneOrders);
        kpis.put("cancelledOrders", cancelledOrders);
        kpis.put("paidOrders", paidOrders);
        kpis.put("waitingOrders", waitingOrders);
        kpis.put("cookingOrders", cookingOrders);
        result.put("kitchen", kitchen);

        result.put("orderStatusDistribution", Map.of(
                "done", doneOrders,
                "cooking", cookingOrders,
                "waiting", waitingOrders,
                "cancelled", cancelledOrders
        ));
        result.put("dailyOrders", dailyOrders);
        result.put("recentOrders", groupedOrders.stream().limit(10).toList());

        if (isAdmin) {
            List<PaymentTransactionEntity> allTransactions = paymentTransactions.findAll();
            long totalRevenueVnd = 0L;
            long todayRevenueVnd = 0L;
            long monthlyRevenueVnd = 0L;
            long successfulTransactions = 0L;
            long pendingTransactions = 0L;
            long failedTransactions = 0L;

            Map<LocalDate, long[]> revenueByDay = new LinkedHashMap<>();
            for (int i = 13; i >= 0; i--) {
                revenueByDay.put(today.minusDays(i), new long[]{0L, 0L});
            }
            Map<YearMonth, long[]> revenueByMonth = new LinkedHashMap<>();
            for (int i = 11; i >= 0; i--) {
                revenueByMonth.put(currentMonth.minusMonths(i), new long[]{0L, 0L});
            }

            for (PaymentTransactionEntity tx : allTransactions) {
                switch (tx.getStatus()) {
                    case "PAID" -> {
                        successfulTransactions++;
                        totalRevenueVnd += tx.getAmountVnd();
                        if (tx.getPaidAt() != null) {
                            LocalDate paidDay = tx.getPaidAt().atZoneSameInstant(BUSINESS_ZONE).toLocalDate();
                            YearMonth paidMonth = YearMonth.from(paidDay);
                            if (paidDay.equals(today)) {
                                todayRevenueVnd += tx.getAmountVnd();
                            }
                            if (paidMonth.equals(currentMonth)) {
                                monthlyRevenueVnd += tx.getAmountVnd();
                            }
                            long[] dayBucket = revenueByDay.get(paidDay);
                            if (dayBucket != null) {
                                dayBucket[0] += tx.getAmountVnd();
                                dayBucket[1] += 1L;
                            }
                            long[] monthBucket = revenueByMonth.get(paidMonth);
                            if (monthBucket != null) {
                                monthBucket[0] += tx.getAmountVnd();
                                monthBucket[1] += 1L;
                            }
                        }
                    }
                    case "PENDING" -> pendingTransactions++;
                    default -> failedTransactions++;
                }
            }

            List<Map<String, Object>> dailyRevenue = revenueByDay.entrySet().stream()
                    .map(entry -> Map.<String, Object>of(
                            "date", entry.getKey().toString(),
                            "label", entry.getKey().format(DAY_LABEL),
                            "amountVnd", entry.getValue()[0],
                            "transactionCount", entry.getValue()[1]
                    ))
                    .toList();

            List<Map<String, Object>> monthlyRevenueSeries = revenueByMonth.entrySet().stream()
                    .map(entry -> Map.<String, Object>of(
                            "year", entry.getKey().getYear(),
                            "month", entry.getKey().getMonthValue(),
                            "label", entry.getKey().format(MONTH_LABEL),
                            "amountVnd", entry.getValue()[0],
                            "transactionCount", entry.getValue()[1]
                    ))
                    .toList();

            List<Map<String, Object>> recentTransactions = allTransactions.stream()
                    .sorted(Comparator.comparing(this::transactionSortTime, Comparator.nullsLast(Comparator.reverseOrder())))
                    .limit(10)
                    .map(this::toTransactionMap)
                    .toList();

            List<Map<String, Object>> reservations = tables.stream()
                    .filter(t -> "RESERVED".equals(t.get("status")))
                    .sorted(Comparator.comparing(t -> t.get("reservationAtMillis") instanceof Number n ? n.longValue() : Long.MAX_VALUE))
                    .map(t -> {
                        Map<String, Object> row = new LinkedHashMap<>();
                        row.put("tableId", t.get("id"));
                        row.put("reservationAtMillis", t.get("reservationAtMillis"));
                        row.put("customerName", t.get("reservationCustomerName"));
                        row.put("customerPhone", t.get("reservationCustomerPhone"));
                        row.put("unlockRequestPending", t.get("unlockRequestPending"));
                        return row;
                    })
                    .toList();

            List<Map<String, Object>> unlockRequests = diningTableService.getUnlockRequests();

            kpis.put("totalRevenueVnd", totalRevenueVnd);
            kpis.put("todayRevenueVnd", todayRevenueVnd);
            kpis.put("monthlyRevenueVnd", monthlyRevenueVnd);
            kpis.put("successfulTransactions", successfulTransactions);
            kpis.put("pendingTransactions", pendingTransactions);
            kpis.put("failedTransactions", failedTransactions);
            kpis.put("unlockRequestsCount", unlockRequests.size());
            kpis.put("registeredUsersCount", appUsers.count());

            result.put("dailyRevenue", dailyRevenue);
            result.put("monthlyRevenueSeries", monthlyRevenueSeries);
            result.put("recentTransactions", recentTransactions);
            result.put("recentReservations", reservations);
            result.put("pendingUnlockRequests", unlockRequests);
        }

        result.put("kpis", kpis);
        return result;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getAdminPayments(String statusFilter, String query) {
        String normalizedStatus = statusFilter == null ? "ALL" : statusFilter.trim().toUpperCase(Locale.ROOT);
        String normalizedQuery = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);

        List<PaymentTransactionEntity> all = paymentTransactions.findAll().stream()
                .sorted(Comparator.comparing(this::transactionSortTime, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();

        long totalPaidAmount = 0L;
        long paidCount = 0L;
        long pendingCount = 0L;
        long failedCount = 0L;
        for (PaymentTransactionEntity tx : all) {
            switch (tx.getStatus()) {
                case "PAID" -> {
                    paidCount++;
                    totalPaidAmount += tx.getAmountVnd();
                }
                case "PENDING" -> pendingCount++;
                default -> failedCount++;
            }
        }

        List<Map<String, Object>> filtered = all.stream()
                .filter(tx -> "ALL".equals(normalizedStatus) || normalizedStatus.isEmpty() || normalizedStatus.equals(tx.getStatus()))
                .filter(tx -> {
                    if (normalizedQuery.isEmpty()) return true;
                    String ref = tx.getTransactionRef() == null ? "" : tx.getTransactionRef().toLowerCase(Locale.ROOT);
                    String vnp = tx.getVnpTransactionNo() == null ? "" : tx.getVnpTransactionNo().toLowerCase(Locale.ROOT);
                    String ord = tx.getOrderIds() == null ? "" : tx.getOrderIds().toLowerCase(Locale.ROOT);
                    String tbl = tx.getTableId() == null ? "" : String.valueOf(tx.getTableId());
                    return ref.contains(normalizedQuery) || vnp.contains(normalizedQuery)
                            || ord.contains(normalizedQuery) || tbl.equals(normalizedQuery)
                            || ("ban " + tbl).equals(normalizedQuery) || ("bàn " + tbl).equals(normalizedQuery);
                })
                .map(this::toTransactionMap)
                .toList();

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("summary", Map.of(
                "totalPaidAmountVnd", totalPaidAmount,
                "paidCount", paidCount,
                "pendingCount", pendingCount,
                "failedCount", failedCount,
                "totalCount", all.size()
        ));
        result.put("transactions", filtered);
        return result;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getAdminOrderHistory(String statusFilter, String query) {
        String normalizedStatus = statusFilter == null ? "ALL" : statusFilter.trim().toUpperCase(Locale.ROOT);
        String normalizedQuery = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);

        List<Map<String, Object>> grouped = groupOrders(orderItems.findAllByOrderByIdAsc());
        return grouped.stream()
                .filter(order -> {
                    if ("ALL".equals(normalizedStatus) || normalizedStatus.isEmpty()) return true;
                    if ("PAID".equals(normalizedStatus)) return Boolean.TRUE.equals(order.get("paid"));
                    if ("UNPAID".equals(normalizedStatus)) return !Boolean.TRUE.equals(order.get("paid"));
                    return normalizedStatus.equals(order.get("status"));
                })
                .filter(order -> {
                    if (normalizedQuery.isEmpty()) return true;
                    String orderId = String.valueOf(order.getOrDefault("orderId", "")).toLowerCase(Locale.ROOT);
                    String name = String.valueOf(order.getOrDefault("name", "")).toLowerCase(Locale.ROOT);
                    String tbl = order.get("tableId") == null ? "" : String.valueOf(order.get("tableId"));
                    return orderId.contains(normalizedQuery) || name.contains(normalizedQuery) || tbl.equals(normalizedQuery);
                })
                .toList();
    }

    private List<Map<String, Object>> groupOrders(List<CustomerOrderItemEntity> items) {
        Map<String, List<CustomerOrderItemEntity>> byOrder = items.stream()
                .collect(Collectors.groupingBy(CustomerOrderItemEntity::getOrderId, LinkedHashMap::new, Collectors.toList()));

        List<Map<String, Object>> grouped = new ArrayList<>();
        for (Map.Entry<String, List<CustomerOrderItemEntity>> entry : byOrder.entrySet()) {
            List<CustomerOrderItemEntity> units = entry.getValue();
            if (units.isEmpty()) continue;
            CustomerOrderItemEntity first = units.get(0);

            boolean allCancelled = units.stream().allMatch(u -> "CANCELLED".equals(u.getStatus()));
            boolean allDone = units.stream().allMatch(u -> "DONE".equals(u.getStatus()));
            boolean anyCooking = units.stream().anyMatch(u -> "COOKING".equals(u.getStatus()));
            boolean allPaid = units.stream().allMatch(CustomerOrderItemEntity::isPaid);
            long amountVnd = units.stream().mapToLong(CustomerOrderItemEntity::getPriceVnd).sum();
            String status = allCancelled ? "CANCELLED" : allDone ? "DONE" : anyCooking ? "COOKING" : "WAITING";

            List<String> chefNames = units.stream()
                    .map(CustomerOrderItemEntity::getChefName)
                    .filter(name -> name != null && !name.isBlank())
                    .distinct()
                    .sorted()
                    .toList();

            Map<String, Object> row = new LinkedHashMap<>();
            row.put("orderId", entry.getKey());
            row.put("tableId", first.getTableId());
            row.put("name", first.getName());
            row.put("quantity", units.size());
            row.put("unitPriceVnd", first.getPriceVnd());
            row.put("amountVnd", amountVnd);
            row.put("status", status);
            row.put("paid", allPaid);
            row.put("chefNames", chefNames);
            row.put("createdAt", first.getCreatedAt());
            row.put("lastItemId", units.get(units.size() - 1).getId());
            grouped.add(row);
        }

        grouped.sort(Comparator.comparing(
                        (Map<String, Object> o) -> o.get("createdAt") instanceof OffsetDateTime t ? t : null,
                        Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(
                        (Map<String, Object> o) -> o.get("lastItemId") instanceof Long id ? id : 0L,
                        Comparator.reverseOrder()));
        return grouped;
    }

    private OffsetDateTime transactionSortTime(PaymentTransactionEntity tx) {
        return tx.getPaidAt() != null ? tx.getPaidAt() : tx.getExpiresAt();
    }

    private Map<String, Object> toTransactionMap(PaymentTransactionEntity tx) {
        List<String> orderIdList = tx.getOrderIds() == null || tx.getOrderIds().isBlank()
                ? List.of()
                : Arrays.stream(tx.getOrderIds().split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("transactionRef", tx.getTransactionRef());
        row.put("amountVnd", tx.getAmountVnd());
        row.put("status", tx.getStatus());
        row.put("vnpTransactionNo", tx.getVnpTransactionNo());
        row.put("tableId", tx.getTableId());
        row.put("orderIds", orderIdList);
        row.put("orderCount", orderIdList.size());
        row.put("paidAt", tx.getPaidAt());
        row.put("expiresAt", tx.getExpiresAt());
        row.put("paymentMethod", "VNPay");
        return row;
    }
}
