package com.minhphu.mproute.repository;

import com.minhphu.mproute.entity.Incident;
import com.minhphu.mproute.entity.enums.IncidentStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface IncidentRepository extends JpaRepository<Incident, Long> {

    List<Incident> findByRouteId(Long routeId);

    // Man hinh dieu phoi: cac su co dang cho chon phuong an
    List<Incident> findByStatusOrderByReportedAtDesc(IncidentStatus status);

    List<Incident> findByReportedAtBetween(LocalDateTime fromTime, LocalDateTime toTime);

    /**
     * Su co trong ky cho bao cao RPT-06 (CN-08-08), cu nhat truoc. toTime la moc LOAI TRU
     * (0 gio ngay hom sau) de khong sot su co luc 23:59.
     *
     * Chi nap kem TUYEN, KHONG nap kem diem dung (r.stops). Mot tuyen co hai su co thi cau
     * join tra moi diem dung hai lan — moi su co mot dong — va Hibernate don ca hai ban vao
     * danh sach stops cua tuyen do (stops la List, khong loc trung). Da gap that: tuyen 4 diem
     * bi dem thanh 8, "don anh huong" ra gap doi. De stops tu nap rieng theo tung tuyen thi
     * dung, ma so tuyen co su co trong mot ky chi vai chuc nen khong dang ke.
     */
    @Query("""
            SELECT i FROM Incident i
            JOIN FETCH i.route
            WHERE i.reportedAt >= :fromTime AND i.reportedAt < :toTime
            ORDER BY i.reportedAt
            """)
    List<Incident> findForReport(@Param("fromTime") LocalDateTime fromTime,
                                 @Param("toTime") LocalDateTime toTime);
}
