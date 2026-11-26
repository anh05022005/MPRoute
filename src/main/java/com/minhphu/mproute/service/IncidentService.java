package com.minhphu.mproute.service;

import com.minhphu.mproute.entity.Driver;
import com.minhphu.mproute.entity.Incident;
import com.minhphu.mproute.entity.Notification;
import com.minhphu.mproute.entity.Route;
import com.minhphu.mproute.entity.RouteStop;
import com.minhphu.mproute.entity.User;
import com.minhphu.mproute.entity.Vehicle;
import com.minhphu.mproute.entity.enums.EntityType;
import com.minhphu.mproute.entity.enums.IncidentSeverity;
import com.minhphu.mproute.entity.enums.IncidentStatus;
import com.minhphu.mproute.entity.enums.IncidentType;
import com.minhphu.mproute.entity.enums.NotificationSendStatus;
import com.minhphu.mproute.entity.enums.Role;
import com.minhphu.mproute.entity.enums.RouteStatus;
import com.minhphu.mproute.entity.enums.SolutionType;
import com.minhphu.mproute.entity.enums.StopStatus;
import com.minhphu.mproute.entity.enums.VehicleStatus;
import com.minhphu.mproute.repository.DriverRepository;
import com.minhphu.mproute.repository.IncidentRepository;
import com.minhphu.mproute.repository.NotificationRepository;
import com.minhphu.mproute.repository.RouteRepository;
import com.minhphu.mproute.repository.RouteStopRepository;
import com.minhphu.mproute.repository.UserRepository;
import com.minhphu.mproute.repository.VehicleRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Tai xe bao su co tren duong (CN-06-01 -> CN-06-05, CN-06-13).
 *
 * HAI MUC DO DAN TOI HAI DUONG DI HOAN TOAN KHAC NHAU, va do la toan bo cai kho cua nhom nay:
 *
 *   CAN_CONTINUE    — xe van chay duoc, chi cham. He thong TU XU LY ngay: cong so phut cham
 *                     vao ETA cac diem con lai, bao khach gio moi, dong su co lai luon.
 *                     Dieu phoi vien khong phai lam gi (BR06-04).
 *
 *   CANNOT_CONTINUE — xe nam duong. He thong KHONG tu quyet: tuyen chuyen sang INCIDENT, xe
 *                     sang MAINTENANCE, va cho dieu phoi vien chon mot trong ba phuong an
 *                     (BR06-05, BR06-14). Chon phuong an la viec cua con nguoi vi no lien quan
 *                     toi dieu dong nguoi va xe that.
 *
 * Vi sao khong de he thong tu chon ca truong hop nang: ba phuong an co chi phi rat gan nhau ma
 * hau qua thi khac han — dieu them mot xe la them mot tai xe phai lam ngoai gio, con hoan sang
 * hom sau la mot cuoc goi xin loi khach. May khong biet hom nay ai ranh.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class IncidentService {

    private final IncidentRepository incidentRepository;
    private final RouteRepository routeRepository;
    private final RouteStopRepository routeStopRepository;
    private final VehicleRepository vehicleRepository;
    private final UserRepository userRepository;
    private final NotificationRepository notificationRepository;
    private final DeliveryService deliveryService;
    private final StatusHistoryService statusHistoryService;
    private final CustomerNotificationService customerNotificationService;
    private final RoutingService routingService;
    private final VehicleService vehicleService;
    private final IncidentSolutionService incidentSolutionService;
    private final RoutePlanService routePlanService;
    private final DriverRepository driverRepository;

    /** Ket qua mot lan bao su co, du de man hinh tai xe biet phai hien gi tiep theo. */
    public record ReportResult(Incident incident, int affectedStopCount, boolean needsDispatcher) {}

    /**
     * CN-06-02 — tai xe gui bieu mau bao su co.
     *
     * Di theo dung chieu cua BR05-01 nhu moi duong khac cua man hinh tai xe: khong nhan routeId
     * tu ben ngoai, ma tu tai khoan dang dang nhap tim ra tuyen dang lam (DeliveryService.currentRouteOf).
     *
     * @param latitude, longitude toa do trinh duyet lay duoc, null neu tai xe tu choi quyen
     */
    @Transactional
    public ReportResult report(Long userId,
                               IncidentType incidentType,
                               IncidentSeverity severity,
                               String description,
                               Integer delayMinutes,
                               Double latitude,
                               Double longitude) {

        Route route = deliveryService.currentRouteOf(userId).orElseThrow(() ->
                new IllegalStateException("Hôm nay bạn chưa được giao tuyến nào."));

        /*
         * CN-06-01 — nut bao su co chi bam duoc khi tuyen DANG CHAY. Truoc do thi xe con o kho,
         * co gi tren duong dau ma su co; sau do thi tuyen da xong roi.
         */
        if (route.getStatus() != RouteStatus.IN_PROGRESS) {
            throw new IllegalStateException(String.format(
                    "Tuyến đang ở trạng thái \"%s\" nên không báo sự cố được.",
                    route.getStatus().getDisplayName()));
        }

        if (incidentType == null) {
            throw new IllegalArgumentException("Bắt buộc chọn loại sự cố.");
        }
        if (severity == null) {
            throw new IllegalArgumentException("Bắt buộc chọn mức độ sự cố.");
        }
        // BR06-01 — chon "Khac" thi bat buoc mo ta, khong thi loai OTHER thanh thung rac
        if (incidentType == IncidentType.OTHER && (description == null || description.isBlank())) {
            throw new IllegalArgumentException("Chọn loại \"Khác\" thì bắt buộc mô tả cụ thể.");
        }
        // BR06-04 — muc nhe thi con so phut cham tre chinh la thu he thong dung de tinh lai ETA
        if (severity == IncidentSeverity.CAN_CONTINUE && (delayMinutes == null || delayMinutes <= 0)) {
            throw new IllegalArgumentException(
                    "Chọn \"Vẫn tiếp tục được\" thì bắt buộc nhập số phút chậm trễ.");
        }

        List<RouteStop> remainingStops = remainingStopsOf(route);

        Incident incident = new Incident();
        incident.setRoute(route);
        incident.setDriver(route.getDriver());
        incident.setIncidentType(incidentType);
        incident.setSeverity(severity);
        incident.setDescription(blankToNull(description));
        incident.setReportedAt(LocalDateTime.now());
        applyLocation(incident, route, latitude, longitude);

        if (severity == IncidentSeverity.CAN_CONTINUE) {
            incident.setDelayMinutes(delayMinutes);
            handleDelay(route, remainingStops, delayMinutes, incidentType);
            // Khong con gi cho dieu phoi vien quyet, dong lai luon
            incident.setStatus(IncidentStatus.RESOLVED);
            incident.setResolvedAt(LocalDateTime.now());
        } else {
            incident.setStatus(IncidentStatus.PENDING);
            handleBreakdown(route, userId);
        }

        Incident saved = incidentRepository.save(incident);
        notifyDispatchers(saved, route, remainingStops);

        log.info("Su co {} muc {} tren tuyen {}: {} diem con lai bi anh huong",
                incidentType, severity, route.getCode(), remainingStops.size());
        return new ReportResult(saved, remainingStops.size(),
                severity == IncidentSeverity.CANNOT_CONTINUE);
    }

    // ==================== CN-06-03 toa do ====================

    /**
     * BR06-02 — toa do noi xay ra su co.
     *
     * Trinh duyet tu choi quyen vi tri thi lay toa do cua DIEM GIAO GAN NHAT DA XONG va danh
     * dau estimated_location = true. Vi sao khong de trong: dieu phoi vien can biet xe dang o
     * DAU tren ban do de con dieu xe cuu ho toi — mot toa do gan dung van hon han khong co gi.
     * Co danh dau de tren man hinh xu ly ghi ro day la vi tri uoc luong, khong ai nham.
     */
    private void applyLocation(Incident incident, Route route, Double latitude, Double longitude) {
        if (latitude != null && longitude != null) {
            incident.setLatitude(latitude);
            incident.setLongitude(longitude);
            incident.setEstimatedLocation(false);
            return;
        }

        RouteStop lastFinished = null;
        for (RouteStop stop : route.getStops()) {
            if (stop.getStatus() == StopStatus.DELIVERED
                    || stop.getStatus() == StopStatus.FAILED
                    || stop.getStatus() == StopStatus.POSTPONED) {
                lastFinished = stop;
            }
        }

        if (lastFinished != null) {
            incident.setLatitude(lastFinished.getOrder().getLatitude());
            incident.setLongitude(lastFinished.getOrder().getLongitude());
        } else {
            // Chua giao diem nao thi xe vua roi kho, lay luon toa do kho
            incident.setLatitude(route.getDepot().getLatitude());
            incident.setLongitude(route.getDepot().getLongitude());
        }
        incident.setEstimatedLocation(true);
    }

    // ==================== CN-06-04 muc nhe ====================

    /**
     * BR06-04 — cong so phut cham tre vao ETA cac diem CON LAI, roi bao khach gio moi.
     *
     * Chi dung toi cac diem chua giao. Diem da giao xong thi gio den cua no la chuyen da roi,
     * sua lai la lam sai lich su — va khach do cung khong quan tam nua.
     */
    private void handleDelay(Route route, List<RouteStop> remainingStops,
                             int delayMinutes, IncidentType incidentType) {

        for (RouteStop stop : remainingStops) {
            if (stop.getEstimatedArrival() != null) {
                stop.setEstimatedArrival(stop.getEstimatedArrival().plusMinutes(delayMinutes));
            }
        }
        routeStopRepository.saveAll(remainingStops);

        // Gui thu SAU khi da doi ETA, de thu mang dung con so moi (CN-06-12, NTF-07)
        customerNotificationService.notifyEtaChanged(remainingStops,
                incidentType.getDisplayName().toLowerCase(Locale.ROOT) + " trên đường");
    }

    // ==================== CN-06-13 xe hong ====================

    /**
     * BR06-14 — xe khong chay tiep duoc thi chuyen sang MAINTENANCE ngay.
     *
     * Doi den luc dieu phoi vien chon xong phuong an moi doi la muon: giua luc do co the co
     * nguoi chay phan tuyen cho ngay mai va he thong lai xep chinh chiec xe dang nam duong vao
     * ke hoach, vi man hinh phan tuyen chi loc theo AVAILABLE.
     *
     * Tuyen chuyen sang INCIDENT chu khong phai CANCELLED: cac diem da giao van giu nguyen ket
     * qua, va tuyen se quay lai IN_PROGRESS neu dieu phoi chon phuong an dieu xe cuu ho.
     */
    private void handleBreakdown(Route route, Long userId) {
        RouteStatus oldStatus = route.getStatus();
        route.setStatus(RouteStatus.INCIDENT);
        routeRepository.save(route);
        statusHistoryService.recordChange(EntityType.ROUTE, route.getId(),
                oldStatus.name(), RouteStatus.INCIDENT.name(), userId,
                "Tai xe bao su co khong the tiep tuc");

        Vehicle vehicle = route.getVehicle();
        if (vehicle.getStatus() != VehicleStatus.MAINTENANCE) {
            vehicle.setStatus(VehicleStatus.MAINTENANCE);
            vehicleRepository.save(vehicle);
        }
    }

    // ==================== CN-06-11 ap dung phuong an ====================

    /**
     * Dieu phoi vien chon mot phuong an (BR06-12, CN-06-11, CN-06-12).
     *
     * BA PHUONG AN LAM BA VIEC KHAC HAN NHAU voi cung cac diem chua giao do:
     *   A — doi tuyen sang xe cuu ho, tuyen chay tiep binh thuong
     *   B — xe cua mot tuyen khac dang chay ghe sang hang roi giao not, tuyen cu ket thuc tai day
     *   C — hoan cac diem sang hom sau, tuyen cu ket thuc tai day
     *
     * Diem chung: sau khi ap dung, KHONG diem nao con lo lung. Do la phep thu quan trong nhat
     * cua ca ham — mot diem bi bo quen o day thi khach cho ca ngay ma khong ai biet.
     */
    @Transactional
    public Incident applySolution(Long incidentId, SolutionType solutionType,
                                  Long targetId, Long rescueDriverId, Long currentUserId) {

        Incident incident = incidentRepository.findById(incidentId).orElseThrow(() ->
                new IllegalArgumentException("Không tìm thấy sự cố cần xử lý."));

        if (incident.getStatus() == IncidentStatus.RESOLVED) {
            throw new IllegalStateException("Sự cố này đã được xử lý rồi.");
        }
        if (solutionType == null) {
            throw new IllegalArgumentException("Bắt buộc chọn một phương án.");
        }
        /*
         * Phuong an B dang tat (docs/09 muc A14). Man hinh khong hien no, nhung van chan o day:
         * gui thang solutionType=B_INSERT_OTHER_ROUTE len thi khong duoc lot qua (CBR-15).
         */
        if (solutionType == SolutionType.B_INSERT_OTHER_ROUTE
                && !IncidentSolutionService.INSERT_INTO_OTHER_ROUTE_ENABLED) {
            throw new IllegalArgumentException("Phương án chèn vào tuyến khác đang tạm tắt.");
        }
        /*
         * Su co cua ngay giao da qua chi con phuong an C (xem IncidentSolutionService.generateOptions).
         * Man hinh khong hien A, nhung gui thang solutionType=A_RESCUE_VEHICLE len thi van phai
         * bi chan o day (CBR-15) — lot qua la xe cuu ho ket "Dang chay" mai.
         */
        if (solutionType != SolutionType.C_POSTPONE && incidentSolutionService.isPastDeliveryDay(incident)) {
            throw new IllegalStateException(
                    "Sự cố này thuộc ngày giao đã qua nên chỉ còn phương án hoãn các điểm chưa giao.");
        }

        Route brokenRoute = incident.getRoute();
        List<RouteStop> remainingStops = remainingStopsOf(brokenRoute);
        if (remainingStops.isEmpty()) {
            throw new IllegalStateException("Tuyến này không còn điểm nào chưa giao.");
        }

        double extraDistance = switch (solutionType) {
            case A_RESCUE_VEHICLE -> applyRescueVehicle(incident, targetId, rescueDriverId, currentUserId);
            case B_INSERT_OTHER_ROUTE -> applyInsertIntoRoute(incident, remainingStops, targetId, currentUserId);
            case C_POSTPONE -> applyPostpone(brokenRoute, remainingStops, currentUserId);
            case MANUAL -> throw new IllegalArgumentException(
                    "Xử lý thủ công chưa được hỗ trợ trong phiên bản này.");
        };

        incident.setAppliedSolution(solutionType);
        incident.setExtraDistance(extraDistance);
        incident.setStatus(IncidentStatus.RESOLVED);
        incident.setResolvedAt(LocalDateTime.now());
        incident.setResolvedBy(userRepository.findById(currentUserId).orElse(null));
        incidentRepository.save(incident);

        /*
         * CN-06-12, BR06-13 — bao gio moi cho khach SAU khi da cap nhat tuyen va tinh lai ETA.
         * Voi phuong an C thi cac diem da chuyen sang don moi cua ngay mai, khong con ETA hom
         * nay de bao, nen bo qua buoc gui thu — khach se nhan thu khi ke hoach ngay mai duoc chot.
         */
        if (solutionType != SolutionType.C_POSTPONE) {
            customerNotificationService.notifyEtaChanged(remainingStops,
                    "xe gặp sự cố trên đường");
        }

        log.info("Su co {} xu ly bang phuong an {}, km phat sinh {}",
                incidentId, solutionType, extraDistance);
        return incident;
    }

    /**
     * Phuong an A — doi tuyen sang xe cuu ho VA tai xe cuu ho, roi cho chay tiep.
     *
     * Phai co tai xe: xe cuu ho khong tu chay tu kho ra diem su co. Nguoi lai xe ra la nguoi
     * nhan tuyen chay not, tai xe cu o lai voi xe hong cho cuu ho. Dieu phoi vien cung co the
     * chon chinh tai xe cu chay tiep, khi do nguoi dua xe ra khong can theo doi trong he thong.
     *
     * Tuyen quay lai IN_PROGRESS vi xe moi da nhan hang va dang tren duong. Xe hong o lai
     * MAINTENANCE cho toi khi quan tri vien sua xong va tu doi trang thai.
     */
    private double applyRescueVehicle(Incident incident, Long vehicleId, Long driverId, Long userId) {
        if (vehicleId == null) {
            throw new IllegalArgumentException("Chưa chọn xe cứu hộ.");
        }
        if (driverId == null) {
            throw new IllegalArgumentException("Chưa chọn tài xế lái xe cứu hộ.");
        }
        Route route = incident.getRoute();
        Vehicle rescue = vehicleRepository.findById(vehicleId).orElseThrow(() ->
                new IllegalArgumentException("Không tìm thấy xe cứu hộ được chọn."));

        // Phai dang o kho VA chua co tuyen trong ngay nay — xe da chot cho ngay mai van di duoc
        if (!vehicleService.isAtDepotAndFreeOn(rescue, route.getDeliveryDate())) {
            throw new IllegalStateException(String.format(
                    "Xe %s đang không ở kho hoặc đã có tuyến trong ngày nên không điều đi cứu hộ được.",
                    rescue.getLicensePlate()));
        }

        /*
         * Km phat sinh lay tu CHINH phuong an da hien cho dieu phoi vien, tinh lai ngay luc bam
         * nut. Khong lay hieu tong quang duong truoc va sau: thu tu diem khong doi nen hieu do
         * bang 0, trong khi xe cuu ho that su phai chay tu kho ra diem su co (BR06-06).
         */
        var option = incidentSolutionService.generateOptions(incident).stream()
                .filter(candidate -> candidate.type() == SolutionType.A_RESCUE_VEHICLE)
                .filter(candidate -> vehicleId.equals(candidate.targetVehicleId()))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException(
                        "Phương án điều xe cứu hộ không còn khả thi. Tải lại trang để xem phương án mới."));

        // Cung luat voi gan tai xe o man Phan tuyen: khong lay nguoi dang chay tuyen khac
        Driver rescueDriver = routePlanService.selectableDriversFor(route.getDeliveryDate(), route).stream()
                .filter(driver -> driver.getId().equals(driverId))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException(
                        "Tài xế được chọn đang có tuyến khác trong ngày nên không điều đi cứu hộ được."));

        Driver previousDriver = route.getDriver();
        Vehicle brokenVehicle = route.getVehicle();
        route.setVehicle(rescue);
        route.setDriver(rescueDriver);
        route.setStatus(RouteStatus.IN_PROGRESS);
        routeRepository.save(route);
        statusHistoryService.recordChange(EntityType.ROUTE, route.getId(),
                RouteStatus.INCIDENT.name(), RouteStatus.IN_PROGRESS.name(), userId,
                "Dieu xe cuu ho " + rescue.getLicensePlate() + ", tai xe " + rescueDriver.getFullName());

        rescue.setStatus(VehicleStatus.IN_USE);
        vehicleRepository.save(rescue);

        // Tinh lai quang duong theo dung ham cua thuat toan
        routingService.recalculate(List.of(route));
        // recalculate tinh ETA nhu xe vua roi kho buoi sang — ghi de bang gio tinh tu cho xe hong
        incidentSolutionService.assignRescueEtas(incident);

        // NTF-04 — ca nguoi nhan tuyen lan nguoi vua giao tuyen lai deu phai biet
        notifyDriver(rescueDriver, String.format(
                "Bạn được điều lái xe %s ra điểm sự cố để chạy tiếp tuyến %s (%d điểm chưa giao).",
                rescue.getLicensePlate(), route.getCode(), remainingStopsOf(route).size()));
        if (previousDriver != null && !previousDriver.getId().equals(rescueDriver.getId())) {
            notifyDriver(previousDriver, String.format(
                    "Tuyến %s đã chuyển cho tài xế %s lái xe %s. Bạn ở lại với xe %s chờ cứu hộ.",
                    route.getCode(), rescueDriver.getFullName(), rescue.getLicensePlate(),
                    brokenVehicle.getLicensePlate()));
        }
        return option.extraDistanceMeters();
    }

    /** Thong bao trong he thong cho mot tai xe, bo qua neu tai xe chua co tai khoan. */
    private void notifyDriver(Driver driver, String content) {
        if (driver.getUser() == null) {
            return;
        }
        Notification notification = new Notification();
        notification.setRecipient(driver.getUser());
        notification.setEventCode("NTF-04");
        notification.setContent(content);
        notification.setLink("/driver/my-route");
        notification.setSendStatus(NotificationSendStatus.SENT);
        notificationRepository.save(notification);
    }

    /**
     * Phuong an B — chuyen cac diem chua giao sang mot tuyen khac dang chay.
     *
     * CHUYEN DIEM DUNG SANG TUYEN KHAC chu khong tao diem moi: cot route_stops.order_id dat
     * UNIQUE toan bang (CBR-02), tao dong moi ma khong xoa dong cu la dam thang vao rang buoc do.
     *
     * Cac diem duoc xep DUNG VI TRI ma buoc xem truoc da chon (Cheapest Insertion), khong noi
     * vao cuoi tuyen.
     *
     * Km phat sinh lay tu chinh ke hoach chen (planInsertion), giong phuong an A lay tu phuong an
     * da hien. KHONG lay hieu tong quang duong tuyen nhan truoc va sau: route_stops chi chua don
     * hang, khong co diem su co, nen hieu do thieu doan xe nhan ghe sang hang (docs/09 muc B12).
     */
    private double applyInsertIntoRoute(Incident incident, List<RouteStop> remainingStops,
                                        Long targetRouteId, Long userId) {
        Route brokenRoute = incident.getRoute();
        if (targetRouteId == null) {
            throw new IllegalArgumentException("Chưa chọn tuyến nhận thêm điểm.");
        }
        Route target = routeRepository.findById(targetRouteId).orElseThrow(() ->
                new IllegalArgumentException("Không tìm thấy tuyến nhận thêm điểm."));

        if (target.getStatus() != RouteStatus.IN_PROGRESS) {
            throw new IllegalStateException(String.format(
                    "Tuyến %s không còn đang chạy nên không chèn thêm điểm được.", target.getCode()));
        }

        // Thu tu chen tinh TRUOC khi chuyen diem, luc tuyen hong con giu cac diem chua giao
        IncidentSolutionService.InsertionPlan plan = incidentSolutionService.planInsertion(incident, target);
        List<Long> plannedOrder = plan.orderIds();

        /*
         * Buoc 1 — chuyen diem sang tuyen nhan, dat SO THU TU TAM la so am cho moi diem se doi cho.
         *
         * Cap (route_id, sequence) dat UNIQUE va MySQL kiem sau TUNG cau UPDATE. Danh thang sang
         * so moi thi giua chung se co luc hai diem cung mot so (diem 4 len 5 trong khi diem 5 cu
         * chua kip len 6) va flush loi. So that bat dau tu 1 nen so am khong trung so nao — giong
         * doi cho hai bien thi phai qua mot bien tam.
         */
        Map<Long, RouteStop> stopByOrderId = new HashMap<>();
        for (RouteStop stop : remainingStopsOf(target)) {
            stopByOrderId.put(stop.getOrder().getId(), stop);
        }
        for (RouteStop stop : remainingStops) {
            brokenRoute.getStops().remove(stop);
            stop.setRoute(target);
            target.getStops().add(stop);
            stopByOrderId.put(stop.getOrder().getId(), stop);
        }
        int temporarySequence = -1;
        for (RouteStop stop : stopByOrderId.values()) {
            stop.setSequence(temporarySequence--);
        }
        routeRepository.save(brokenRoute);
        routeRepository.save(target);
        routeRepository.flush();

        /*
         * Buoc 2 — danh so that theo dung thu tu ham chen da tinh. Diem da giao giu nguyen so,
         * cac diem chua giao noi tiep ngay sau. Sau buoc 1 chi diem da giao con mang so duong.
         *
         * Chi diem dau la DELIVERING (diem xe dang toi), con lai PENDING. Diem chen vao co the
         * dung truoc diem xe dang toi, con diem "dang giao" cua tuyen hong thi mang nguyen trang
         * thai sang — de nguyen thi tuyen nhan co hai diem cung "dang giao", /track bao hai khach
         * "xe dang toi" cung luc.
         */
        int firstSequence = target.getStops().stream()
                .mapToInt(RouteStop::getSequence)
                .filter(sequence -> sequence > 0)
                .max()
                .orElse(0) + 1;
        int nextSequence = firstSequence;
        for (Long orderId : plannedOrder) {
            RouteStop stop = stopByOrderId.get(orderId);
            stop.setStatus(nextSequence == firstSequence ? StopStatus.DELIVERING : StopStatus.PENDING);
            stop.setSequence(nextSequence++);
        }
        // recalculate va phan tinh ETA doc danh sach trong bo nho theo thu tu, khong nap lai tu DB
        target.getStops().sort(Comparator.comparing(RouteStop::getSequence));
        routeRepository.save(target);
        routeRepository.flush();

        // Tuyen hong ket thuc tai day: cac diem cua no da co nguoi khac nhan
        closeBrokenRoute(brokenRoute, userId, "Cac diem con lai chuyen sang tuyen " + target.getCode());

        routingService.recalculate(List.of(target));
        // Nhu phuong an A: ETA tinh tu luc sang hang xong tai diem su co, khong tu kho buoi sang
        incidentSolutionService.assignInsertionEtas(incident, target);
        return plan.extraDistanceMeters();
    }

    /**
     * Phuong an C — hoan cac diem con lai sang hom sau.
     *
     * Dung lai dung ham hoan cua man hinh tai xe (CN-05-09): don cu sang POSTPONED va he thong
     * tao mot don moi o ngay mai. Viet lai mot duong hoan thu hai la som muon hai duong lech
     * nhau, ma ca hai deu ket thuc o cung mot bang.
     */
    private double applyPostpone(Route route, List<RouteStop> remainingStops, Long userId) {
        LocalDate tomorrow = LocalDate.now().plusDays(1);
        for (RouteStop stop : remainingStops) {
            deliveryService.postponeFromIncident(stop, tomorrow, userId);
        }
        closeBrokenRoute(route, userId, "Cac diem con lai hoan sang ngay " + tomorrow);
        return 0;
    }

    /**
     * Tuyen bi su co ket thuc: chuyen COMPLETED roi nha xe nhu moi duong ket thuc tuyen khac.
     *
     * Xu ly trong ngay thi xe hong dang MAINTENANCE nen releaseIfIdle thoat ngay, khong doi gi.
     * Phai goi vi su co co the de qua dem: xe sua xong, chay tuyen hom sau thanh IN_USE, giao
     * xong van bi giu IN_USE vi tuyen su co cu con INCIDENT. Dong tuyen cu ma khong nha thi
     * khong con duong nao tra xe ve San sang nua.
     */
    private void closeBrokenRoute(Route route, Long userId, String note) {
        RouteStatus oldStatus = route.getStatus();
        route.setStatus(RouteStatus.COMPLETED);
        route.setCompletedAt(LocalDateTime.now());
        routeRepository.save(route);
        statusHistoryService.recordChange(EntityType.ROUTE, route.getId(),
                oldStatus.name(), RouteStatus.COMPLETED.name(), userId, note);

        vehicleService.releaseIfIdle(route);
    }

    // ==================== CN-06-05 bao dieu phoi ====================

    /**
     * Thong bao khan cho dieu phoi vien, kem loai su co, vi tri va danh sach diem bi anh huong.
     *
     * Ghi ca ba thu vao mot dong noi dung chu khong bat dieu phoi vien mo ra xem: day la thong
     * bao KHAN, no phai doc duoc het ngay tren dong danh sach.
     */
    private void notifyDispatchers(Incident incident, Route route, List<RouteStop> remainingStops) {
        StringBuilder content = new StringBuilder();
        content.append(incident.getSeverity() == IncidentSeverity.CANNOT_CONTINUE ? "KHẨN: " : "");
        content.append("Tuyến ").append(route.getCode())
                .append(" báo sự cố ").append(incident.getIncidentType().getDisplayName().toLowerCase(Locale.ROOT))
                .append(" (").append(incident.getSeverity().getDisplayName().toLowerCase(Locale.ROOT)).append(")");

        if (incident.getDelayMinutes() != null) {
            content.append(", chậm ").append(incident.getDelayMinutes()).append(" phút");
        }
        content.append(". Vị trí ")
                .append(String.format(Locale.ROOT, "%.5f, %.5f",
                        incident.getLatitude(), incident.getLongitude()))
                .append(Boolean.TRUE.equals(incident.getEstimatedLocation()) ? " (ước lượng)" : "");

        content.append(". Còn ").append(remainingStops.size()).append(" điểm chưa giao");
        if (!remainingStops.isEmpty()) {
            List<String> names = new ArrayList<>();
            for (RouteStop stop : remainingStops) {
                names.add(stop.getOrder().getCustomer().getName());
            }
            content.append(": ").append(String.join(", ", names));
        }
        content.append('.');

        for (User dispatcher : userRepository.findByRoleOrderByUsernameAsc(Role.DISPATCHER)) {
            Notification notification = new Notification();
            notification.setRecipient(dispatcher);
            notification.setEventCode("NTF-02");
            notification.setContent(content.toString());
            notification.setLink("/incidents/" + incident.getId());
            notification.setSendStatus(NotificationSendStatus.SENT);
            notificationRepository.save(notification);
        }
    }

    // ==================== Ham dung chung ====================

    /** Cac diem chua co ket qua cuoi cung — chinh la nhung diem mot su co lam anh huong toi. */
    private List<RouteStop> remainingStopsOf(Route route) {
        List<RouteStop> remaining = new ArrayList<>();
        for (RouteStop stop : route.getStops()) {
            if (stop.getStatus() == StopStatus.PENDING || stop.getStatus() == StopStatus.DELIVERING) {
                remaining.add(stop);
            }
        }
        return remaining;
    }

    private String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }
}
