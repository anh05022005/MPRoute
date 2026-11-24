package com.minhphu.mproute.dto;

import com.minhphu.mproute.entity.enums.IncidentSeverity;
import com.minhphu.mproute.entity.enums.IncidentType;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Du lieu cua bao cao RPT-06 — thong ke su co (CN-08-08).
 *
 * Tra loi hai cau: su co LOAI GI hay xay ra, va moi lan da XU LY THE NAO. Bang chi tiet
 * ben duoi cho thay tung lan cu the, tong lai bao nhieu don bi anh huong va bao nhieu km
 * phat sinh.
 *
 * Gom theo THOI DIEM BAO su co (reported_at), khong theo ngay giao cua tuyen: su co la mot
 * su kien xay ra luc nao thi tinh vao luc do.
 *
 * @param extraDistance tong km phat sinh cua ca ky, luu bang MET nhu moi khoang cach khac
 */
public record IncidentReport(List<IncidentRow> incidents,
                             List<ShareRow> typeRows,
                             List<ShareRow> handlingRows,
                             long incidentCount,
                             long resolvedCount,
                             long affectedOrderCount,
                             double extraDistance,
                             DonutChart typeChart,
                             DonutChart handlingChart) {

    public boolean isEmpty() {
        return incidentCount == 0;
    }

    /**
     * Mot dong cua bang chi tiet.
     *
     * @param handling           phuong an da ap dung, da viet thanh chu de man hinh va file
     *                           Excel doc cung mot cau
     * @param affectedOrderCount so don chua co ket qua luc su co xay ra — xem ReportService
     * @param extraDistance      met; null khi su co khong sinh phuong an (muc nhe) hoac chua xu ly
     */
    public record IncidentRow(Long incidentId,
                              LocalDateTime reportedAt,
                              String routeCode,
                              LocalDate routeDate,
                              IncidentType type,
                              IncidentSeverity severity,
                              String handling,
                              boolean pending,
                              long affectedOrderCount,
                              Double extraDistance) {
    }

    /** Mot dong cua hai bang ty le ben canh bieu do tron. share la phan tram tren tong su co. */
    public record ShareRow(String label, long count, double share, String styleClass) {
    }
}
