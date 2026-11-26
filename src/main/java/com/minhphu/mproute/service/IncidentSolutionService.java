package com.minhphu.mproute.service;

import com.minhphu.mproute.entity.Incident;
import com.minhphu.mproute.entity.Order;
import com.minhphu.mproute.entity.Route;
import com.minhphu.mproute.entity.RouteStop;
import com.minhphu.mproute.entity.Vehicle;
import com.minhphu.mproute.entity.enums.RouteStatus;
import com.minhphu.mproute.entity.enums.SolutionType;
import com.minhphu.mproute.entity.enums.StopStatus;
import com.minhphu.mproute.entity.enums.VehicleStatus;
import com.minhphu.mproute.repository.RouteRepository;
import com.minhphu.mproute.repository.VehicleRepository;
import com.minhphu.mproute.service.optimization.DistanceMatrixService;
import com.minhphu.mproute.service.optimization.EtaCalculator;
import com.minhphu.mproute.service.optimization.OptimizationPoint;
import com.minhphu.mproute.service.optimization.OptimizationRoute;
import com.minhphu.mproute.service.optimization.OptimizationVehicle;
import com.minhphu.mproute.service.optimization.heuristic.CheapestInsertion;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Sinh ba nhom phuong an xu ly su co, xep theo km phat sinh (CN-06-07 -> CN-06-10).
 *
 * Phuong an B hien dang TAT bang cong tac INSERT_INTO_OTHER_ROUTE_ENABLED (docs/09 muc A14):
 * man su co chi hien A va C. Code cua B van giu nguyen ben duoi.
 *
 * KM PHAT SINH LA THUOC DO DUY NHAT DUNG DE XEP HANG, va no phai duoc tinh giong nhau cho ca
 * ba phuong an, neu khong thi bang xep hang vo nghia. Dinh nghia thong nhat o day:
 *
 *     km phat sinh = so met he thong phai chay THEM so voi truong hop khong co su co
 *
 * Voi phuong an A do la ca chuyen cua xe cuu ho (kho -> diem su co -> cac diem con lai -> kho).
 * Voi phuong an B do la doan xe nhan ghe diem su co sang hang, quay lai lo trinh, cong chi phi
 * chen cac diem vao tuyen cua no. Ca hai deu gom doan TOI diem su co, vi hang dang nam o do —
 * thieu o mot ben thi ben do luon duoc xep len tren mot cach sai. Voi phuong an C thi bang 0,
 * nhung C VAN LUON XEP CUOI (BR06-08, BR06-11): hoan la khong ai phai chay them met nao, nhung
 * doi lai khach khong nhan duoc hang hom nay — mot cai gia khong do bang km duoc.
 *
 * MOI CON SO O DAY DEU TU MOT MA TRAN CHUNG, nap mot lan cho toan bo diem lien quan. Moi phuong
 * an mot ma tran rieng thi khong so sanh duoc voi nhau, ma bang xep hang lai chinh la san pham
 * cua lop nay.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class IncidentSolutionService {

    /**
     * Cong tac phuong an B (chen vao tuyen khac dang chay). Dang TAT (docs/09 muc A14): man su co
     * chi con A va C, toi da hai phuong an.
     *
     * Tat bang cong tac chu khong xoa code: B dung chung ma tran, ham ETA va bang xep hang voi A,
     * go ra la phai sua lan vao nhung cho do. Doi thanh true la bat lai nguyen ven, kem test
     * cua CheapestInsertion van chay.
     */
    public static final boolean INSERT_INTO_OTHER_ROUTE_ENABLED = false;

    /** Chi so quy uoc trong ma tran dung rieng cho bai toan su co. */
    private static final int DEPOT_INDEX = 0;
    private static final int INCIDENT_INDEX = 1;

    /*
     * Chuoi hien ra man hinh phai theo quy uoc tieng Viet: dau phay thap phan, dau cham hang
     * nghin (docs/05). Locale.ROOT se ra "1000 kg / 7.0 m3" — dung cu phap Java nhung sai quy
     * uoc hien thi, va nhin canh cac con so khac tren cung man hinh la thay lech ngay.
     */
    private static final Locale VIETNAMESE = Locale.of("vi", "VN");

    private final RouteRepository routeRepository;
    private final VehicleRepository vehicleRepository;
    private final DistanceMatrixService distanceMatrixService;
    private final SystemParameterService systemParameterService;
    private final VehicleService vehicleService;

    /** Gio du kien moi cua mot khach, de hien trong tung phuong an (BR06-10). */
    public record StopEta(String customerName, String orderCode, LocalDateTime estimatedArrival) {}

    /**
     * Mot phuong an xu ly.
     *
     * @param targetVehicleId xe cuu ho, chi co o phuong an A
     * @param targetRouteId   tuyen nhan them diem, chi co o phuong an B
     * @param resourceNeeded  nguon luc phai huy dong, cau chu de dieu phoi vien can nhac (BR06-10)
     */
    public record SolutionOption(SolutionType type,
                                 String title,
                                 double extraDistanceMeters,
                                 String resourceNeeded,
                                 Long targetVehicleId,
                                 Long targetRouteId,
                                 List<StopEta> newEtas) {}

    /**
     * Sinh toan bo phuong an kha thi cho mot su co, da xep hang (BR06-05, BR06-09, BR06-10).
     *
     * CHI TRA VE PHUONG AN KHA THI. Phuong an vi pham suc chua bi loai ngay tai day chu khong
     * hien ra roi mo ra moi bao khong dung duoc — dieu phoi vien dang xu ly su co, khong co thoi
     * gian thu tung cai mot.
     */
    /*
     * KHONG dat readOnly = true du ham nay chi "doc" theo nghia nghiep vu: loadMatrix() co GHI
     * — no luu cac o khoang cach vua lay tu OSRM vao bang distance_matrix lam bo nho dem (CBR-12).
     * Dat readOnly thi MySQL tu choi thang cau INSERT do voi loi "Connection is read-only",
     * va man hinh su co tra ve 500 dung luc dang can no nhat.
     */
    @Transactional
    public List<SolutionOption> generateOptions(Incident incident) {
        Route brokenRoute = incident.getRoute();
        List<RouteStop> remainingStops = remainingStopsOf(brokenRoute);

        List<SolutionOption> options = new ArrayList<>();
        if (remainingStops.isEmpty()) {
            // Su co xay ra sau khi da giao het: khong con gi de cuu, chi con dong su co lai
            return options;
        }

        /*
         * Su co de qua dem chua xu ly thi chi con phuong an C.
         *
         * A va B deu tinh theo NGAY GIAO CUA TUYEN: xe va tai xe cuu ho chi can ranh ngay cu, nen
         * co the rut dung chiec xe dang co tuyen hom nay; tuyen sau cuu ho van mang ngay cu, nen
         * tai xe cuu ho mo dien thoai (chi thay tuyen hom nay) khong thay no, khong ai bam xong
         * duoc va xe cuu ho ket "Dang chay". Ngay giao da qua thi hoan la cach duy nhat con dung.
         * Tra ve som, truoc buoc dung ma tran: phuong an C khong can khoang cach nao.
         */
        if (isPastDeliveryDay(incident)) {
            options.add(buildPostponeOption(remainingStops));
            return options;
        }

        // Phuong an B dang tat thi khong can nap diem cua cac tuyen khac vao ma tran
        List<Route> candidateRoutes = INSERT_INTO_OTHER_ROUTE_ENABLED
                ? candidateRoutesFor(brokenRoute) : List.of();

        // Mot ma tran chung cho tat ca: kho, diem su co, diem con lai, va diem cua cac tuyen ung vien
        MatrixContext context = buildMatrix(incident, brokenRoute, remainingStops, candidateRoutes);

        buildRescueOption(remainingStops, context, brokenRoute.getDeliveryDate()).ifPresent(options::add);
        if (INSERT_INTO_OTHER_ROUTE_ENABLED) {
            options.addAll(buildInsertionOptions(remainingStops, candidateRoutes, context));
        }

        // BR06-05, BR06-10 — xep theo km phat sinh tang dan
        options.sort(Comparator.comparingDouble(SolutionOption::extraDistanceMeters));

        // BR06-08, BR06-11 — phuong an C luon hien va luon xep cuoi, ke ca khi km phat sinh la 0
        options.add(buildPostponeOption(remainingStops));
        return options;
    }

    /**
     * Ngay giao cua tuyen bi su co da qua chua — mot dinh nghia dung chung cho sinh phuong an,
     * ap dung phuong an va man hinh su co, de ba cho khong bao gio lech nhau.
     *
     * Ngay lay tu dong ho ung dung chu khong phai MySQL, cung ly do nhu DeliveryService.currentRouteOf.
     */
    public boolean isPastDeliveryDay(Incident incident) {
        return incident.getRoute().getDeliveryDate().isBefore(LocalDate.now());
    }

    // ==================== CN-06-07 phuong an A ====================

    /**
     * Dieu mot xe AVAILABLE tu kho ra sang hang roi chay not cac diem con lai (BR06-06).
     *
     *     km phat sinh = kho -> diem su co + diem su co -> cac diem con lai -> kho
     *
     * Ca chuyen deu la km phat sinh chu khong tru di phan tuyen cu: chiec xe hong da chay het
     * nhung km cua no roi, so met cua xe cuu ho la met chay THEM that su.
     */
    private java.util.Optional<SolutionOption> buildRescueOption(List<RouteStop> remainingStops,
                                                                 MatrixContext context,
                                                                 LocalDate incidentDate) {
        double neededWeight = 0;
        double neededVolume = 0;
        for (RouteStop stop : remainingStops) {
            neededWeight += stop.getOrder().getTotalWeight();
            neededVolume += stop.getOrder().getTotalVolume();
        }

        /*
         * Chon chiec NHO NHAT ma van du cho — khong dieu xe 1.5 tan di giao ba thung hang.
         * Cac xe khac deu cho ra cung mot con so km vi lo trinh giong het nhau, nen hien nhieu
         * dong giong nhau chi lam dieu phoi vien mat thoi gian doc.
         */
        Vehicle rescue = null;
        for (Vehicle vehicle : vehicleRepository.findByStatus(VehicleStatus.AVAILABLE)) {
            // Xe dang o kho nhung da co tuyen trong ngay su co thi khong rut ra duoc
            if (!vehicleService.isAtDepotAndFreeOn(vehicle, incidentDate)) {
                continue;
            }
            if (vehicle.getMaxWeight() < neededWeight || vehicle.getMaxVolume() < neededVolume) {
                continue;   // BR06-09: khong du suc chua thi loai khoi danh sach
            }
            if (rescue == null || vehicle.getMaxWeight() < rescue.getMaxWeight()) {
                rescue = vehicle;
            }
        }
        if (rescue == null) {
            return java.util.Optional.empty();
        }

        double[][] matrix = context.matrix();
        double extra = matrix[DEPOT_INDEX][INCIDENT_INDEX];

        int previous = INCIDENT_INDEX;
        for (RouteStop stop : remainingStops) {
            int current = context.indexOfOrder(stop.getOrder().getId());
            extra += matrix[previous][current];
            previous = current;
        }
        extra += matrix[previous][DEPOT_INDEX];   // chang cuoi ve kho (CBR-01)

        List<StopEta> etas = estimateEtas(remainingStops, context, INCIDENT_INDEX,
                transferDoneAt(context, DEPOT_INDEX));

        return java.util.Optional.of(new SolutionOption(
                SolutionType.A_RESCUE_VEHICLE,
                "Điều xe " + rescue.getLicensePlate() + " ra sang hàng",
                extra,
                String.format(VIETNAMESE, "Xe %s (%,.0f kg / %,.1f m³) và một tài xế rảnh",
                        rescue.getLicensePlate(), rescue.getMaxWeight(), rescue.getMaxVolume()),
                rescue.getId(),
                null,
                etas));
    }

    /*
     * Moc tinh ETA cua phuong an A va B: luc xe nhan hang SANG HANG XONG tai diem su co.
     *
     *     = BAY GIO + thoi gian chay tu cho xe dang dung toi diem su co + thoi gian sang hang
     *
     * Hang cua tuyen hong dang nam tren xe hong, nen xe nhan phai toi diem su co va chuyen hang
     * sang xong moi bat dau chang dau tien. Phuong an A xe xuat phat tu KHO, phuong an B tu diem
     * xe nhan vua giao xong.
     *
     * Thoi gian sang hang lay bang LOADING_TIME (thoi gian boc do mot cho dung): chua co tham so
     * rieng, va chuyen vai chuc thung tu xe nay sang xe kia cung co do lon nhu do hang o mot diem.
     * Cung mot cong thuc cho ca A va B de cot "Gio giao moi" cua hai phuong an so sanh duoc voi
     * nhau — mot ben cong thoi gian sang hang, mot ben khong thi ben kia luon trong som hon.
     *
     * Tach thanh ham rieng vi luc XEM TRUOC phuong an va luc AP DUNG phai ra cung mot gio:
     * dieu phoi vien chon phuong an theo con so tren man hinh, thu gui khach phai mang dung so do.
     */
    private LocalDateTime transferDoneAt(MatrixContext context, int fromIndex) {
        double toIncidentMinutes =
                (context.matrix()[fromIndex][INCIDENT_INDEX] / 1000.0) / context.speedKmh() * 60.0;
        return LocalDateTime.now().plusMinutes(Math.round(toIncidentMinutes) + context.loadingMinutes());
    }

    // ==================== CN-06-08 phuong an B ====================

    /**
     * Chen cac diem con lai vao mot tuyen khac dang chay, dung Cheapest Insertion (BR06-07).
     *
     * Xe nhan GHE DIEM SU CO SANG HANG truoc roi moi giao duoc cac diem do (docs/03 muc 10),
     * nen ca km phat sinh lan ETA deu tinh ca doan ghe nay — xem insertAll va transferDoneAt.
     *
     * PHAI CHEN DUOC HET thi phuong an moi kha thi. Chen duoc ba trong bon diem khong giup gi:
     * diem con lai van khong ai giao, ma dieu phoi vien lai tuong da xong.
     *
     * Suc chua con lai cua tuyen ung vien tinh theo CAC DIEM CHUA GIAO chu khong theo toan bo
     * tuyen: hang cua nhung diem da giao xong thi khong con tren xe nua.
     */
    private List<SolutionOption> buildInsertionOptions(List<RouteStop> remainingStops,
                                                       List<Route> candidateRoutes,
                                                       MatrixContext context) {
        List<SolutionOption> options = new ArrayList<>();

        for (Route candidate : candidateRoutes) {
            if (remainingStopsOf(candidate).isEmpty()) {
                continue;   // tuyen do cung sap xong, chen vao khong con y nghia
            }

            Insertion insertion = insertAll(candidate, remainingStops, context);
            if (insertion == null) {
                continue;   // BR06-09: khong du suc chua thi loai ca phuong an
            }

            /*
             * Moc tinh ETA la DIEM SU CO, luc sang hang xong. Xe nhan chay toi do tu VI TRI HIEN
             * TAI cua no, tuc diem vua giao xong; chua giao diem nao thi lay kho. Lay kho trong
             * moi truong hop la sai theo huong lac quan: xe da di duoc mot doan roi ma van tinh
             * nhu vua roi kho.
             */
            int currentIndex = currentPositionIndexOf(candidate, context);
            List<StopEta> etas = estimateEtasOfPoints(insertion.remainingPoints(), context,
                    INCIDENT_INDEX, transferDoneAt(context, currentIndex));

            String driverName = (candidate.getDriver() == null) ? "chưa có tài xế"
                    : candidate.getDriver().getFullName();

            options.add(new SolutionOption(
                    SolutionType.B_INSERT_OTHER_ROUTE,
                    "Chèn vào tuyến " + candidate.getCode() + " — " + candidate.getVehicle().getLicensePlate(),
                    insertion.extraDistance(),
                    String.format("Tuyến %s của %s ghé vị trí sự cố sang hàng rồi giao thêm %d điểm, "
                                    + "không cần huy động xe mới",
                            candidate.getCode(), driverName, remainingStops.size()),
                    null,
                    candidate.getId(),
                    etas));
        }
        return options;
    }

    /**
     * Ket qua chen het cac diem cua tuyen hong vao mot tuyen ung vien.
     *
     * @param route                  tuyen sau khi chen: [moc] -> diem su co -> cac diem chua giao
     *                               (xem insertAll)
     * @param firstRemainingPosition vi tri diem chua giao dau tien trong route, tuc ngay sau diem su co
     * @param extraDistance          so met xe nhan phai chay them: ghe diem su co sang hang, quay lai
     *                               lo trinh, va giao them cac diem nay
     */
    private record Insertion(OptimizationRoute route, int firstRemainingPosition, double extraDistance) {

        List<OptimizationPoint> remainingPoints() {
            List<OptimizationPoint> points = route.getPoints();
            return points.subList(firstRemainingPosition, points.size());
        }
    }

    /**
     * Chen lan luot cac diem con lai vao tuyen ung vien bang Cheapest Insertion (BR06-07).
     * Tra null khi khong chen duoc het (BR06-09).
     *
     * BUOC XEM TRUOC VA BUOC AP DUNG CUNG GOI HAM NAY. Hai lan chay, nhung cung mot ham tren
     * cung du lieu nen ra cung mot thu tu — thu tu tai xe chay that la thu tu dieu phoi vien
     * da thay luc chon.
     */
    private Insertion insertAll(Route candidate, List<RouteStop> stopsToInsert, MatrixContext context) {
        Vehicle vehicle = candidate.getVehicle();
        OptimizationRoute working = new OptimizationRoute(new OptimizationVehicle(
                vehicle.getId(), vehicle.getLicensePlate(),
                vehicle.getMaxWeight(), vehicle.getMaxVolume()));

        /*
         * Buoc 1 — dung lai lo trinh CON LAI cua xe nhan khi chua co su co:
         *     [moc] -> cac diem chua giao cua no -> kho
         *
         * Moc la DIEM XE VUA GIAO XONG, chinh la cho xe dang dung. Thieu moc thi chang dau
         * se tinh tu kho: xe dang o tan dau kia thanh pho ma van tinh nhu vua roi kho (docs/03
         * muc 10, buoc B5). Chua giao diem nao thi khong co moc, xe coi nhu dang o kho.
         *
         * Moc them thang vao danh sach chu khong qua addPoint: hang cua diem da giao khong con
         * tren xe, cong vao thi suc chua con lai bi tinh thieu.
         */
        int lastVisitedIndex = -1;
        RouteStop lastFinished = lastFinishedStopOf(candidate);
        if (lastFinished != null) {
            working.getPoints().add(context.pointOfOrder(lastFinished.getOrder().getId()));
            lastVisitedIndex = 0;
        }
        for (RouteStop stop : remainingStopsOf(candidate)) {
            working.addPoint(context.pointOfOrder(stop.getOrder().getId()));
        }

        List<OptimizationPoint> pointsToInsert = new ArrayList<>();
        for (RouteStop stop : stopsToInsert) {
            pointsToInsert.add(context.pointOfOrder(stop.getOrder().getId()));
        }

        /*
         * Buoc 2 — ghe diem su co sang hang roi chen cac diem cua tuyen hong (xem
         * CheapestInsertion.insertAllAfterPickup). Chang kho -> moc nam trong ca tong truoc lan
         * tong sau, tru nhau thi triet tieu, nen km phat sinh chi con phan xe nhan chay them.
         */
        double extraDistance = new CheapestInsertion().insertAllAfterPickup(
                working, lastVisitedIndex, context.incidentPoint(), pointsToInsert, context.matrix());
        if (extraDistance < 0) {
            return null;   // BR06-09: khong du suc chua cho het
        }

        // Diem su co o vi tri lastVisitedIndex + 1, diem chua giao dau tien ngay sau no
        return new Insertion(working, lastVisitedIndex + 2, extraDistance);
    }

    /**
     * Ke hoach chen cua phuong an B luc AP DUNG.
     *
     * @param orderIds            ma don cac diem chua giao cua tuyen nhan, theo thu tu sau khi chen
     *                            (khong gom diem su co — no khong phai mot don)
     * @param extraDistanceMeters km phat sinh, da gom doan ghe diem su co sang hang
     */
    public record InsertionPlan(List<Long> orderIds, double extraDistanceMeters) {}

    /**
     * Phuong an B luc AP DUNG: thu tu cac diem chua giao cua tuyen nhan va km phat sinh.
     *
     * Truoc day buoc ap dung noi cac diem vao cuoi tuyen, nen thu tu giao, km phat sinh va ETA
     * sau khi ap dung deu khac con so dieu phoi vien thay luc chon (docs/09 muc B10).
     *
     * Km phat sinh lay tu CHINH lan chen nay chu khong lay hieu tong quang duong tuyen nhan truoc
     * va sau: bang route_stops chi chua don hang, khong co diem su co, nen tong quang duong luu
     * cua tuyen khong gom doan ghe sang hang (docs/09 muc B12).
     *
     * Goi TRUOC khi chuyen diem sang tuyen nhan, luc tuyen hong con giu cac diem chua giao.
     */
    @Transactional
    public InsertionPlan planInsertion(Incident incident, Route targetRoute) {
        Route brokenRoute = incident.getRoute();
        List<RouteStop> remainingStops = remainingStopsOf(brokenRoute);
        MatrixContext context = buildMatrix(incident, brokenRoute, remainingStops, List.of(targetRoute));

        Insertion insertion = remainingStopsOf(targetRoute).isEmpty()
                ? null
                : insertAll(targetRoute, remainingStops, context);
        if (insertion == null) {
            throw new IllegalStateException(String.format(
                    "Tuyến %s không còn nhận thêm được các điểm này. Tải lại trang để xem phương án mới.",
                    targetRoute.getCode()));
        }

        List<Long> orderIds = new ArrayList<>();
        for (OptimizationPoint point : insertion.remainingPoints()) {
            orderIds.add(point.getOrderId());
        }
        return new InsertionPlan(orderIds, insertion.extraDistance());
    }

    // ==================== CN-06-09 phuong an C ====================

    /** Hoan sang hom sau. Km phat sinh bang 0 nhung luon xep cuoi (BR06-08, BR06-11). */
    private SolutionOption buildPostponeOption(List<RouteStop> remainingStops) {
        List<StopEta> etas = new ArrayList<>();
        for (RouteStop stop : remainingStops) {
            Order order = stop.getOrder();
            // Hoan thi chua co gio cu the, hen sang hom sau roi phan tuyen lai moi biet
            etas.add(new StopEta(order.getCustomer().getName(), order.getCode(), null));
        }

        return new SolutionOption(
                SolutionType.C_POSTPONE,
                "Hoãn " + remainingStops.size() + " điểm còn lại sang ngày mai",
                0,
                "Không cần huy động gì, nhưng khách không nhận được hàng hôm nay",
                null,
                null,
                etas);
    }

    // ==================== CN-06-11 ghi ETA sau khi ap dung ====================

    /*
     * Vi sao khong de RoutingService.recalculate() lo phan ETA nhu phan quang duong: ham do tinh
     * CA TUYEN tu kho, tu gio roi kho buoi sang. No dung luc xe con o kho, nhung khi co su co thi
     * xe da giao duoc may diem va dang dung giua duong — gio no ra trung khit ke hoach buoi sang,
     * va thu NTF-07 bao khach "bi lui gio" ma gio khong lui chut nao.
     *
     * Hai ham duoi day tinh lai bang DUNG moc ma buoc xem truoc da dung, nen gio trong thu, gio
     * o man Theo doi va gio dieu phoi vien thay khi chon phuong an la mot.
     */

    /**
     * Phuong an A: xe cuu ho chay tu kho toi cho xe hong, sang hang roi chay tiep cac diem con lai.
     * Goi SAU recalculate(), vi recalculate ghi de ETA cua moi diem.
     */
    @Transactional
    public void assignRescueEtas(Incident incident) {
        Route route = incident.getRoute();
        List<RouteStop> remainingStops = remainingStopsOf(route);
        if (remainingStops.isEmpty()) {
            return;
        }
        MatrixContext context = buildMatrix(incident, route, remainingStops, List.of());
        writeEtas(remainingStops, context, INCIDENT_INDEX, transferDoneAt(context, DEPOT_INDEX));
    }

    /**
     * Phuong an B: xe nhan chay tu diem no vua giao xong toi diem su co, sang hang, roi chay tiep.
     * Ca diem cu cua tuyen do cung duoc tinh lai, vi chung cung phai cho xe ghe sang hang xong.
     *
     * Moc giong het buoc xem truoc (buildInsertionOptions): diem su co, luc sang hang xong. Moi
     * diem chua giao cua tuyen nhan deu nam SAU diem su co (insertAll cam chen truoc no), nen
     * tinh ETA tu diem su co la dung cho tat ca.
     */
    @Transactional
    public void assignInsertionEtas(Incident incident, Route targetRoute) {
        List<RouteStop> remainingStops = remainingStopsOf(targetRoute);
        if (remainingStops.isEmpty()) {
            return;
        }
        // Cac diem cua tuyen hong da chuyen sang tuyen nhan, nen o day chi con mot tuyen de nap
        MatrixContext context = buildMatrix(incident, incident.getRoute(), List.of(), List.of(targetRoute));
        writeEtas(remainingStops, context, INCIDENT_INDEX,
                transferDoneAt(context, currentPositionIndexOf(targetRoute, context)));
    }

    private void writeEtas(List<RouteStop> stops, MatrixContext context,
                           int originIndex, LocalDateTime departure) {
        List<StopEta> etas = estimateEtas(stops, context, originIndex, departure);
        for (int i = 0; i < stops.size(); i++) {
            stops.get(i).setEstimatedArrival(etas.get(i).estimatedArrival());
        }
    }

    // ==================== Ma tran dung chung ====================

    /**
     * Ma tran khoang cach va cac chi so tra nhanh, dung chung cho ca ba phuong an.
     *
     * @param indexByOrderId chi so trong ma tran cua tung don
     * @param pointByOrderId doi tuong diem tuong ung, de dua thang cho CheapestInsertion
     * @param incidentPoint  diem xay ra su co (chi so INCIDENT_INDEX), de chen vao tuyen xe nhan
     *                       o phuong an B
     */
    private record MatrixContext(double[][] matrix,
                                 Map<Long, Integer> indexByOrderId,
                                 Map<Long, OptimizationPoint> pointByOrderId,
                                 OptimizationPoint incidentPoint,
                                 double speedKmh,
                                 int loadingMinutes) {

        int indexOfOrder(Long orderId) {
            return indexByOrderId.get(orderId);
        }

        OptimizationPoint pointOfOrder(Long orderId) {
            return pointByOrderId.get(orderId);
        }
    }

    private MatrixContext buildMatrix(Incident incident, Route brokenRoute,
                                      List<RouteStop> remainingStops, List<Route> candidateRoutes) {

        List<OptimizationPoint> points = new ArrayList<>();

        // Chi so 0 la kho, chi so 1 la diem xay ra su co — quy uoc rieng cua bai toan nay
        points.add(OptimizationPoint.depot(
                brokenRoute.getDepot().getLatitude(), brokenRoute.getDepot().getLongitude()));
        OptimizationPoint incidentPoint = OptimizationPoint.forOrder(null, "Vi tri su co",
                incident.getLatitude(), incident.getLongitude(), 0, 0);
        points.add(incidentPoint);

        Map<Long, OptimizationPoint> pointByOrderId = new LinkedHashMap<>();
        addStops(points, pointByOrderId, remainingStops);
        for (Route candidate : candidateRoutes) {
            addStops(points, pointByOrderId, remainingStopsOf(candidate));
            /*
             * Them ca diem tuyen ung vien VUA GIAO XONG: do la cho xe dang dung, moc tinh ETA cua
             * no (currentPositionIndexOf). Thieu diem nay thi tra chi so ra null va man hinh su co
             * do 500 ngay khi tuyen ung vien da giao duoc mot diem.
             */
            RouteStop lastFinished = lastFinishedStopOf(candidate);
            if (lastFinished != null) {
                addStops(points, pointByOrderId, List.of(lastFinished));
            }
        }

        // loadMatrix dat luon matrixIndex cho tung diem theo dung thu tu danh sach
        DistanceMatrixService.DistanceMatrix matrix = distanceMatrixService.loadMatrix(points);

        Map<Long, Integer> indexByOrderId = new LinkedHashMap<>();
        for (Map.Entry<Long, OptimizationPoint> entry : pointByOrderId.entrySet()) {
            indexByOrderId.put(entry.getKey(), entry.getValue().getMatrixIndex());
        }

        return new MatrixContext(matrix.meters(), indexByOrderId, pointByOrderId, incidentPoint,
                systemParameterService.getDouble(SystemParameterService.AVERAGE_SPEED),
                systemParameterService.getInt(SystemParameterService.LOADING_TIME));
    }

    private void addStops(List<OptimizationPoint> points,
                          Map<Long, OptimizationPoint> pointByOrderId,
                          List<RouteStop> stops) {
        for (RouteStop stop : stops) {
            Order order = stop.getOrder();
            if (pointByOrderId.containsKey(order.getId())) {
                continue;   // don da co trong ma tran roi, khong them lan hai
            }
            OptimizationPoint point = OptimizationPoint.forOrder(
                    order.getId(), order.getCustomer().getName(),
                    order.getLatitude(), order.getLongitude(),
                    order.getTotalWeight(), order.getTotalVolume());
            pointByOrderId.put(order.getId(), point);
            points.add(point);
        }
    }

    // ==================== Ham dung chung ====================

    /**
     * Cac tuyen co the nhan them diem: cung ngay, dang chay, khac tuyen bi su co.
     *
     * Chi lay tuyen IN_PROGRESS chu khong lay CONFIRMED: tuyen chua xuat phat thi xe con o kho,
     * ma o kho thi dung phuong an A (dieu han mot xe khac) gon hon nhieu.
     */
    private List<Route> candidateRoutesFor(Route brokenRoute) {
        List<Route> candidates = new ArrayList<>();
        for (Route route : routeRepository.findByDeliveryDate(brokenRoute.getDeliveryDate())) {
            if (!route.getId().equals(brokenRoute.getId())
                    && route.getStatus() == RouteStatus.IN_PROGRESS) {
                candidates.add(route);
            }
        }
        return candidates;
    }

    private List<RouteStop> remainingStopsOf(Route route) {
        List<RouteStop> remaining = new ArrayList<>();
        for (RouteStop stop : route.getStops()) {
            if (stop.getStatus() == StopStatus.PENDING || stop.getStatus() == StopStatus.DELIVERING) {
                remaining.add(stop);
            }
        }
        return remaining;
    }

    /** Chi so cua diem xe dang dung: diem vua giao xong, chua giao diem nao thi la kho. */
    private int currentPositionIndexOf(Route route, MatrixContext context) {
        RouteStop lastFinished = lastFinishedStopOf(route);
        return (lastFinished == null) ? DEPOT_INDEX : context.indexOfOrder(lastFinished.getOrder().getId());
    }

    /** Diem co ket qua sau cung theo thu tu tuyen (stops da sap theo sequence), null neu chua co. */
    private RouteStop lastFinishedStopOf(Route route) {
        RouteStop lastFinished = null;
        for (RouteStop stop : route.getStops()) {
            if (stop.getStatus() == StopStatus.DELIVERED
                    || stop.getStatus() == StopStatus.FAILED
                    || stop.getStatus() == StopStatus.POSTPONED) {
                lastFinished = stop;
            }
        }
        return lastFinished;
    }

    /**
     * Gio du kien den tung diem cua mot danh sach diem, tinh tu mot moc xuat phat cho truoc.
     *
     * Dung lai EtaCalculator cua thuat toan chu khong viet cong thuc thu hai — hai cong thuc
     * song song som muon lech nhau, ma luc do gio bao cho khach va gio hien cho tai xe se khac.
     */
    private List<StopEta> estimateEtas(List<RouteStop> stops, MatrixContext context,
                                       int originIndex, LocalDateTime departure) {
        List<OptimizationPoint> points = new ArrayList<>();
        for (RouteStop stop : stops) {
            points.add(context.pointOfOrder(stop.getOrder().getId()));
        }
        return estimateEtasOfPoints(points, context, originIndex, departure);
    }

    private List<StopEta> estimateEtasOfPoints(List<OptimizationPoint> points, MatrixContext context,
                                               int originIndex, LocalDateTime departure) {
        OptimizationRoute working = new OptimizationRoute(null);
        for (OptimizationPoint point : points) {
            working.addPoint(point);
        }
        EtaCalculator.assignEta(working, context.matrix(), originIndex, departure,
                context.speedKmh(), context.loadingMinutes());

        List<StopEta> etas = new ArrayList<>();
        for (OptimizationPoint point : working.getPoints()) {
            etas.add(new StopEta(point.getName(), null, point.getEstimatedArrival()));
        }
        return etas;
    }
}
