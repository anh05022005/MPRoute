package com.minhphu.mproute.controller;

import com.minhphu.mproute.dto.DriverForm;
import com.minhphu.mproute.entity.Driver;
import com.minhphu.mproute.entity.enums.RecordStatus;
import com.minhphu.mproute.service.DriverService;
import com.minhphu.mproute.service.UserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * SCR-05 — Danh muc tai xe (CN-01-03).
 *
 * Quan tri vien toan quyen, dieu phoi vien chi xem — xem ghi chu o ProductController.
 */
@Controller
@RequestMapping("/admin/drivers")
@PreAuthorize("hasAnyRole('ADMIN', 'DISPATCHER')")
@RequiredArgsConstructor
public class DriverController {

    private static final int PAGE_SIZE = 15;

    private final DriverService driverService;
    private final UserService userService;

    /** Dung chung cho o loc tren danh sach va o chon trang thai trong form. */
    @ModelAttribute("statuses")
    public RecordStatus[] statuses() {
        return RecordStatus.values();
    }

    @GetMapping
    public String list(@RequestParam(required = false) String keyword,
                       @RequestParam(required = false) RecordStatus status,
                       @RequestParam(defaultValue = "0") int page,
                       Model model) {

        var pageable = PageRequest.of(page, PAGE_SIZE, Sort.by("fullName").ascending());
        Page<Driver> pageResult = driverService.search(keyword, status, pageable);

        model.addAttribute("pageResult", pageResult);
        model.addAttribute("keyword", keyword);
        model.addAttribute("status", status);
        return "admin/drivers";
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/create")
    public String createForm(Model model) {
        model.addAttribute("form", new DriverForm());
        loadSelectOptions(model, null);
        return "admin/driver-form";
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/{id}/edit")
    public String editForm(@PathVariable Long id, Model model) {
        model.addAttribute("form", DriverForm.from(driverService.getById(id)));
        loadSelectOptions(model, id);
        return "admin/driver-form";
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/save")
    public String save(@Valid @ModelAttribute("form") DriverForm form,
                       BindingResult binding,
                       Model model,
                       RedirectAttributes redirectAttributes) {

        boolean isNew = (form.getId() == null);
        // Tai xe da co tai khoan thi bo qua ba o tai khoan, ke ca khi ai do tu gui len
        if (driverService.linkedAccountOf(form.getId()) == null) {
            checkNewAccount(form, binding, isNew);
        }

        if (binding.hasErrors()) {
            // Ve lai form thi phai do lai hai o chon, khong thi chung rong tron
            loadSelectOptions(model, form.getId());
            return "admin/driver-form";
        }

        driverService.save(form);

        redirectAttributes.addFlashAttribute("successMessage",
                isNew ? "Đã thêm tài xế mới." : "Lưu dữ liệu thành công.");
        return "redirect:/admin/drivers";
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/{id}/toggle-status")
    public String toggleStatus(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        RecordStatus newStatus = driverService.toggleStatus(id);
        redirectAttributes.addFlashAttribute("successMessage",
                "Đã chuyển tài xế sang trạng thái: " + newStatus.getDisplayName() + ".");
        return "redirect:/admin/drivers";
    }

    /**
     * Kiem ba o tai khoan dang nhap cua tai xe chua co tai khoan. Kiem o PHIA MAY CHU (CBR-15):
     * giao dien da danh dau required, den duoc day ma thieu nghia la co nguoi gui thang len.
     *
     * Them moi: bat buoc tao tai khoan — moi tai xe phai dang nhap duoc de xem tuyen (BR05-01).
     * Sua tai xe cu chua co tai khoan: de trong ca ba o thi chi luu ho so, go ten dang nhap
     * thi moi tao tai khoan, luc do mat khau tro thanh bat buoc.
     */
    private void checkNewAccount(DriverForm form, BindingResult binding, boolean isNew) {
        boolean hasUsername = form.getUsername() != null && !form.getUsername().isBlank();
        boolean hasPassword = form.getPassword() != null && !form.getPassword().isBlank();

        if (!hasUsername && (isNew || hasPassword)) {
            binding.rejectValue("username", "usernameRequired", "Vui lòng nhập tên đăng nhập cho tài xế");
        }
        // Cot username dat unique: khong chan o day thi MySQL nem loi trung khoa, ra trang 500
        if (hasUsername && userService.isUsernameTaken(form.getUsername(), null)) {
            binding.rejectValue("username", "duplicateName", "Tên đăng nhập này đã có người dùng");
        }
        if (!hasPassword && (isNew || hasUsername)) {
            binding.rejectValue("password", "passwordRequired", "Vui lòng nhập mật khẩu cho tài khoản mới");
        }
        // Go lai mat khau lan hai de bat loi go nham, cung ly do nhu o man Tai khoan
        if (hasPassword && !form.getPassword().equals(form.getConfirmPassword())) {
            binding.rejectValue("confirmPassword", "passwordMismatch", "Hai lần nhập mật khẩu không giống nhau");
        }
    }

    // O chon xe va khoi tai khoan phu thuoc du lieu trong CSDL nen phai nap lai moi lan tra ve form
    private void loadSelectOptions(Model model, Long driverId) {
        model.addAttribute("linkedAccount", driverService.linkedAccountOf(driverId));
        model.addAttribute("vehicles", driverService.selectableVehicles());
    }
}
