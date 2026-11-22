package com.minhphu.mproute.service;

import com.minhphu.mproute.dto.DriverForm;
import com.minhphu.mproute.dto.UserForm;
import com.minhphu.mproute.entity.Driver;
import com.minhphu.mproute.entity.User;
import com.minhphu.mproute.entity.Vehicle;
import com.minhphu.mproute.entity.enums.RecordStatus;
import com.minhphu.mproute.entity.enums.Role;
import com.minhphu.mproute.entity.enums.UserStatus;
import com.minhphu.mproute.repository.DriverRepository;
import com.minhphu.mproute.repository.VehicleRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Nghiep vu danh muc tai xe (CN-01-03).
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class DriverService {

    private final DriverRepository driverRepository;
    private final UserService userService;
    private final VehicleRepository vehicleRepository;

    @Transactional(readOnly = true)
    public Page<Driver> search(String keyword, RecordStatus status, Pageable pageable) {
        // O tim kiem de trong gui len chuoi rong chu khong phai null.
        // Doi ve null de cau JPQL bo qua dieu kien do
        String normalizedKeyword = (keyword == null || keyword.isBlank()) ? null : keyword.trim();
        return driverRepository.search(normalizedKeyword, status, pageable);
    }

    @Transactional(readOnly = true)
    public Driver getById(Long id) {
        return driverRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy tài xế"));
    }

    /**
     * Tai khoan dang gan voi tai xe, de form sua hien ten dang nhap. Null khi them moi
     * hoac khi tai xe cu chua tung duoc cap tai khoan.
     */
    @Transactional(readOnly = true)
    public User linkedAccountOf(Long driverId) {
        return driverId == null ? null : getById(driverId).getUser();
    }

    /**
     * Danh sach xe do vao o chon "Xe mac dinh".
     *
     * Liet ke ca xe dang bao tri va dang chay: day chi la xe THUONG LAI cua tai xe,
     * khong phai xe duoc phan cho tuyen hom nay. Viec loc xe san sang de chay tuyen
     * lam o man hinh phan tuyen (CBR-05), khong lam o day.
     */
    @Transactional(readOnly = true)
    public List<Vehicle> selectableVehicles() {
        return vehicleRepository.findAll(Sort.by("licensePlate").ascending());
    }

    /**
     * Luu ho so tai xe, va TAO TAI KHOAN DANG NHAP cho tai xe neu chua co.
     *
     * Hai viec nam chung mot giao dich: tai khoan tao xong ma luu ho so loi thi tai khoan
     * cung bi rut lai, khong de sot mot tai khoan mo coi khong gan voi ai — dung loai loi
     * da gap truoc day khi tai khoan va ho so tao o hai man hinh rieng.
     *
     * Tai xe DA co tai khoan thi khong dong vao tai khoan o day: doi mat khau, khoa tai khoan
     * lam o man Tai khoan, mot cho duy nhat cho moi vai tro.
     */
    @Transactional
    public Driver save(DriverForm form) {
        // id null la them moi, co id la sua ban ghi dang co
        Driver driver = (form.getId() == null) ? new Driver() : getById(form.getId());

        driver.setFullName(form.getFullName().trim());
        driver.setPhone(form.getPhone().trim());
        driver.setLicenseNumber(form.getLicenseNumber().trim());
        driver.setStatus(form.getStatus());

        if (driver.getUser() == null && !isBlank(form.getUsername())) {
            driver.setUser(createAccount(form));
        }

        driver.setDefaultVehicle(form.getDefaultVehicleId() == null ? null
                : vehicleRepository.findById(form.getDefaultVehicleId())
                        .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy phương tiện")));

        Driver saved = driverRepository.save(driver);
        log.info("Luu tai xe {} - {}", saved.getFullName(), saved.getPhone());
        return saved;
    }

    /**
     * Doi giua ACTIVE va INACTIVE.
     *
     * CBR-17 / BR01-09: khong co ham xoa cung. Tai xe da chay tuyen cu ma bi xoa thi
     * bao cao cu mat thong tin ai chay tuyen nao. Tai xe INACTIVE la tai xe da nghi viec,
     * khong hien trong o chon luc chot tuyen nua nhung lich su van con.
     */
    @Transactional
    public RecordStatus toggleStatus(Long id) {
        Driver driver = getById(id);
        RecordStatus newStatus = (driver.getStatus() == RecordStatus.ACTIVE)
                ? RecordStatus.INACTIVE
                : RecordStatus.ACTIVE;
        driver.setStatus(newStatus);
        driverRepository.save(driver);
        log.info("Tai xe {} chuyen sang trang thai {}", driver.getFullName(), newStatus);
        return newStatus;
    }

    /**
     * Tao tai khoan vai tro DRIVER cho tai xe, ho ten lay theo ho so tai xe.
     *
     * Di qua UserService.save() chu khong tu dung User o day: ha chu thuong ten dang nhap
     * va bam BCrypt mat khau (CBR-16) chi viet o mot cho, khong co ban thu hai de lech nhau.
     */
    private User createAccount(DriverForm form) {
        UserForm account = new UserForm();
        account.setUsername(form.getUsername());
        account.setFullName(form.getFullName());
        account.setRole(Role.DRIVER);
        account.setStatus(UserStatus.ACTIVE);
        account.setPassword(form.getPassword());

        User saved = userService.save(account);
        log.info("Tao tai khoan {} cho tai xe {}", saved.getUsername(), form.getFullName());
        return saved;
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
