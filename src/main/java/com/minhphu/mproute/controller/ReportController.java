package com.minhphu.mproute.controller;

import com.minhphu.mproute.dto.DeliveryReport;
import com.minhphu.mproute.dto.OptimizationReport;
import com.minhphu.mproute.dto.OrderReport;
import com.minhphu.mproute.service.ReportExcelExporter;
import com.minhphu.mproute.service.ReportService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/**
 * SCR-14 — Man hinh bao cao (nhom 8).
 *
 * Bon bao cao, moi cai mot duong dan rieng:
 *   /reports/orders        RPT-01 thong ke don hang     (CN-08-01)
 *   /reports/delivery      RPT-02 ty le giao thanh cong (CN-08-02)
 *   /reports/incidents     RPT-06 thong ke su co        (CN-08-08)
 *   /reports/optimization  RPT-03 hieu qua toi uu       (CN-08-03) — quan trong nhat
 *
 * /reports tro thang vao RPT-03 chu khong vao RPT-01: mo menu Bao cao ra la thay ngay
 * bao cao dang gia nhat, khong phai bam them mot lan nua.
 *
 * Ca quan tri lan dieu phoi deu xem duoc (docs/05 — SCR-14). Chan hai lop: mot lop o
 * SecurityConfig cho /reports/**, mot lop @PreAuthorize ngay tren lop nay — an nut tren
 * menu khong phai la chan (CBR-15).
 */
@Controller
@RequestMapping("/reports")
@PreAuthorize("hasAnyRole('ADMIN', 'DISPATCHER')")
@RequiredArgsConstructor
@Slf4j
public class ReportController {

    /** Mo bao cao khong chon ngay thi xem 30 ngay gan nhat — du dai de thay xu the. */
    private static final int DEFAULT_RANGE_DAYS = 30;

    private final ReportService reportService;
    private final ReportExcelExporter reportExcelExporter;

    @GetMapping
    public String index() {
        return "redirect:/reports/optimization";
    }

    /**
     * RPT-01 — thong ke don hang (CN-08-01).
     *
     * grouping quyet dinh gom theo ngay, tuan hay thang. Mac dinh gom theo NGAY vi do la
     * cach nhin ma dieu phoi vien dung hang ngay; xem theo thang la viec cua cuoi ky.
     */
    @GetMapping("/orders")
    public String orderReport(@RequestParam(required = false)
                              @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
                              @RequestParam(required = false)
                              @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
                              @RequestParam(required = false) OrderReport.Grouping grouping,
                              Model model) {

        LocalDate[] range = resolveRange(fromDate, toDate, model);
        OrderReport.Grouping chosen = (grouping != null) ? grouping : OrderReport.Grouping.DAY;

        model.addAttribute("report", reportService.orderReport(range[0], range[1], chosen));
        model.addAttribute("groupings", OrderReport.Grouping.values());
        model.addAttribute("selectedGrouping", chosen);
        addRange(model, range);
        return "reports/orders";
    }

    /** RPT-02 — ty le giao thanh cong va phan tich ly do that bai (CN-08-02). */
    @GetMapping("/delivery")
    public String deliveryReport(@RequestParam(required = false)
                                 @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
                                 @RequestParam(required = false)
                                 @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
                                 Model model) {

        LocalDate[] range = resolveRange(fromDate, toDate, model);
        DeliveryReport report = reportService.deliveryReport(range[0], range[1]);

        model.addAttribute("report", report);
        addRange(model, range);
        return "reports/delivery";
    }

    /** RPT-06 — su co theo loai, theo cach xu ly, va chi tiet tung lan (CN-08-08). */
    @GetMapping("/incidents")
    public String incidentReport(@RequestParam(required = false)
                                 @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
                                 @RequestParam(required = false)
                                 @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
                                 Model model) {

        LocalDate[] range = resolveRange(fromDate, toDate, model);

        model.addAttribute("report", reportService.incidentReport(range[0], range[1]));
        addRange(model, range);
        return "reports/incidents";
    }

    /**
     * RPT-03 — bao cao hieu qua toi uu (CN-08-03).
     *
     * Hai tham so ngay deu khong bat buoc: bam tu menu la vao thang duoc, khong phai
     * dien gi truoc. Ngay ket thuc mac dinh la HOM NAY chu khong phai ngay mai, vi bao
     * cao nhin ve qua khu.
     */
    @GetMapping("/optimization")
    public String optimizationReport(@RequestParam(required = false)
                                     @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
                                     @RequestParam(required = false)
                                     @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
                                     Model model) {

        LocalDate[] range = resolveRange(fromDate, toDate, model);

        OptimizationReport report = reportService.optimizationReport(range[0], range[1]);
        model.addAttribute("report", report);
        addRange(model, range);

        return "reports/optimization";
    }


    // ==================== CN-08-05 Xuat Excel ====================

    /*
     * Ba duong tai file, moi bao cao mot cai (BR08-05).
     *
     * MOI DUONG NHAN DUNG BO THAM SO CUA MAN HINH TUONG UNG, roi goi lai chinh ham cua
     * ReportService ma man hinh vua goi. Nho vay file tai ve luon dung bang dang hien
     * (CN-08-05 doi "du lieu chi tiet theo bo loc hien tai"), va khong co phep tinh nao
     * bi viet lai o duong xuat file — viet lai la co ngay truong hop file va man hinh
     * lech nhau ma khong ai phat hien ra cho toi luc dem hai cai ra so.
     */

    @GetMapping("/orders/excel")
    public ResponseEntity<byte[]> exportOrderReport(
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) OrderReport.Grouping grouping,
            Model model) {

        LocalDate[] range = resolveRange(fromDate, toDate, model);
        OrderReport.Grouping chosen = (grouping != null) ? grouping : OrderReport.Grouping.DAY;

        byte[] workbook = reportExcelExporter.exportOrderReport(
                reportService.orderReport(range[0], range[1], chosen), range[0], range[1]);
        return download(workbook, ReportExcelExporter.fileName("bao-cao-don-hang", range[0], range[1]));
    }

    @GetMapping("/delivery/excel")
    public ResponseEntity<byte[]> exportDeliveryReport(
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            Model model) {

        LocalDate[] range = resolveRange(fromDate, toDate, model);

        byte[] workbook = reportExcelExporter.exportDeliveryReport(
                reportService.deliveryReport(range[0], range[1]), range[0], range[1]);
        return download(workbook, ReportExcelExporter.fileName("bao-cao-ty-le-giao", range[0], range[1]));
    }

    @GetMapping("/incidents/excel")
    public ResponseEntity<byte[]> exportIncidentReport(
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            Model model) {

        LocalDate[] range = resolveRange(fromDate, toDate, model);

        byte[] workbook = reportExcelExporter.exportIncidentReport(
                reportService.incidentReport(range[0], range[1]), range[0], range[1]);
        return download(workbook, ReportExcelExporter.fileName("bao-cao-su-co", range[0], range[1]));
    }

    @GetMapping("/optimization/excel")
    public ResponseEntity<byte[]> exportOptimizationReport(
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            Model model) {

        LocalDate[] range = resolveRange(fromDate, toDate, model);

        byte[] workbook = reportExcelExporter.exportOptimizationReport(
                reportService.optimizationReport(range[0], range[1]));
        return download(workbook, ReportExcelExporter.fileName("bao-cao-hieu-qua-toi-uu", range[0], range[1]));
    }

    /**
     * Dong goi mang byte thanh mot file tai ve.
     *
     * CONTENT_DISPOSITION voi "attachment" la cho quyet dinh: thieu no thi trinh duyet co
     * the mo thang noi dung nhi phan ra tab moi thay vi tai xuong. Ten file khong dau nen
     * khong can ma hoa gi them — xem ReportExcelExporter.fileName().
     */
    private ResponseEntity<byte[]> download(byte[] content, String fileName) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_TYPE, ReportExcelExporter.XLSX_CONTENT_TYPE)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + fileName + "\"")
                .body(content);
    }

    /**
     * Chuan hoa khoang ngay cho ca ba bao cao — dung chung nen ba man hinh khong bao gio
     * hieu tham so khac nhau.
     *
     * @return mang hai phan tu: [tu ngay, den ngay]
     */
    private LocalDate[] resolveRange(LocalDate fromDate, LocalDate toDate, Model model) {

        LocalDate to = (toDate != null) ? toDate : LocalDate.now();
        LocalDate from = (fromDate != null) ? fromDate : to.minusDays(DEFAULT_RANGE_DAYS - 1L);

        // Nhap nguoc hai dau thi doi cho cho nhau, khong bat nguoi dung nhap lai
        if (from.isAfter(to)) {
            LocalDate swapped = from;
            from = to;
            to = swapped;
        }

        /*
         * BR08-01 — khoang toi da 365 ngay. Cat bot roi bao ro thay vi tu choi hien gi:
         * nguoi dung go nham nam vao o ngay bat dau van thay duoc bao cao, va van biet
         * la he thong da cat.
         */
        long days = ChronoUnit.DAYS.between(from, to) + 1;
        if (days > ReportService.MAX_RANGE_DAYS) {
            from = to.minusDays(ReportService.MAX_RANGE_DAYS - 1L);
            model.addAttribute("errorMessage",
                    "Khoảng thời gian tối đa của một báo cáo là " + ReportService.MAX_RANGE_DAYS
                            + " ngày. Hệ thống đã tự rút gọn về khoảng này.");
        }
        return new LocalDate[]{from, to};
    }

    private void addRange(Model model, LocalDate[] range) {
        model.addAttribute("fromDate", range[0]);
        model.addAttribute("toDate", range[1]);
    }
}
