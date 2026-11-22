/*
 * Man xu ly su co (SCR-11): chon mot dong trong bang phuong an thi to dam dong do va chi hien
 * khung mo ta + nut ap dung cua dung phuong an do.
 *
 * Bam vao bat ky cho nao tren dong cung chon duoc, khong bat nham trung nut tron nho xiu.
 * Khung cua phuong an khac an bang thuoc tinh hidden nen form cua no khong bao gio bi gui
 * nham, ke ca o chon tai xe bat buoc cua phuong an A.
 */
(function () {
    'use strict';

    var rows = document.querySelectorAll('.option-row');
    var panels = document.querySelectorAll('.option-detail');
    if (rows.length === 0) {
        return;
    }

    function selectOption(index) {
        rows.forEach(function (row) {
            var isSelected = row.dataset.optionIndex === index;
            row.classList.toggle('is-selected', isSelected);
            var radio = row.querySelector('input[type="radio"]');
            if (radio) {
                radio.checked = isSelected;
            }
        });
        panels.forEach(function (panel) {
            panel.hidden = panel.dataset.optionIndex !== index;
        });
    }

    rows.forEach(function (row) {
        row.addEventListener('click', function () {
            selectOption(row.dataset.optionIndex);
        });
    });
})();
