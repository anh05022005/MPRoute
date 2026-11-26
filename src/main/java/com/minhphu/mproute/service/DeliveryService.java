package com.minhphu.mproute.service;

import com.minhphu.mproute.entity.Driver;
import com.minhphu.mproute.entity.Notification;
import com.minhphu.mproute.entity.Order;
import com.minhphu.mproute.entity.OrderItem;
import com.minhphu.mproute.entity.Route;
import com.minhphu.mproute.entity.RouteStop;
import com.minhphu.mproute.entity.User;
import com.minhphu.mproute.entity.Vehicle;
import com.minhphu.mproute.entity.enums.EntityType;
import com.minhphu.mproute.entity.enums.FailureReason;
import com.minhphu.mproute.entity.enums.NotificationSendStatus;
import com.minhphu.mproute.entity.enums.OrderStatus;
import com.minhphu.mproute.entity.enums.PaymentStatus;
import com.minhphu.mproute.entity.enums.Role;
import com.minhphu.mproute.entity.enums.RouteStatus;
import com.minhphu.mproute.entity.enums.StopStatus;
import com.minhphu.mproute.entity.enums.VehicleStatus;
import com.minhphu.mproute.repository.DriverRepository;
import com.minhphu.mproute.repository.NotificationRepository;
import com.minhphu.mproute.repository.OrderRepository;
import com.minhphu.mproute.repository.RouteRepository;
import com.minhphu.mproute.repository.RouteStopRepository;
import com.minhphu.mproute.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Nghiep vu cua man hinh tai xe — SCR-12 (CN-05-01 -> CN-05-05).
 *
 * BR05-01 LA DIEU QUAN TRONG NHAT CUA LOP NAY: tai xe chi duoc thay tuyen CUA CHINH MINH,
 * trong NGAY HOM NAY — hoac tuyen ngay truoc minh chay do chua xong (xem currentRouteOf).
 * Phep loc do nam o day, tang service — khong phai o giao dien.
 * Man hinh tai xe khong co o nhap ma tuyen, nhung hoi dong se go thang dia chi
 * /driver/my-route/... voi id tuyen cua nguoi khac de thu, va luc do chi tang service moi
 * chan duoc (CBR-15).
 *
 * Cach chan: KHONG BAO GIO nhan routeId tu ben ngoai roi di tim tuyen do. Luon di theo chieu
 * nguoc lai — tu tai khoan dang dang nhap tim ra tai xe, tu tai xe tim ra tuyen cua chinh tai
 * xe do. Nho vay khong co duong nao de tro toi tuyen cua nguoi khac, ke ca khi doan dung id.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class DeliveryService {

    /*
     * Tuyen o cac trang thai nay moi hien ra cho tai xe. Tuyen DRAFT co y bi loai:
     * ke hoach chua chot thi dieu phoi vien con chay lai thuat toan duoc, tai xe ma
     * nhin thay roi di giao truoc la giao theo mot ke hoach sap bi xoa.
     */
    private static final List<RouteStatus> VISIBLE_TO_DRIVER = List.of(
            RouteStatus.CONFIRMED, RouteStatus.IN_PROGRESS,
            RouteStatus.INCIDENT, RouteStatus.COMPLETED);

    private static final DateTimeFormatter DAY_MONTH_YEAR = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final RouteRepository routeRepository;
    private final RouteStopRepository routeStopRepository;
    private final DriverRepository driverRepository;
    private final OrderRepository orderRepository;
    private final UserRepository userRepository;
    private final NotificationRepository notificationRepository;
    private final StatusHistoryService statusHistoryService;
    private final OrderService orderService;
    private final StockService stockService;
    private final VehicleService vehicleService;
    private final RoutingService routingService;

    /** Ho so tai xe cua tai khoan dang dang nhap. Rong khi tai khoan chua duoc gan tai xe nao. */
    @Transactional(readOnly = true)
    public Optional<Driver> driverOf(Long userId) {
        return driverRepository.findByUserId(userId);
    }

    /**
     * CN-05-01 — tuyen tai xe dang dang nhap phai lam BAY GIO.
     *
     * Thu tu uu tien, tu tren xuong:
     *   1. Tuyen hom nay dang ngoai duong (IN_PROGRESS, INCIDENT): xe dang chay thi khong cat ngang.
     *   2. Tuyen NGAY TRUOC con IN_PROGRESS — tai xe chua bam xong diem cuoi thi da qua ngay.
     *      Khong hien no ra day thi khong con ai dong duoc tuyen do: don treo "Dang giao", hang
     *      khong hoan kho, va xe ket "Dang chay" mai vi releaseIfIdle thay tuyen do con ngoai
     *      duong. Tai xe lam not bang chinh cac nut da co (da giao, that bai, hoan), diem cuoi
     *      xong thi tuyen tu hoan thanh va xe duoc nha (finishRouteIfDone).
     *      Phai xong no moi toi tuyen hom nay: hang hom qua chua co ket qua thi chua chat hang moi.
     *   3. Nhu truoc day: tuyen hom nay chua xong, het thi tuyen xong gan nhat.
     *
     * Muc 2 chi lay IN_PROGRESS, khong lay INCIDENT: tuyen co su co dang cho dieu phoi vien chon
     * phuong an (qua ngay thi chi con hoan), tai xe khong bam duoc gi tren do, hien ra chi che
     * mat tuyen hom nay.
     *
     * Van di dung chieu BR05-01: tu tai khoan ra tai xe, tu tai xe ra tuyen, khong nhan routeId.
     *
     * Ngay lay tu dong ho cua UNG DUNG chu khong phai cua MySQL: may chu CSDL cua may nay chay
     * trong WSL nen dong ho la UTC, lech 7 tieng, dung CURDATE() thi tu 0h den 7h sang se ra
     * ngay hom truoc va tai xe mo dien thoai ra khong thay tuyen dau.
     */
    @Transactional(readOnly = true)
    public Optional<Route> currentRouteOf(Long userId) {
        return driverOf(userId).flatMap(driver -> currentRouteOfDriver(driver.getId(), LocalDate.now()));
    }

    private Optional<Route> currentRouteOfDriver(Long driverId, LocalDate today) {
        List<Route> todayRoutes = routeRepository.findByDriverIdAndDeliveryDate(driverId, today).stream()
                .filter(route -> VISIBLE_TO_DRIVER.contains(route.getStatus()))
                .toList();

        Optional<Route> onTheRoadToday = todayRoutes.stream()
                .filter(route -> route.getStatus() == RouteStatus.IN_PROGRESS
                        || route.getStatus() == RouteStatus.INCIDENT)
                .findFirst();

        return onTheRoadToday
                .or(() -> routeRepository.findFirstByDriverIdAndStatusAndDeliveryDateBeforeOrderByDeliveryDateAsc(
                        driverId, RouteStatus.IN_PROGRESS, today))
                .or(() -> pickTodayRoute(todayRoutes));
    }

    /**
     * Tai xe chay duoc nhieu chuyen mot ngay (CBR-06, docs/09 muc B7), nhung moi luc chi co
     * mot chuyen chua xong. Chuyen chua xong luon dung truoc: lay dai mot tuyen bat ky thi tai
     * xe co the mo ra thay tong ket chuyen sang ma khong thay chuyen chieu de bam nhan hang.
     * Het chuyen thi hien chuyen xong gan nhat de tai xe xem tong ket.
     */
    private Optional<Route> pickTodayRoute(List<Route> todayRoutes) {
        return todayRoutes.stream()
                .filter(route -> route.getStatus() != RouteStatus.COMPLETED)
                .findFirst()
                .or(() -> todayRoutes.stream().max(Comparator.comparing(Route::getCompletedAt,
                        Comparator.nullsFirst(Comparator.naturalOrder()))));
    }

    /**
     * CN-05-02 — tai xe xac nhan da nhan hang, tuyen chuyen sang IN_PROGRESS (BR05-03).
     *
     * Truoc khi bam nut nay thi khong cap nhat duoc diem giao nao. Cai chot do co ich that:
     * no phan biet "tuyen da len ke hoach" voi "xe da roi kho", va thoi diem departed_at chinh
     * la moc de doi chieu voi ETA khi tinh do chinh xac cua mo hinh o chuong 4.
     *
     * @param userId tai khoan dang dang nhap — tuyen phai thuoc ve chinh nguoi nay (BR05-01)
     */
    @Transactional
    public Route confirmPickup(Long userId) {
        Route route = currentRouteOf(userId).orElseThrow(() ->
                new IllegalStateException("Hôm nay bạn chưa được giao tuyến nào."));

        if (route.getStatus() == RouteStatus.IN_PROGRESS) {
            throw new IllegalStateException("Bạn đã xác nhận nhận hàng cho tuyến này rồi.");
        }
        if (route.getStatus() != RouteStatus.CONFIRMED) {
            throw new IllegalStateException(String.format(
                    "Tuyến đang ở trạng thái \"%s\" nên không xác nhận nhận hàng được.",
                    route.getStatus().getDisplayName()));
        }

        /*
         * Mot xe nhan duoc tuyen cua nhieu ngay, nen tuyen ngay mai da chot co the dang giu mot
         * chiec xe vua hong hom nay (BR06-14). Cho tai xe cho hang len chiec xe do la mat ca
         * ngay giao. Dieu phoi vien phai huy tuyen roi phan lai bang xe khac, hoac doi xe sua xong.
         */
        Vehicle vehicle = route.getVehicle();
        if (vehicle.getStatus() == VehicleStatus.MAINTENANCE) {
            throw new IllegalStateException(String.format(
                    "Xe %s đang bảo trì nên chưa nhận hàng được. Vui lòng liên hệ điều phối viên.",
                    vehicle.getLicensePlate()));
        }

        route.setStatus(RouteStatus.IN_PROGRESS);
        route.setDepartedAt(LocalDateTime.now());
        routeRepository.save(route);

        /*
         * ETA luc chot tinh tu gio xuat phat KE HOACH. Xe roi kho muon hon (chuyen thu hai trong
         * ngay, tai xe den tre) thi moi diem phia sau muon theo, nen tinh lai bang dung ham cua
         * thuat toan voi moc la gio roi kho that — trang /track va man tai xe doc ngay gio moi.
         */
        routingService.recalculate(List.of(route));

        // Xe roi kho tu luc nay, khong phai tu luc chot ke hoach (docs/09 muc B6)
        vehicleService.markOnTheRoad(vehicle);

        statusHistoryService.recordChange(EntityType.ROUTE, route.getId(),
                RouteStatus.CONFIRMED.name(), RouteStatus.IN_PROGRESS.name(),
                userId, "Tai xe xac nhan nhan hang");

        /*
         * Hang da len xe thi don chuyen sang DELIVERING — dung luong trang thai o docs/01:
         * ROUTED -> DELIVERING -> DELIVERED. Bo qua chang nay thi trang tra cuu cong khai
         * khong bao gio biet don dang tren duong, ma do chinh la luc khach hay goi den hoi
         * nhat, va cung la luc duy nhat duoc phep hien ten va SDT tai xe (BR07-05).
         */
        for (RouteStop stop : route.getStops()) {
            Order order = stop.getOrder();
            if (order.getStatus() == OrderStatus.ROUTED) {
                order.setStatus(OrderStatus.DELIVERING);
                orderRepository.save(order);
                statusHistoryService.recordChange(EntityType.ORDER, order.getId(),
                        OrderStatus.ROUTED.name(), OrderStatus.DELIVERING.name(),
                        userId, "Tai xe da nhan hang, dang tren duong giao");
            }
        }
        markNextStopAsInProgress(route);

        log.info("Tuyen {} chuyen sang IN_PROGRESS luc {}", route.getCode(), route.getDepartedAt());
        return route;
    }

    /**
     * CN-05-03, BR05-04, BR05-05 — diem tai xe phai xu ly NGAY BAY GIO.
     *
     * Dung diem CHUA KET THUC dau tien theo thu tu sequence. Chi co dung mot diem duoc lam noi
     * bat tren man hinh, va tai xe khong duoc nhay coc sang diem sau — quy tac do khien man hinh
     * chi con mot viec de lam tai mot thoi diem, dung voi hoan canh dang ngoi tren xe.
     *
     * Tra ve rong khi moi diem da xong, hoac khi tuyen chua duoc xac nhan nhan hang (BR05-03).
     */
    public Optional<RouteStop> currentStopOf(Route route) {
        if (route == null || route.getStatus() != RouteStatus.IN_PROGRESS) {
            return Optional.empty();
        }
        return route.getStops().stream()
                .filter(stop -> stop.getStatus() == StopStatus.PENDING
                        || stop.getStatus() == StopStatus.DELIVERING)
                .findFirst();
    }

    /** So diem da co ket qua cuoi cung, de hien thanh tien do "1 / 3 diem". */
    public long finishedStopCount(Route route) {
        if (route == null) {
            return 0;
        }
        return route.getStops().stream()
                .filter(stop -> stop.getStatus() != StopStatus.PENDING
                        && stop.getStatus() != StopStatus.DELIVERING)
                .count();
    }

    // ==================== CN-05-06 -> CN-05-10 cap nhat ket qua giao ====================

    /**
     * CN-05-06, CN-05-07 — tai xe bam "Da giao".
     *
     * Bam "Da giao xong" nghia la da thu DU so phai thu (docs/09 muc A11). Truoc day tai xe
     * phai go lai so tien thuc thu, nhung o do gan nhu luc nao cung bang so phai thu, chi
     * them mot buoc cho nguoi dang dung truoc cua hang. Khach tra thieu thi tai xe bao dieu
     * phoi ngoai he thong, nhu luc chua co phan mem.
     *
     * Van ghi collected_amount cho tung diem: tong ket cuoi tuyen va doi soat quy cong tu
     * cot nay, khong cong tu don.
     *
     * @param latitude, longitude toa do luc bam nut, null neu trinh duyet khong cho (BR05-08)
     */
    @Transactional
    public RouteStop markDelivered(Long userId, Long stopId, Double latitude, Double longitude) {

        RouteStop stop = requireCurrentStop(userId, stopId);
        Order order = stop.getOrder();
        stop.setCollectedAmount(order.getAmountToCollect());

        stop.setStatus(StopStatus.DELIVERED);
        recordArrival(stop, latitude, longitude);

        String previousStatus = order.getStatus().name();
        order.setStatus(OrderStatus.DELIVERED);
        order.setPaymentStatus(paymentStatusAfterDelivery(order));
        orderRepository.save(order);
        statusHistoryService.recordChange(EntityType.ORDER, order.getId(),
                previousStatus, OrderStatus.DELIVERED.name(), userId, "Tai xe giao thanh cong");

        markNextStopAsInProgress(stop.getRoute());
        // Cac diem con lai tinh lai gio tu luc nay, khong giu gio tinh tu luc roi kho
        routingService.refreshRemainingEta(stop.getRoute());
        finishRouteIfDone(stop.getRoute(), userId);
        return stop;
    }

    /**
     * Trang thai thanh toan sau khi giao thanh cong.
     *
     * CREDIT thanh DEBT chu khong phai PAID (BR05-14): hang da giao nhung tien thi ghi so,
     * de nguyen UNPAID thi khong phan biet duoc voi don chua giao, ma dat PAID thi bao cao
     * cong no bang 0 trong khi thuc te khach dang no.
     */
    private PaymentStatus paymentStatusAfterDelivery(Order order) {
        return switch (order.getPaymentMethod()) {
            case CREDIT -> PaymentStatus.DEBT;
            case CASH, PREPAID -> PaymentStatus.PAID;
        };
    }

    /**
     * CN-05-08 — giao that bai (BR05-06).
     *
     * Bat buoc chon ly do tu danh sach chu khong cho go tu do: bao cao RPT-02 gom nhom theo
     * ly do, ma go tu do thi khong gom duoc. Rieng OTHER thi bat nhap mo ta, neu khong chon
     * OTHER thanh cai thung rac ma khong ai biet ben trong la gi.
     */
    @Transactional
    public RouteStop markFailed(Long userId, Long stopId, FailureReason reason, String note,
                                Double latitude, Double longitude) {

        RouteStop stop = requireCurrentStop(userId, stopId);

        if (reason == null) {
            throw new IllegalArgumentException("Bắt buộc chọn lý do giao thất bại.");
        }
        if (reason == FailureReason.OTHER && (note == null || note.isBlank())) {
            throw new IllegalArgumentException("Chọn lý do \"Khác\" thì bắt buộc mô tả cụ thể.");
        }

        Order order = stop.getOrder();
        stop.setStatus(StopStatus.FAILED);
        stop.setFailureReason(reason);
        stop.setFailureNote(blankToNull(note));
        recordArrival(stop, latitude, longitude);

        // BR05-13: don that bai thi tien van chua thu, giu nguyen UNPAID
        String previousStatus = order.getStatus().name();
        order.setStatus(OrderStatus.FAILED);
        order.setPaymentStatus(PaymentStatus.UNPAID);
        orderRepository.save(order);
        statusHistoryService.recordChange(EntityType.ORDER, order.getId(),
                previousStatus, OrderStatus.FAILED.name(), userId,
                "Giao that bai: " + reason.getDisplayName());

        /*
         * Giao khong duoc thi hang theo xe ve kho, hoan lai phan con ranh.
         *
         * Khong hoan thi so ton cu tut dan sau moi lan giao that bai, va chi vai ngay
         * la he thong tuong het hang trong khi kho van day — loi am tham, chay van chay.
         */
        stockService.release(order, userId, "Giao that bai don " + order.getCode());

        // NTF-03 — dieu phoi phai biet ngay de con goi lai cho khach trong ngay
        notifyDispatchers("NTF-03", String.format("Đơn %s (%s) giao thất bại: %s.%s",
                order.getCode(), order.getCustomer().getName(), reason.getDisplayName(),
                (note == null || note.isBlank()) ? "" : " " + note.trim()));

        markNextStopAsInProgress(stop.getRoute());
        // Giao hut cung la mot diem da xong: xe roi cho nay tu luc bam nut
        routingService.refreshRemainingEta(stop.getRoute());
        finishRouteIfDone(stop.getRoute(), userId);
        return stop;
    }

    /**
     * CN-05-09 — hoan sang ngay khac (BR05-07).
     *
     * Don cu chuyen POSTPONED va TAO MOT DON MOI o ngay giao moi chu khong doi ngay cua don
     * cu. Ly do: doi ngay thi mat dau vet lan giao hut — bao cao RPT-02 khong con thay lan
     * hoan nao, va diem dung cua tuyen hom nay tro toi mot don co ngay giao khac han.
     * Don moi vao thang APPROVED vi don goc da duoc duyet roi, bat duyet lai la thua.
     */
    @Transactional
    public RouteStop postpone(Long userId, Long stopId, LocalDate newDeliveryDate, String note,
                              Double latitude, Double longitude) {

        RouteStop stop = requireCurrentStop(userId, stopId);

        if (newDeliveryDate == null) {
            throw new IllegalArgumentException("Bắt buộc chọn ngày giao mới.");
        }
        if (newDeliveryDate.isBefore(LocalDate.now())) {
            throw new IllegalArgumentException("Ngày giao mới không được là ngày trong quá khứ.");
        }

        stop.setFailureNote(blankToNull(note));
        recordArrival(stop, latitude, longitude);
        movePostponed(stop, newDeliveryDate, userId);

        markNextStopAsInProgress(stop.getRoute());
        routingService.refreshRemainingEta(stop.getRoute());
        finishRouteIfDone(stop.getRoute(), userId);
        return stop;
    }

    /**
     * Hoan mot diem dung khi XU LY SU CO chu khong phai khi tai xe bam nut (CN-06-09).
     *
     * Khac duong vao cua CN-05-09 o dung mot cho: khong kiem "dung diem dang toi luot" nua.
     * Luc xu ly su co thi ca mot loat diem con lai cung bi hoan mot the, va nguoi bam nut la
     * dieu phoi vien chu khong phai tai xe dang dung truoc cua hang.
     *
     * Van di qua CUNG mot ham movePostponed nen don van sang POSTPONED, van duoc tao lai o
     * ngay moi, va van co dong lich su y het — hai duong hoan khong bao gio lech nhau duoc.
     */
    @Transactional
    public void postponeFromIncident(RouteStop stop, LocalDate newDeliveryDate, Long userId) {
        stop.setActualArrival(LocalDateTime.now());
        movePostponed(stop, newDeliveryDate, userId);
    }

    /** Phan loi cua viec hoan mot diem: don cu sang POSTPONED, sinh don moi o ngay moi. */
    private void movePostponed(RouteStop stop, LocalDate newDeliveryDate, Long userId) {
        Order order = stop.getOrder();
        stop.setStatus(StopStatus.POSTPONED);
        routeStopRepository.save(stop);

        // BR05-13: hoan thi tien cung chua thu
        String previousStatus = order.getStatus().name();
        order.setStatus(OrderStatus.POSTPONED);
        order.setPaymentStatus(PaymentStatus.UNPAID);
        orderRepository.save(order);
        statusHistoryService.recordChange(EntityType.ORDER, order.getId(),
                previousStatus, OrderStatus.POSTPONED.name(), userId,
                "Hoan sang ngay " + newDeliveryDate);

        /*
         * Hoan hang cua don cu ve kho TRUOC khi tao don moi.
         *
         * Thu tu quan trong: don moi duoc tao thang o trang thai APPROVED nen no se tru
         * kho ngay. Neu tru truoc khi hoan thi dung so hang nay bi doi hai lan, va don
         * hoan se bi chan oan vi "khong du hang" trong khi hang chinh la cua no.
         *
         * Hoan roi tru lai dung bang nhau nen so ton cuoi cung khong doi — nhung so kho
         * ghi lai ca hai buoc, nen van doc ra duoc la hang da ve kho roi di lai.
         */
        stockService.release(order, userId, "Hoan don " + order.getCode());

        Order reissued = reissueForNewDate(order, newDeliveryDate, userId);

        notifyDispatchers("NTF-06", String.format(
                "Đơn %s (%s) được hoãn sang ngày %s, đã tạo lại thành đơn %s.",
                order.getCode(), order.getCustomer().getName(),
                newDeliveryDate.format(DAY_MONTH_YEAR), reissued.getCode()));
    }

    /** Tao lai don o ngay giao moi, chep nguyen chi tiet hang cua don cu. */
    private Order reissueForNewDate(Order source, LocalDate newDeliveryDate, Long userId) {
        Order copy = new Order();
        copy.setCode(orderService.generateOrderCode(newDeliveryDate));
        copy.setCustomer(source.getCustomer());
        copy.setDeliveryDate(newDeliveryDate);
        copy.setDeliveryAddress(source.getDeliveryAddress());
        copy.setLatitude(source.getLatitude());
        copy.setLongitude(source.getLongitude());
        copy.setPaymentMethod(source.getPaymentMethod());
        copy.setPaymentStatus(PaymentStatus.UNPAID);
        copy.setStatus(OrderStatus.APPROVED);
        copy.setNote(source.getNote());
        copy.setTotalWeight(source.getTotalWeight());
        copy.setTotalVolume(source.getTotalVolume());
        copy.setTotalAmount(source.getTotalAmount());
        copy.setAmountToCollect(source.getAmountToCollect());
        // Don tao lai van la don cua khach da bi hoan, phai mang theo uu tien (BR03-14)
        copy.setPostponeCount(source.getPostponeCount() + 1);

        for (OrderItem line : source.getItems()) {
            OrderItem lineCopy = new OrderItem();
            lineCopy.setProduct(line.getProduct());
            lineCopy.setBoxCount(line.getBoxCount());
            lineCopy.setLineWeight(line.getLineWeight());
            lineCopy.setLineVolume(line.getLineVolume());
            lineCopy.setUnitPrice(line.getUnitPrice());
            lineCopy.setLineTotal(line.getLineTotal());
            copy.addItem(lineCopy);
        }

        Order saved = orderRepository.save(copy);

        /*
         * Don moi vao thang APPROVED (khong qua approveOrder) nen phai tu tru kho o day.
         *
         * Khong the thieu hang: don cu vua hoan dung so thung nay ve kho ngay truoc do
         * trong movePostponed. Van kiem va nem loi thay vi bo qua — thieu hang o day
         * nghia la thu tu hoan/tru da bi dao, va do la loi phai biet ngay.
         */
        stockService.commit(saved, userId).ifPresent(shortage -> {
            throw new IllegalStateException(
                    "Tạo lại đơn hoãn nhưng không đủ hàng, nhẽ ra không thể xảy ra: " + shortage);
        });

        statusHistoryService.recordChange(EntityType.ORDER, saved.getId(),
                null, OrderStatus.APPROVED.name(), userId,
                "Tao lai tu don hoan " + source.getCode());
        return saved;
    }

    /**
     * CN-05-10, BR05-09 — diem cuoi cung co ket qua thi tuyen tu hoan thanh.
     *
     * Tra xe ve AVAILABLE ngay tai day. Quen buoc nay thi chiec xe do bi khoa vinh vien:
     * khong con tuyen nao dang giu no, ma man hinh phan tuyen chi liet ke xe AVAILABLE nen
     * hom sau khong ai dua no vao ke hoach duoc nua.
     */
    /**
     * Danh dau diem ke tiep la DELIVERING — diem tai xe dang tren duong toi.
     *
     * Nho co trang thai nay ma trang tra cuu phan biet duoc "don da len xe" voi "xe dang toi
     * cho toi": chi diem dang DELIVERING moi la diem sap den. Khong co no thi ca ba diem cua
     * tuyen trong giong het nhau tu ben ngoai nhin vao.
     */
    private void markNextStopAsInProgress(Route route) {
        for (RouteStop stop : route.getStops()) {
            if (stop.getStatus() == StopStatus.DELIVERING) {
                return;   // da co diem dang xu ly roi
            }
            if (stop.getStatus() == StopStatus.PENDING) {
                stop.setStatus(StopStatus.DELIVERING);
                routeStopRepository.save(stop);
                return;
            }
        }
    }

    private void finishRouteIfDone(Route route, Long userId) {
        boolean stillWorking = route.getStops().stream()
                .anyMatch(stop -> stop.getStatus() == StopStatus.PENDING
                        || stop.getStatus() == StopStatus.DELIVERING);
        if (stillWorking) {
            return;
        }

        route.setStatus(RouteStatus.COMPLETED);
        route.setCompletedAt(LocalDateTime.now());
        routeRepository.save(route);
        statusHistoryService.recordChange(EntityType.ROUTE, route.getId(),
                RouteStatus.IN_PROGRESS.name(), RouteStatus.COMPLETED.name(), userId,
                "Diem cuoi da co ket qua");

        // Ve kho thi xe het "Dang chay" — tru khi no con mot tuyen khac dang ngoai duong
        vehicleService.releaseIfIdle(route);

        log.info("Tuyen {} hoan thanh luc {}, xe {} ve kho",
                route.getCode(), route.getCompletedAt(), route.getVehicle().getLicensePlate());
    }

    /** Mot dong trong lich su: tuyen da chay kem con so ket qua cua no (CN-05-11). */
    public record RouteHistoryEntry(Route route, RouteSummary summary) {}

    /**
     * CN-05-11 — cac tuyen tai xe da chay nhung ngay truoc.
     *
     * Di theo dung chieu cua BR05-01 giong moi duong khac cua man hinh tai xe: tu tai khoan
     * dang dang nhap ra ho so tai xe roi moi ra danh sach tuyen. Khong nhan driverId tu ben
     * ngoai, nen khong co cach nao xem duoc lich su cua nguoi khac.
     *
     * "Ngay truoc" tinh theo dong ho ung dung, khong dung CURDATE() — cung ly do nhu
     * currentRouteOf(): MySQL o may nay chay trong WSL nen dong ho lech 7 tieng.
     */
    @Transactional(readOnly = true)
    public List<RouteHistoryEntry> historyOf(Long userId) {
        Optional<Driver> driver = driverOf(userId);
        if (driver.isEmpty()) {
            return List.of();
        }

        List<RouteHistoryEntry> history = new ArrayList<>();
        for (Route route : routeRepository.findHistoryOfDriver(driver.get().getId(), LocalDate.now())) {
            history.add(new RouteHistoryEntry(route, summaryOf(route)));
        }
        return history;
    }

    /** Tong ket mot tuyen da chay xong, hien ra man hinh cuoi ngay (CN-05-10). */
    public record RouteSummary(long deliveredCount,
                               long failedCount,
                               long postponedCount,
                               BigDecimal collectedAmount) {}

    /**
     * Con so cuoi ngay cua tai xe.
     *
     * Tong tien thu cong tu tung diem dung chu khong cong tu don hang: so tren diem dung la
     * so tai xe THUC SU thu duoc, con so tren don la so PHAI thu. Hai so nay lech nhau chinh
     * la truong hop BR05-12, va cuoi ngay doi soat quy thi phai lay so thuc thu.
     */
    public RouteSummary summaryOf(Route route) {
        if (route == null) {
            return new RouteSummary(0, 0, 0, BigDecimal.ZERO);
        }

        BigDecimal collected = BigDecimal.ZERO;
        for (RouteStop stop : route.getStops()) {
            if (stop.getStatus() == StopStatus.DELIVERED && stop.getCollectedAmount() != null) {
                collected = collected.add(stop.getCollectedAmount());
            }
        }

        return new RouteSummary(
                countByStatus(route, StopStatus.DELIVERED),
                countByStatus(route, StopStatus.FAILED),
                countByStatus(route, StopStatus.POSTPONED),
                collected);
    }

    private long countByStatus(Route route, StopStatus status) {
        return route.getStops().stream().filter(stop -> stop.getStatus() == status).count();
    }

    // ==================== Ham rieng ====================

    /**
     * Lay diem dung ma tai xe DUOC PHEP cap nhat ngay bay gio.
     *
     * Gom ba phep kiem trong mot cho, va ca ba deu bat buoc phai o tang service:
     *   1. tuyen phai thuoc ve chinh tai xe dang dang nhap (BR05-01)
     *   2. tuyen phai dang IN_PROGRESS, tuc da bam nhan hang (BR05-03)
     *   3. diem gui len phai DUNG la diem dang toi luot — khong nhay coc (BR05-05)
     *
     * Phep kiem thu ba la thu de bi bo qua nhat vi giao dien chi hien nut o dung mot diem.
     * Nhung gui thang stopId cua diem thu ba len thi van phai bi tu choi: khong co no thi
     * tai xe bam nham mot cai la thu tu giao loan, ma tuyen lai duoc toi uu theo dung thu tu do.
     */
    private RouteStop requireCurrentStop(Long userId, Long stopId) {
        Route route = currentRouteOf(userId).orElseThrow(() ->
                new IllegalStateException("Hôm nay bạn chưa được giao tuyến nào."));

        if (route.getStatus() != RouteStatus.IN_PROGRESS) {
            throw new IllegalStateException(
                    "Bạn phải bấm \"Xác nhận đã nhận hàng\" trước khi cập nhật điểm giao.");
        }

        RouteStop current = currentStopOf(route).orElseThrow(() ->
                new IllegalStateException("Tuyến này đã cập nhật xong mọi điểm giao."));

        if (!current.getId().equals(stopId)) {
            throw new IllegalStateException(String.format(
                    "Phải cập nhật theo đúng thứ tự. Điểm đang tới lượt là điểm %d — %s.",
                    current.getSequence(), current.getOrder().getCustomer().getName()));
        }
        return current;
    }

    /**
     * Ghi thoi diem va toa do luc tai xe bam nut (BR05-08).
     *
     * Toa do co the null va do la truong hop BINH THUONG: trinh duyet co the tu choi quyen
     * vi tri, hoac dien thoai dang trong ham. Khong duoc vi thieu toa do ma chan viec cap
     * nhat — tai xe van dang dung truoc cua hang va van phai bao ket qua ve.
     */
    private void recordArrival(RouteStop stop, Double latitude, Double longitude) {
        stop.setActualArrival(LocalDateTime.now());
        stop.setUpdatedLatitude(latitude);
        stop.setUpdatedLongitude(longitude);
        routeStopRepository.save(stop);
    }

    /** Gui thong bao trong he thong cho moi dieu phoi vien. */
    private void notifyDispatchers(String eventCode, String content) {
        for (User dispatcher : userRepository.findByRoleOrderByUsernameAsc(Role.DISPATCHER)) {
            Notification notification = new Notification();
            notification.setRecipient(dispatcher);
            notification.setEventCode(eventCode);
            notification.setContent(content);
            notification.setLink("/tracking");
            notification.setSendStatus(NotificationSendStatus.SENT);
            notificationRepository.save(notification);
        }
    }

    private String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }

    /**
     * Quang duong con lai cua tuyen, met — cong cac chang cua nhung diem chua giao xong,
     * VA chang cuoi tu diem cuoi ve kho (CBR-01).
     *
     * Chang ve kho phai cong vao: tai xe con phai chay ve kho tra tien va do xe, do la quang
     * duong that ma anh ta con phai di. Lay tong tuyen tru di cac chang da di xong thi ra dung
     * so nay ma khong phai tra lai ma tran khoang cach.
     */
    public double remainingMeters(Route route) {
        if (route == null) {
            return 0;
        }

        double finishedLegs = route.getStops().stream()
                .filter(stop -> stop.getStatus() != StopStatus.PENDING
                        && stop.getStatus() != StopStatus.DELIVERING)
                .mapToDouble(RouteStop::getLegDistance)
                .sum();

        return Math.max(route.getTotalDistance() - finishedLegs, 0);
    }
}
