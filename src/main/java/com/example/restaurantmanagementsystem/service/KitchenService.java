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

    private static final List<MenuItemMeta> MENU_CATALOG = List.of(
        new MenuItemMeta(1, "Phở Bò Tái Lăn", 55_000L, "pho", "Phở · Bún · Mì", true, null,
            "Nước dùng ninh xương bò 12 giờ cùng thịt bò tái lăn thơm tỏi, hành hoa và quẩy giòn.",
            "Xương bò, thịt thăn bò tái, bánh phở tươi, gừng nướng, quế, hồi, hành lá.",
            "https://images.unsplash.com/photo-1582878826629-29b7ad1cdc43?auto=format&fit=crop&w=900&q=82"),
        new MenuItemMeta(2, "Bún Chả Hà Nội", 50_000L, "pho", "Phở · Bún · Mì", true, null,
            "Thịt ba chỉ và chả viên nướng than hoa, dùng kèm nước mắm chua ngọt và rau sống.",
            "Thịt ba chỉ, chả băm, bún tươi, đu đủ xanh, cà rốt, rau thơm.",
            "https://images.unsplash.com/photo-1529042410759-befb1204b468?auto=format&fit=crop&w=900&q=82"),
        new MenuItemMeta(3, "Cơm Tấm Sườn Bì", 60_000L, "rice", "Cơm", true, null,
            "Cơm tấm dẻo thơm cùng sườn cốt lết nướng mật ong, bì heo, chả trứng và mỡ hành.",
            "Gạo tấm, sườn cốt lết, bì heo, chả trứng hấp, dưa chua, nước mắm.",
            "https://images.unsplash.com/photo-1512058564366-18510be2db19?auto=format&fit=crop&w=900&q=82"),
        new MenuItemMeta(4, "Bánh Mì Thịt Nướng", 35_000L, "mains", "Món chính", false, null,
            "Ổ bánh mì giòn rụm kẹp thịt nướng sả ớt, đồ chua, ngò rí và sốt đặc biệt.",
            "Bánh mì đặc ruột, thịt nạc vai nướng, dưa leo, đồ chua, pate, ngò rí.",
            "https://images.unsplash.com/photo-1600454309261-3dc9b7597637?auto=format&fit=crop&w=900&q=82"),
        new MenuItemMeta(5, "Gỏi Cuốn Tôm Thịt", 40_000L, "sides", "Khai vị", true, null,
            "Bánh tráng mỏng cuốn tôm sú tươi, thịt ba chỉ luộc, bún và rau thơm, chấm tương đậu phộng.",
            "Tôm sú, thịt ba chỉ, bánh tráng, bún tươi, xà lách, hẹ, tương đậu.",
            "https://images.unsplash.com/photo-1553621042-f6e147245754?auto=format&fit=crop&w=900&q=82"),
        new MenuItemMeta(6, "Bún Bò Huế", 60_000L, "pho", "Phở · Bún · Mì", false, null,
            "Vị cay thơm sả ớt và mắm ruốc Huế đặc trưng với bắp bò, chả cua và huyết mềm.",
            "Bắp bò, chả cua, bún sợi to, sả, mắm ruốc Huế, rau chuối bào.",
            "https://images.unsplash.com/photo-1569718212165-3a8278d5f624?auto=format&fit=crop&w=900&q=82"),
        new MenuItemMeta(7, "Mì Xào Hải Sản", 65_000L, "pho", "Phở · Bún · Mì", false, null,
            "Sợi mì vàng dai xào lửa lớn với tôm, mực tươi và rau củ giòn ngọt.",
            "Mì trứng, tôm tươi, mực ống, cải ngọt, cà rốt, hành tây, dầu hào.",
            "https://images.unsplash.com/photo-1612929633738-8fe44f7ec841?auto=format&fit=crop&w=900&q=82"),
        new MenuItemMeta(8, "Cơm Chiên Dương Châu", 50_000L, "rice", "Cơm", false, null,
            "Hạt cơm tơi vàng óng chiên cùng lạp xưởng, tôm, trứng gà và đậu Hà Lan.",
            "Cơm nguội, lạp xưởng, tôm tươi, trứng gà, đậu Hà Lan, cà rốt, hành lá.",
            "https://images.unsplash.com/photo-1603133872878-684f208fb84b?auto=format&fit=crop&w=900&q=82"),
        new MenuItemMeta(9, "Cà Ri Gà Nước Cốt Dừa", 70_000L, "mains", "Món chính", false, null,
            "Thịt gà mềm thấm gia vị cà ri sánh mịn cùng khoai lang và nước cốt dừa béo nhẹ.",
            "Đùi gà, khoai lang, cà rốt, nước cốt dừa, sả cây, lá cà ri, bột cà ri.",
            "https://images.unsplash.com/photo-1565557623262-b51c2513a641?auto=format&fit=crop&w=900&q=82"),
        new MenuItemMeta(10, "Sườn Xào Chua Ngọt", 75_000L, "mains", "Món chính", false, null,
            "Sườn non chiên vàng áo sốt chua ngọt đậm đà cùng ớt chuông và hành tây.",
            "Sườn non heo, ớt chuông, hành tây, cà chua, giấm gạo, đường phèn.",
            "https://images.unsplash.com/photo-1544025162-d76694265947?auto=format&fit=crop&w=900&q=82"),
        new MenuItemMeta(11, "Combo 2 người - Bún Chả & Gỏi Cuốn", 82_000L, "combo", "Combo", false, 2,
            "Bún chả Hà Nội và gỏi cuốn tôm thịt trọn vị cho bữa ăn 2 người. Giá lẻ 90.000 ₫.",
            "1 phần Bún Chả Hà Nội, 1 phần Gỏi Cuốn Tôm Thịt, nước chấm và rau sống.",
            "https://images.unsplash.com/photo-1540189549336-e6e99c3679fe?auto=format&fit=crop&w=900&q=82"),
        new MenuItemMeta(12, "Combo 3 người - Cơm Tấm, Bún Bò & Gỏi Cuốn", 145_000L, "combo", "Combo", false, 3,
            "Cơm tấm sườn bì, bún bò Huế và gỏi cuốn tôm thịt dành cho 3 người. Giá lẻ 160.000 ₫.",
            "1 phần Cơm Tấm Sườn Bì, 1 phần Bún Bò Huế, 1 phần Gỏi Cuốn Tôm Thịt.",
            "https://images.unsplash.com/photo-1504674900247-0877df9cc836?auto=format&fit=crop&w=900&q=82"),
        new MenuItemMeta(13, "Bò Lúc Lắc", 95_000L, "mains", "Món chính", true, null,
            "Thăn bò Úc cắt vuông xào lửa lớn cùng bơ tỏi, ớt chuông giòn và hành tây.",
            "Thăn bò Úc, ớt chuông đỏ vàng, hành tây, tỏi băm, bơ lạt, tiêu đen.",
            "https://images.unsplash.com/photo-1555939594-58d7cb561ad1?auto=format&fit=crop&w=900&q=82"),
        new MenuItemMeta(14, "Gà Nướng Mật Ong", 110_000L, "mains", "Món chính", false, null,
            "Gà ta tẩm mật ong rừng nướng vàng óng, da giòn thịt mọng nước thơm lừng.",
            "Gà ta thả vườn, mật ong rừng, tỏi, sả, nước mắm, tiêu xanh.",
            "https://images.unsplash.com/photo-1532550907401-a500c9a57435?auto=format&fit=crop&w=900&q=82"),
        new MenuItemMeta(15, "Hủ Tiếu Nam Vang", 60_000L, "pho", "Phở · Bún · Mì", false, null,
            "Nước dùng thanh ngọt hầm xương heo, ăn kèm tôm tươi, thịt băm, trứng cút và cần tàu.",
            "Hủ tiếu dai, tôm sú, thịt băm, gan heo, trứng cút, hẹ, giá đỗ.",
            "https://images.unsplash.com/photo-1552611052-33e04de081de?auto=format&fit=crop&w=900&q=82"),
        new MenuItemMeta(16, "Bún Riêu Cua", 55_000L, "pho", "Phở · Bún · Mì", false, null,
            "Nước dùng chua dịu từ cà chua và giấm bỗng, riêu cua đồng béo thơm cùng đậu phụ chiên.",
            "Cua đồng tươi, cà chua, đậu phụ, bún tươi, hành phi, rau muống chẻ.",
            "https://images.unsplash.com/photo-1547592180-85f173990554?auto=format&fit=crop&w=900&q=82"),
        new MenuItemMeta(17, "Cá Kho Tộ", 85_000L, "mains", "Món chính", false, null,
            "Cá bống/cá lóc kho trong tộ đất cùng nước màu đường thốt nốt, tiêu xanh và ớt hiểm.",
            "Cá lóc đồng, thịt ba chỉ, nước mắm cốt, tiêu xanh, hành tím, ớt hiểm.",
            "https://images.unsplash.com/photo-1519708227418-c8fd9a32b7a2?auto=format&fit=crop&w=900&q=82"),
        new MenuItemMeta(18, "Trà Đào Cam Sả", 35_000L, "drinks", "Nước uống", true, null,
            "Trà đen ủ lạnh hòa cùng đào ngâm giòn, cam vàng tươi và hương sả thanh mát.",
            "Trà đen, đào ngâm, cam vàng, sả tươi, mật ong.",
            "https://images.unsplash.com/photo-1544145945-f90425340c7e?auto=format&fit=crop&w=900&q=82"),
        new MenuItemMeta(19, "Trà Tắc Mật Ong", 25_000L, "drinks", "Nước uống", false, null,
            "Thức uống giải nhiệt dịu nhẹ từ trà xanh, nước cốt tắc tươi và mật ong nguyên chất.",
            "Trà xanh, quả tắc tươi, mật ong nguyên chất, đá viên.",
            "https://images.unsplash.com/photo-1576092768241-dec231879fc3?auto=format&fit=crop&w=900&q=82"),
        new MenuItemMeta(20, "Cà Phê Sữa Đá", 25_000L, "drinks", "Nước uống", false, null,
            "Cà phê phin rang mộc đậm vị kết hợp sữa đặc béo mịn kiểu Việt Nam truyền thống.",
            "Cà phê Robusta rang mộc, sữa đặc có đường, đá tinh khiết.",
            "https://images.unsplash.com/photo-1461023058943-07fcbe16d735?auto=format&fit=crop&w=900&q=82"),
        new MenuItemMeta(21, "Nước Ép Cam Tươi", 35_000L, "drinks", "Nước uống", false, null,
            "Cam sành mọng nước ép tươi nguyên chất, giàu vitamin C và vị ngọt thanh tự nhiên.",
            "Cam sành tươi 100%, đá viên tùy chọn.",
            "https://images.unsplash.com/photo-1600271886742-f049cd451bba?auto=format&fit=crop&w=900&q=82"),
        new MenuItemMeta(22, "Nước Ép Dưa Hấu", 30_000L, "drinks", "Nước uống", false, null,
            "Dưa hấu đỏ chín cây ép lạnh giữ trọn vị ngọt mát sảng khoái.",
            "Dưa hấu tươi, lá bạc hà trang trí.",
            "https://images.unsplash.com/photo-1587049352851-8d4e89133924?auto=format&fit=crop&w=900&q=82"),
        new MenuItemMeta(23, "Nước Ép Ổi", 30_000L, "drinks", "Nước uống", false, null,
            "Ổi hồng giòn thơm ép tươi nguyên chất, hậu vị ngọt dịu dễ uống.",
            "Ổi hồng tươi, chút muối biển nhẹ.",
            "https://images.unsplash.com/photo-1603569283847-aa295f0d016a?auto=format&fit=crop&w=900&q=82"),
        new MenuItemMeta(24, "Nước Chanh Dây", 30_000L, "drinks", "Nước uống", false, null,
            "Chanh dây chín mọng thơm nồng, vị chua ngọt cân bằng giải nhiệt tức thì.",
            "Chanh dây tươi, đường phèn, nước lọc tinh khiết.",
            "https://images.unsplash.com/photo-1536935338788-846bb9981813?auto=format&fit=crop&w=900&q=82"),
        new MenuItemMeta(25, "Soda Chanh", 30_000L, "drinks", "Nước uống", false, null,
            "Nước soda có ga mát lạnh hòa quyện cùng chanh tươi và syrup thanh nhẹ.",
            "Nước soda, chanh tươi, syrup đường, lá bạc hà.",
            "https://images.unsplash.com/photo-1513558161293-cdaf765edfd7?auto=format&fit=crop&w=900&q=82"),
        new MenuItemMeta(26, "Coca-Cola", 20_000L, "drinks", "Nước uống", false, null,
            "Nước giải khát Coca-Cola ướp lạnh phục vụ kèm đá viên.",
            "Coca-Cola lon 330ml ướp lạnh.",
            "https://images.unsplash.com/photo-1554866585-cd94860890b7?auto=format&fit=crop&w=900&q=82"),
        new MenuItemMeta(27, "Nước Suối", 15_000L, "drinks", "Nước uống", false, null,
            "Nước khoáng thiên nhiên đóng chai tinh khiết, phục vụ mát hoặc thường.",
            "Nước khoáng thiên nhiên 500ml.",
            "https://images.unsplash.com/photo-1548839140-29a749e1cf4d?auto=format&fit=crop&w=900&q=82"),
        new MenuItemMeta(28, "Lẩu Thái Hải Sản", 289_000L, "hotpot", "Lẩu", true, null,
            "Nồi lẩu chua cay chuẩn vị Tomyum cùng tôm, mực, nghêu và rau nấm tươi, phù hợp 2–3 người.",
            "Tôm sú, mực, nghêu, lá chanh, sả, riềng, nấm kim châm, rau muống.",
            "https://images.unsplash.com/photo-1455619452474-d2be8b1e70cd?auto=format&fit=crop&w=900&q=82"),
        new MenuItemMeta(29, "Lẩu Gà Lá É", 249_000L, "hotpot", "Lẩu", false, null,
            "Nước lẩu thanh ngọt gà ta cùng lá é thơm đặc trưng và măng tươi, phù hợp 2–3 người.",
            "Gà ta, lá é tươi, măng củ, ớt xiêm xanh, nấm bào ngư.",
            "https://images.unsplash.com/photo-1559847844-5315695dadae?auto=format&fit=crop&w=900&q=82"),
        new MenuItemMeta(30, "Lẩu Bò Nhúng Dấm", 299_000L, "hotpot", "Lẩu", false, null,
            "Bắp bò mềm ngọt nhúng nước dấm dừa thanh vị, cuốn bánh tráng rau sống, phù hợp 2–3 người.",
            "Bắp bò tươi, nước dừa tươi, dấm gạo, sả, hành tây, bánh tráng.",
            "https://images.unsplash.com/photo-1551183053-bf91a1d81141?auto=format&fit=crop&w=900&q=82"),
        new MenuItemMeta(31, "Lẩu Riêu Cua Bắp Bò", 289_000L, "hotpot", "Lẩu", false, null,
            "Riêu cua đồng béo ngậy cùng bắp bò thái mỏng, đậu phụ và rau đồng ăn kèm.",
            "Cua đồng xay, bắp bò hoa, đậu phụ chiên, cà chua, rau muống.",
            "https://images.unsplash.com/photo-1546069901-ba9599a7e63c?auto=format&fit=crop&w=900&q=82"),
        new MenuItemMeta(32, "Lẩu Nấm Thập Cẩm", 239_000L, "hotpot", "Lẩu", false, null,
            "Nước dùng thanh ngọt từ củ quả kết hợp 5 loại nấm tươi theo mùa giàu dinh dưỡng.",
            "Nấm đông cô, nấm kim châm, nấm đùi gà, nấm linh chi, táo đỏ, kỷ tử.",
            "https://images.unsplash.com/photo-1512003867696-6d5ce6835040?auto=format&fit=crop&w=900&q=82"),
        new MenuItemMeta(33, "Lẩu Cá Kèo Lá Giang", 269_000L, "hotpot", "Lẩu", false, null,
            "Cá kèo tươi nấu cùng lá giang chua dịu mang đậm phong vị miền Nam.",
            "Cá kèo tươi, lá giang, rau nhút, bông điên điển, cà chua, ớt.",
            "https://images.unsplash.com/photo-1534422298391-e4f8c172dddb?auto=format&fit=crop&w=900&q=82"),
        new MenuItemMeta(34, "Lẩu Mắm Miền Tây", 299_000L, "hotpot", "Lẩu", false, null,
            "Nước lẩu mắm cá linh đậm đà quyện hương sả ớt, ăn kèm hải sản và rau miền Tây.",
            "Mắm cá linh, cá ba sa, tôm, mực, cà tím, rau đắng, bông súng.",
            "https://images.unsplash.com/photo-1563379926898-05f4575a45d8?auto=format&fit=crop&w=900&q=82"),
        new MenuItemMeta(35, "Lẩu Gà Ớt Hiểm", 269_000L, "hotpot", "Lẩu", false, null,
            "Gà hầm ớt hiểm xanh cay nồng ấm bụng, điểm vị ngọt thanh của táo tàu và nấm.",
            "Gà ta, ớt hiểm xanh, kỷ tử, nấm hương, sả cây, rau xà lách xoong.",
            "https://images.unsplash.com/photo-1562967914-608f82629710?auto=format&fit=crop&w=900&q=82"),
        new MenuItemMeta(36, "Lẩu Hải Sản Chua Cay", 319_000L, "hotpot", "Lẩu", false, null,
            "Tôm sú, mực ống và cá hồi phi lê trong nước lẩu chua cay nồng ấm.",
            "Tôm sú, mực, phi lê cá, nghêu, cà chua, thơm, rau thập cẩm.",
            "https://images.unsplash.com/photo-1579871494447-9811cf80d66c?auto=format&fit=crop&w=900&q=82"),
        new MenuItemMeta(37, "Lẩu Chay Rau Nấm", 229_000L, "hotpot", "Lẩu", false, null,
            "Lựa chọn thanh đạm với nước dùng rau củ ngọt tự nhiên, đậu hũ non và nấm tươi.",
            "Đậu hũ non, nấm tươi, bắp Mỹ, cải thảo, cà rốt, tàu hũ ky.",
            "https://images.unsplash.com/photo-1512621776951-a57141f2eefd?auto=format&fit=crop&w=900&q=82"),
        new MenuItemMeta(38, "Rau Muống Xào Tỏi", 45_000L, "vegetables", "Rau xào", true, null,
            "Rau muống non xanh giòn xào lửa lớn cùng tỏi đập dập thơm lừng.",
            "Rau muống non, tỏi ta, dầu ăn, gia vị nhẹ.",
            "https://images.unsplash.com/photo-1540420773420-3366772f4999?auto=format&fit=crop&w=900&q=82"),
        new MenuItemMeta(39, "Cải Thìa Xào Nấm", 55_000L, "vegetables", "Rau xào", false, null,
            "Cải thìa giòn ngọt kết hợp nấm đông cô tươi thấm sốt dầu hào thanh nhẹ.",
            "Cải thìa, nấm đông cô tươi, tỏi, sốt dầu hào.",
            "https://images.unsplash.com/photo-1498837167922-ddd27525d352?auto=format&fit=crop&w=900&q=82"),
        new MenuItemMeta(40, "Bông Cải Xào Dầu Hào", 65_000L, "vegetables", "Rau xào", false, null,
            "Bông cải xanh tươi chần vừa tới rồi xào nhanh với dầu hào và cà rốt tỉa hoa.",
            "Bông cải xanh, cà rốt, tỏi, sốt dầu hào.",
            "https://images.unsplash.com/photo-1543339308-43e59d6b73a6?auto=format&fit=crop&w=900&q=82"),
        new MenuItemMeta(41, "Đậu Que Xào Tỏi", 50_000L, "vegetables", "Rau xào", false, null,
            "Đậu que giòn tươi xào nhanh cùng tỏi vàng dậy mùi, giữ màu xanh tự nhiên.",
            "Đậu que non, tỏi băm, tiêu đen, gia vị.",
            "https://images.unsplash.com/photo-1567306226416-28f0efdc88ce?auto=format&fit=crop&w=900&q=82"),
        new MenuItemMeta(42, "Rau Củ Xào Thập Cẩm", 55_000L, "vegetables", "Rau xào", false, null,
            "Bông cải, bắp non, đậu Hà Lan và cà rốt xào chín tới thanh mát.",
            "Bông cải xanh, bắp non, đậu Hà Lan, cà rốt, nấm mèo.",
            "https://images.unsplash.com/photo-1540420828642-fca2c5c18abe?auto=format&fit=crop&w=900&q=82")
    );

    public List<Map<String, Object>> getMenuCatalog() {
        return MENU_CATALOG.stream()
                .map(meta -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("id", meta.id());
                    item.put("name", meta.name());
                    item.put("priceVnd", meta.priceVnd());
                    item.put("categoryKey", meta.categoryKey());
                    item.put("category", meta.category());
                    item.put("bestSeller", meta.bestSeller());
                    item.put("people", meta.people());
                    item.put("description", meta.description());
                    item.put("ingredients", meta.ingredients());
                    item.put("imageUrl", meta.imageUrl());
                    item.put("available", true);
                    item.put("cookSeconds", 5);
                    return item;
                })
                .toList();
    }

    private record MenuItemMeta(
            int id,
            String name,
            long priceVnd,
            String categoryKey,
            String category,
            boolean bestSeller,
            Integer people,
            String description,
            String ingredients,
            String imageUrl
    ) {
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
