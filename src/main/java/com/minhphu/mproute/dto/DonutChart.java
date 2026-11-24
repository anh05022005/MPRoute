package com.minhphu.mproute.dto;

import java.util.List;

/**
 * Bieu do tron cua cac bao cao (RPT-02, RPT-06), ve bang mot vong tron duy nhat.
 *
 * CACH VE: moi mieng la mot the <circle> cung tam, cung ban kinh, chi khac stroke.
 * stroke-dasharray cat vien thanh "phan to mau" va "phan bo trong", con stroke-dashoffset
 * xoay diem bat dau cua mieng do ve dung cho. Cong lai thanh mot hinh tron day du.
 *
 * Vi sao khong ve bang the <path> voi cung tron: cung tron phai tinh sin/cos cho tung
 * diem dau cuoi va phai doi co cung lon hon nua duong tron, sai mot dau la mieng banh
 * lat nguoc. Cach dasharray chi can mot phep nhan, va khong co truong hop dac biet nao.
 *
 * Tach ra khoi DeliveryReport tu khi bao cao su co cung can hai bieu do cung kieu.
 */
public record DonutChart(List<Slice> slices, double circumference) {

    public record Slice(String label, long value, double share, String styleClass,
                        double dashLength, double dashGap, double dashOffset) {
    }

    /** Mot phan cua bieu do truoc khi tinh toa do: nhan, so dem, phan tram, lop mau. */
    public record Part(String label, long value, double share, String styleClass) {
    }
}
