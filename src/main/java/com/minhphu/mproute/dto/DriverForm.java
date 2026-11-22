package com.minhphu.mproute.dto;

import com.minhphu.mproute.entity.Driver;
import com.minhphu.mproute.entity.enums.RecordStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * Du lieu form them/sua tai xe (CN-01-03).
 */
@Data
public class DriverForm {

    private Long id;

    @NotBlank(message = "Vui lòng nhập họ tên tài xế")
    @Size(max = 100, message = "Họ tên tối đa 100 ký tự")
    private String fullName;

    /*
     * BR01-08: so dien thoai dung 10 chu so va bat dau bang 0.
     *
     * Bieu thuc co hai nhanh: "^$" cho chuoi rong di qua, "^0\d{9}$" la dinh dang that.
     * Vi sao cho chuoi rong di qua: o nay bo trong thi @NotBlank da bao roi, neu @Pattern
     * bao them nua thi man hinh hien chong hai dong loi cho cung mot o.
     * Con so dien thoai sai dinh dang (9 chu so, bat dau bang 9, co chu cai) van bi chan.
     */
    @NotBlank(message = "Vui lòng nhập số điện thoại")
    @Pattern(regexp = "^$|^0\\d{9}$",
            message = "Số điện thoại phải đúng 10 chữ số và bắt đầu bằng số 0")
    private String phone;

    @NotBlank(message = "Vui lòng nhập số giấy phép lái xe")
    @Size(max = 30, message = "Số giấy phép lái xe tối đa 30 ký tự")
    private String licenseNumber;

    /*
     * Tai khoan dang nhap TAO MOI cung luc voi ho so tai xe, khong chon tu danh sach co san.
     *
     * Truoc day form cho chon mot tai khoan da tao o man Tai khoan, va thuc te da xay ra:
     * tao tai khoan xong quen gan, tai xe dang nhap vao chi thay "chua duoc gan ho so".
     * Tao luon o day thi mot lan bam Luu la tai xe co ngay tai khoan cua dung minh.
     *
     * Ba o duoi chi dung khi tai xe CHUA co tai khoan. Tai xe da co thi doi mat khau, khoa
     * tai khoan o man Tai khoan nhu moi tai khoan khac. Bat buoc hay khong phu thuoc dang
     * them hay dang sua nen kiem o DriverController, annotation o day chi kiem dinh dang —
     * cung quy uoc voi UserForm, nhanh "^$" de o trong chi hien mot dong loi.
     */
    @Size(max = 50, message = "Tên đăng nhập tối đa 50 ký tự")
    @Pattern(regexp = "^$|^[a-z0-9._]{3,50}$",
            message = "Tên đăng nhập từ 3 ký tự, chỉ gồm chữ thường không dấu, chữ số, dấu chấm và gạch dưới")
    private String username;

    @Pattern(regexp = "^$|^.{6,72}$", message = "Mật khẩu phải từ 6 đến 72 ký tự")
    private String password;

    private String confirmPassword;

    // Xe thuong lai. Duoc phep de trong, dieu phoi van doi xe khac luc chot tuyen
    private Long defaultVehicleId;

    private RecordStatus status = RecordStatus.ACTIVE;

    public static DriverForm from(Driver driver) {
        DriverForm form = new DriverForm();
        form.setId(driver.getId());
        form.setFullName(driver.getFullName());
        form.setPhone(driver.getPhone());
        form.setLicenseNumber(driver.getLicenseNumber());
        // Xe mac dinh duoc phep NULL nen phai kiem truoc khi lay id.
        // Tai khoan va mat khau co tinh KHONG do ra form, xem ghi chu o UserForm.from()
        form.setDefaultVehicleId(
                driver.getDefaultVehicle() == null ? null : driver.getDefaultVehicle().getId());
        form.setStatus(driver.getStatus());
        return form;
    }
}
