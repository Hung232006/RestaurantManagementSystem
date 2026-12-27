package com.example.restaurantmanagementsystem.service;

import com.example.restaurantmanagementsystem.dto.CustomerOrderItemRequest;
import com.example.restaurantmanagementsystem.entity.CustomerOrderItemEntity;
import com.example.restaurantmanagementsystem.entity.RestaurantOutboxEventEntity;
import com.example.restaurantmanagementsystem.model.CookingLog;
import com.example.restaurantmanagementsystem.repository.CustomerOrderItemRepository;
import com.example.restaurantmanagementsystem.repository.RestaurantOutboxEventRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class CustomerOrderService {

    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final CustomerOrderItemRepository orderItems;
    private final RestaurantOutboxEventRepository outboxEvents;
    private final DiningTableService diningTableService;
    private final KitchenService kitchenService;
    private final boolean embeddedKitchenWorkerEnabled;

    public CustomerOrderService(
            CustomerOrderItemRepository orderItems,
            RestaurantOutboxEventRepository outboxEvents,
            DiningTableService diningTableService,
            KitchenService kitchenService,
            @Value("${app.kitchen.embedded-worker-enabled:true}") boolean embeddedKitchenWorkerEnabled
    ) {
        this.orderItems = orderItems;
        this.outboxEvents = outboxEvents;
        this.diningTableService = diningTableService;
        this.kitchenService = kitchenService;
        this.embeddedKitchenWorkerEnabled = embeddedKitchenWorkerEnabled;
    }

    @Transactional
    public Map<String, Object> addCustomerOrder(List<CustomerOrderItemRequest> items) {
        validateOrderRequest(items);
        CustomerOrderItemRequest first = items.get(0);
        boolean tableContext = first.tableId() != null;
        if (tableContext && !diningTableService.isActiveSession(first.tableId(), first.tableSessionId())) {
            throw new IllegalStateException("Bàn đã được khóa hoặc chuyển sang lượt sử dụng khác.");
        }

        List<CustomerOrderItemEntity> created = new ArrayList<>();
        for (CustomerOrderItemRequest item : items) {
            String name = item.name().trim();
            Long priceVnd = kitchenService.getMenuPriceVnd(name);
            if (priceVnd == null) throw new IllegalArgumentException("Món ăn không có trong thực đơn.");
            if (item.quantity() < 1 || item.quantity() > 4) {
                throw new IllegalArgumentException("Số lượng mỗi món phải từ 1 đến 4.");
            }
            if (item.cookSeconds() < 1 || item.cookSeconds() > 5) {
                throw new IllegalArgumentException("Thời gian nấu phải từ 1 đến 5 giây.");
            }
            for (int unit = 1; unit <= item.quantity(); unit++) {
                created.add(new CustomerOrderItemEntity(
                        item.orderId().trim(), unit, item.tableId(), item.tableSessionId(),
                        name, priceVnd, item.cookSeconds()));
            }
        }
        try {
            orderItems.saveAllAndFlush(created);
        } catch (DataIntegrityViolationException exception) {
            throw new IllegalArgumentException("Mã đơn hàng không hợp lệ hoặc đã được sử dụng.");
        }
        return Map.of(
                "accepted", true,
                "orderIds", items.stream().map(item -> item.orderId().trim()).toList(),
                "unitCount", created.size()
        );
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getCustomerOrderStatus(String orderId) {
        return summarizeOrder(orderId, orderItems.findAllByOrderIdOrderByUnitNumber(orderId));
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getOrderInvoiceItems(List<String> orderIds) {
        if (orderIds == null || orderIds.isEmpty()) return List.of();
        List<Map<String, Object>> result = new ArrayList<>();
        for (String orderId : orderIds) {
            List<CustomerOrderItemEntity> units = orderItems.findAllByOrderIdOrderByUnitNumber(orderId);
            if (units.isEmpty()) continue;
            CustomerOrderItemEntity first = units.get(0);
            int qty = units.size();
            long unitPrice = first.getPriceVnd();
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", orderId);
            row.put("name", first.getName());
            row.put("qty", qty);
            row.put("unitPriceVnd", unitPrice);
            row.put("amountVnd", Math.multiplyExact(unitPrice, qty));
            result.add(row);
        }
        return result;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getTableOrderSummaries(int tableId, String tableSessionId) {
        Map<String, List<CustomerOrderItemEntity>> grouped = orderItems
                .findAllByTableIdAndTableSessionIdOrderByCreatedAtAsc(tableId, tableSessionId)
                .stream()
                .filter(item -> !"CANCELLED".equals(item.getStatus()))
                .collect(Collectors.groupingBy(CustomerOrderItemEntity::getOrderId, LinkedHashMap::new, Collectors.toList()));

        return grouped.entrySet().stream().map(entry -> {
            CustomerOrderItemEntity first = entry.getValue().get(0);
            Map<String, Object> status = summarizeOrder(entry.getKey(), entry.getValue());
            String serverStatus = String.valueOf(status.get("status"));
            Map<String, Object> summary = new LinkedHashMap<>();
            summary.put("id", entry.getKey());
            summary.put("name", first.getName());
            summary.put("qty", entry.getValue().size());
            summary.put("price", first.getPriceVnd());
            summary.put("status", "DONE".equals(serverStatus)
                    ? "completed" : "COOKING".equals(serverStatus) ? "cooking" : "preparing");
            summary.put("progress", status.get("progress"));
            summary.put("remaining", status.get("remainingSeconds"));
            summary.put("chefNames", status.get("chefNames"));
            summary.put("paymentStatus", status.get("paymentStatus"));
            return summary;
        }).toList();
    }

    @Transactional(readOnly = true)
    public boolean hasUnpaidOrdersForTableSession(int tableId, String tableSessionId) {
        return orderItems.existsByTableIdAndTableSessionIdAndPaidFalse(tableId, tableSessionId);
    }

    @Transactional
    public boolean releasePaidTableSession(int tableId, String tableSessionId) {
        if (!diningTableService.isActiveSession(tableId, tableSessionId)
                || hasUnpaidOrdersForTableSession(tableId, tableSessionId)) return false;
        return diningTableService.releasePaidSession(tableId, tableSessionId);
    }

    @Transactional
    public void approveTableUnlock(int tableId, String tableSessionId, Runnable releaseTable) {
        if (hasUnpaidOrdersForTableSession(tableId, tableSessionId)) {
            throw new IllegalStateException("Bàn còn hóa đơn chưa thanh toán. Cần thanh toán trước khi mở bàn.");
        }
        releaseTable.run();
    }

    @Transactional(readOnly = true)
    public PaymentQuote prepareCustomerPayment(List<String> requestedOrderIds, Integer tableId, String tableSessionId) {
        if (requestedOrderIds == null || requestedOrderIds.isEmpty()) {
            throw new IllegalArgumentException("Hóa đơn chưa có đơn hàng.");
        }
        if ((tableId == null) != (tableSessionId == null)) {
            throw new IllegalArgumentException("Thông tin bàn thanh toán không hợp lệ.");
        }
        if (tableId != null && !diningTableService.isActiveSession(tableId, tableSessionId)) {
            throw new IllegalStateException("Bàn đã được khóa hoặc chuyển sang lượt sử dụng khác.");
        }
        if (requestedOrderIds.stream().anyMatch(id -> id == null || id.isBlank())
                || new HashSet<>(requestedOrderIds).size() != requestedOrderIds.size()) {
            throw new IllegalArgumentException("Danh sách đơn hàng thanh toán không hợp lệ.");
        }

        if (tableId != null) {
            Set<String> unpaidOrderIds = new HashSet<>(orderItems.findUnpaidOrderIds(tableId, tableSessionId));
            if (!unpaidOrderIds.equals(new HashSet<>(requestedOrderIds))) {
                throw new IllegalStateException("Thanh toán cần bao gồm toàn bộ đơn chưa thanh toán của bàn.");
            }
        }

        long amountVnd = 0;
        for (String orderId : requestedOrderIds) {
            List<CustomerOrderItemEntity> matching = orderItems.findAllByOrderIdOrderByUnitNumber(orderId);
            if (matching.isEmpty()) throw new IllegalArgumentException("Không tìm thấy đơn hàng " + orderId + ".");
            if (tableId != null && matching.stream().anyMatch(item -> !Objects.equals(item.getTableId(), tableId)
                    || !Objects.equals(item.getTableSessionId(), tableSessionId))) {
                throw new IllegalArgumentException("Hóa đơn chỉ được thanh toán các món thuộc cùng một bàn.");
            }
            if (matching.stream().anyMatch(item -> !"DONE".equals(item.getStatus()))) {
                throw new IllegalStateException("Chỉ có thể thanh toán sau khi tất cả món đã hoàn thành.");
            }
            if (matching.stream().anyMatch(CustomerOrderItemEntity::isPaid)) {
                throw new IllegalStateException("Đơn hàng đã được thanh toán.");
            }
            for (CustomerOrderItemEntity item : matching) amountVnd = Math.addExact(amountVnd, item.getPriceVnd());
        }
        return new PaymentQuote(amountVnd, List.copyOf(requestedOrderIds));
    }

    @Transactional
    public void markCustomerOrdersPaid(List<String> orderIds) {
        for (String orderId : orderIds) {
            List<CustomerOrderItemEntity> matching = orderItems.findOrderForUpdate(orderId);
            if (matching.isEmpty() || matching.stream().anyMatch(item -> !"DONE".equals(item.getStatus()))) {
                throw new IllegalStateException("Không thể xác nhận thanh toán cho đơn hàng chưa hoàn thành.");
            }
            matching.forEach(item -> item.setPaid(true));
        }
    }

    @Transactional
    public boolean markCustomerOrdersPaidAndReleaseTable(List<String> orderIds, int tableId, String tableSessionId) {
        markCustomerOrdersPaid(orderIds);
        return releasePaidTableSession(tableId, tableSessionId);
    }

    @Transactional
    public boolean cancelCustomerOrder(String orderId, Integer tableId, String tableSessionId) {
        if (tableId != null && !diningTableService.isActiveSession(tableId, tableSessionId)) return false;
        List<CustomerOrderItemEntity> matching = orderItems.findOrderForUpdate(orderId);
        if (matching.isEmpty() || matching.stream().anyMatch(item -> !"WAITING".equals(item.getStatus())
                || item.isPaid() || tableId != null && (!Objects.equals(item.getTableId(), tableId)
                || !Objects.equals(item.getTableSessionId(), tableSessionId)))) return false;
        orderItems.deleteAll(matching);
        return true;
    }

    @Transactional
    public boolean startTableInvoice(Integer tableId, String tableSessionId) {
        if (tableId == null || tableSessionId == null || !diningTableService.isActiveSession(tableId, tableSessionId)) {
            throw new IllegalArgumentException("Bàn hoặc phiên sử dụng bàn không hợp lệ.");
        }
        List<CustomerOrderItemEntity> waiting = orderItems.findTableItemsForUpdate(tableId, tableSessionId, "WAITING");
        List<CustomerOrderItemEntity> queued = orderItems.findTableItemsForUpdate(tableId, tableSessionId, "QUEUED");
        List<CustomerOrderItemEntity> cooking = orderItems.findTableItemsForUpdate(tableId, tableSessionId, "COOKING");
        if (waiting.isEmpty()) {
            // A repeated click can happen while the first request is already queued or cooking.
            // Re-publish queued work so it can recover if a worker missed the original delivery.
            if (!embeddedKitchenWorkerEnabled) {
                queued.forEach(item -> outboxEvents.save(new RestaurantOutboxEventEntity("START_COOKING", item.getId())));
            }
            return !queued.isEmpty() || !cooking.isEmpty();
        }
        for (CustomerOrderItemEntity item : waiting) {
            item.setStatus("QUEUED");
            enqueueCookingEvent(item);
        }
        queued.forEach(this::enqueueCookingEvent);
        return true;
    }

    private void enqueueCookingEvent(CustomerOrderItemEntity item) {
        if (!embeddedKitchenWorkerEnabled) {
            outboxEvents.save(new RestaurantOutboxEventEntity("START_COOKING", item.getId()));
        }
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getKitchenItems() {
        return orderItems.findAllByOrderByIdAsc().stream()
                .filter(item -> !item.isPaid() && !"CANCELLED".equals(item.getStatus()))
                .map(this::toKitchenItem)
                .toList();
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getPublicKitchenSummary(int chefCount) {
        List<CustomerOrderItemEntity> active = orderItems.findKitchenActiveItems();
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("isRunning", active.stream().anyMatch(item -> "COOKING".equals(item.getStatus())));
        summary.put("chefCount", chefCount);
        summary.put("activeDishCount", active.stream().filter(item -> "COOKING".equals(item.getStatus())).count());
        return summary;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getKitchenChefStats() {
        Map<String, int[]> countsAndSeconds = new LinkedHashMap<>();
        Map<String, String> currentDishByChef = new LinkedHashMap<>();

        for (CustomerOrderItemEntity item : orderItems.findKitchenCompletedItems()) {
            String chef = item.getChefName();
            if (chef == null || chef.isBlank()) continue;
            int[] stats = countsAndSeconds.computeIfAbsent(chef, k -> new int[]{0, 0});
            stats[0] += 1;
            stats[1] += Math.max(0, item.getCookSeconds());
        }

        for (CustomerOrderItemEntity item : orderItems.findKitchenActiveItems()) {
            if ("COOKING".equals(item.getStatus()) && item.getChefName() != null && !item.getChefName().isBlank()) {
                String chef = item.getChefName();
                countsAndSeconds.computeIfAbsent(chef, k -> new int[]{0, 0});
                currentDishByChef.putIfAbsent(chef, item.getName());
            }
        }

        return countsAndSeconds.entrySet().stream()
                .map(entry -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("chefName", entry.getKey());
                    row.put("currentDish", currentDishByChef.getOrDefault(entry.getKey(), "—"));
                    row.put("dishesCooked", entry.getValue()[0]);
                    row.put("totalCookTimeSeconds", entry.getValue()[1]);
                    return row;
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public List<String> estimateChefComparison() {
        List<CustomerOrderItemEntity> items = orderItems.findAllByOrderByIdAsc().stream()
                .filter(item -> !"CANCELLED".equals(item.getStatus()))
                .toList();
        if (items.isEmpty()) return List.of();

        List<String> results = new ArrayList<>();
        for (int cooks : List.of(1, 3, 5)) {
            double[] workload = new double[cooks];
            for (CustomerOrderItemEntity item : items) {
                int leastBusy = 0;
                for (int i = 1; i < workload.length; i++) {
                    if (workload[i] < workload[leastBusy]) leastBusy = i;
                }
                workload[leastBusy] += Math.max(1, item.getCookSeconds());
            }
            double totalSeconds = 0;
            for (double s : workload) totalSeconds = Math.max(totalSeconds, s);
            results.add(String.format(
                    java.util.Locale.ROOT,
                    "Chế độ %d đầu bếp hoàn thành trong %.1f giây",
                    cooks,
                    totalSeconds
            ));
        }
        return results;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getKitchenLogs() {
        return orderItems.findKitchenCompletedItems().stream()
                .map(this::toKitchenLog)
                .toList();
    }

    @Transactional
    public CookPlan beginOrResumeCooking(long itemId, String chefName) {
        CustomerOrderItemEntity item = orderItems.findForUpdate(itemId)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy món bếp " + itemId + "."));
        if (item.isPaid() || "DONE".equals(item.getStatus()) || "CANCELLED".equals(item.getStatus())) {
            return new CookPlan(false, 0);
        }
        OffsetDateTime now = OffsetDateTime.now();
        if ("QUEUED".equals(item.getStatus())) {
            item.setStatus("COOKING");
            item.setChefName(chefName);
            item.setCookingStartedAt(now);
            item.setCompletedAt(null);
            return new CookPlan(true, item.getCookSeconds() * 1_000L);
        }
        if ("COOKING".equals(item.getStatus()) && item.getCookingStartedAt() != null) {
            long elapsed = Math.max(0, Duration.between(item.getCookingStartedAt(), now).toMillis());
            return new CookPlan(true, Math.max(0, item.getCookSeconds() * 1_000L - elapsed));
        }
        return new CookPlan(false, 0);
    }

    @Transactional
    public CookPlan claimQueuedCooking(long itemId, String chefName) {
        CustomerOrderItemEntity item = orderItems.findForUpdate(itemId)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy món bếp " + itemId + "."));
        if (item.isPaid() || !"QUEUED".equals(item.getStatus())) return new CookPlan(false, 0);
        item.setStatus("COOKING");
        item.setChefName(chefName);
        item.setCookingStartedAt(OffsetDateTime.now());
        item.setCompletedAt(null);
        return new CookPlan(true, item.getCookSeconds() * 1_000L);
    }

    @Transactional
    public void finishCooking(long itemId) {
        CustomerOrderItemEntity item = orderItems.findForUpdate(itemId)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy món bếp " + itemId + "."));
        if ("COOKING".equals(item.getStatus())) {
            item.setStatus("DONE");
            item.setCompletedAt(OffsetDateTime.now());
        }
    }

    private void validateOrderRequest(List<CustomerOrderItemRequest> items) {
        if (items == null || items.isEmpty() || items.stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException("Đơn hàng chưa có món.");
        }
        if (items.stream().anyMatch(item -> item.orderId() == null || item.orderId().isBlank()
                || item.name() == null || item.name().isBlank())) {
            throw new IllegalArgumentException("Thông tin món ăn không hợp lệ.");
        }
        if (items.stream().map(item -> item.orderId().trim()).distinct().count() != items.size()) {
            throw new IllegalArgumentException("Mã đơn hàng trong một lượt không được trùng nhau.");
        }
        boolean hasTable = items.stream().anyMatch(item -> item.tableId() != null || item.tableSessionId() != null);
        if (hasTable && items.stream().anyMatch(item -> item.tableId() == null || item.tableSessionId() == null
                || item.tableSessionId().isBlank())) {
            throw new IllegalArgumentException("Mỗi món trong một lượt phải thuộc cùng một bàn.");
        }
        if (hasTable && (items.stream().map(CustomerOrderItemRequest::tableId).distinct().count() != 1
                || items.stream().map(CustomerOrderItemRequest::tableSessionId).distinct().count() != 1)) {
            throw new IllegalArgumentException("Mỗi lượt gọi món chỉ được gắn với một bàn.");
        }
    }

    private Map<String, Object> summarizeOrder(String orderId, List<CustomerOrderItemEntity> matching) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("orderId", orderId);
        result.put("found", !matching.isEmpty());
        if (matching.isEmpty()) return result;
        CustomerOrderItemEntity first = matching.get(0);
        int completedCount = 0;
        int progressTotal = 0;
        int remainingSeconds = Integer.MAX_VALUE;
        Set<String> chefNames = new HashSet<>();
        boolean anyCooking = false;
        boolean allDone = true;
        boolean allPaid = true;
        for (CustomerOrderItemEntity item : matching) {
            if ("DONE".equals(item.getStatus())) {
                completedCount++;
                progressTotal += 100;
            } else {
                allDone = false;
                if ("COOKING".equals(item.getStatus())) {
                    anyCooking = true;
                    long durationMillis = item.getCookSeconds() * 1_000L;
                    long elapsedMillis = item.getCookingStartedAt() == null ? 0
                            : Math.max(0, Duration.between(item.getCookingStartedAt(), OffsetDateTime.now()).toMillis());
                    progressTotal += (int) Math.min(100, Math.round(elapsedMillis * 100.0 / durationMillis));
                    remainingSeconds = Math.min(remainingSeconds,
                            (int) Math.max(0, Math.ceil((durationMillis - elapsedMillis) / 1_000.0)));
                    if (item.getChefName() != null && !item.getChefName().isBlank()) chefNames.add(item.getChefName());
                }
            }
            allPaid &= item.isPaid();
        }
        result.put("tableId", first.getTableId());
        result.put("tableSessionId", first.getTableSessionId());
        result.put("status", allDone ? "DONE" : anyCooking ? "COOKING" : "WAITING");
        result.put("quantity", matching.size());
        result.put("completedQuantity", completedCount);
        result.put("progress", Math.round(progressTotal / (double) matching.size()));
        result.put("remainingSeconds", remainingSeconds == Integer.MAX_VALUE ? 0 : remainingSeconds);
        result.put("paymentStatus", allPaid ? "PAID" : "UNPAID");
        result.put("amountVnd", matching.stream().mapToLong(CustomerOrderItemEntity::getPriceVnd).sum());
        result.put("chefNames", chefNames.stream().sorted().toList());
        return result;
    }

    private Map<String, Object> toKitchenItem(CustomerOrderItemEntity item) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", String.valueOf(item.getId()));
        result.put("name", item.getName());
        result.put("cookTimeSeconds", item.getCookSeconds());
        result.put("status", "QUEUED".equals(item.getStatus()) ? "WAITING" : item.getStatus());
        result.put("chefName", item.getChefName());
        result.put("customerOrderId", item.getOrderId());
        result.put("tableId", item.getTableId());
        result.put("tableSessionId", item.getTableSessionId());
        result.put("priceVnd", item.getPriceVnd());
        result.put("customerOrderPaid", item.isPaid());
        result.put("cookingStartedAtMillis", item.getCookingStartedAt() == null
                ? 0 : item.getCookingStartedAt().toInstant().toEpochMilli());
        return result;
    }

    private Map<String, Object> toKitchenLog(CustomerOrderItemEntity item) {
        String startTime = item.getCookingStartedAt() == null
                ? "—"
                : item.getCookingStartedAt().atZoneSameInstant(BUSINESS_ZONE).format(CookingLog.TIME_FORMATTER);
        String endTime = item.getCompletedAt() == null
                ? "—"
                : item.getCompletedAt().atZoneSameInstant(BUSINESS_ZONE).format(CookingLog.TIME_FORMATTER);
        Map<String, Object> log = new LinkedHashMap<>();
        log.put("chefName", item.getChefName());
        log.put("dishId", String.valueOf(item.getId()));
        log.put("dishName", item.getName());
        log.put("startTime", startTime);
        log.put("endTime", endTime);
        log.put("durationSeconds", item.getCookSeconds());
        log.put("status", "DONE");
        return log;
    }

    public record PaymentQuote(long amountVnd, List<String> orderIds) {
    }

    public record CookPlan(boolean shouldCook, long remainingMillis) {
    }
}
