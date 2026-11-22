/*
 * Hien moi o chon ngay theo kieu dd/mm/yyyy cua nguoi Viet.
 *
 * <input type="date"> tu chon thu tu ngay/thang theo NGON NGU CUA TRINH DUYET, trang web khong
 * dat duoc: Chrome tieng Anh (My) hien 11/21/2026, du trang co lang="vi". Nen o day giu nguyen
 * o goc — van gui yyyy-MM-dd len may chu, van co min/required, van ban su kien change nhu cu —
 * chi lam trong suot phan chu cua no roi dat mot dong chu dd/mm/yyyy de len tren.
 *
 * Vi phan chu goc da an, go phim vao tung o ngay/thang/nam se khong ai thay duoc. Nen o nay
 * chi cho chon bang lich: bam vao o, Space hoac mui ten xuong la mo lich; Backspace/Delete
 * la xoa ngay. Cac phim chu so khac bi bo qua.
 *
 * Chi Chrome/Edge moi cho an phan chu goc (::-webkit-datetime-edit). Trinh duyet khac thi de
 * nguyen o goc, khong phu gi len, keo hai dong chu de len nhau.
 */
(function () {
    'use strict';

    if (!window.CSS || !CSS.supports || !CSS.supports('selector(::-webkit-datetime-edit)')) {
        return;
    }

    // yyyy-MM-dd -> dd/MM/yyyy
    function formatDate(value) {
        var parts = value.split('-');
        return parts.length === 3 ? parts[2] + '/' + parts[1] + '/' + parts[0] : '';
    }

    function openPicker(input) {
        if (input.disabled || input.readOnly || typeof input.showPicker !== 'function') {
            return;
        }
        try {
            input.showPicker();
        } catch (ignored) {
            // Trinh duyet tu choi mo (vi du lich dang mo san) — bam bieu tuong lich van mo duoc
        }
    }

    function clearValue(input) {
        if (input.disabled || input.readOnly || input.value === '') {
            return;
        }
        input.value = '';
        // Gan .value bang tay khong ban su kien, phai tu ban de cac doan JS khac (bo to do loi,
        // cap nhat dong chu) biet o vua doi
        input.dispatchEvent(new Event('input', {bubbles: true}));
        input.dispatchEvent(new Event('change', {bubbles: true}));
    }

    function enhance(input) {
        var wrapper = document.createElement('span');
        wrapper.className = 'date-display';
        input.parentNode.insertBefore(wrapper, input);
        wrapper.appendChild(input);

        var text = document.createElement('span');
        text.className = 'date-display-text';
        text.setAttribute('aria-hidden', 'true');
        wrapper.appendChild(text);

        // Dong chu phai trung khit cho chu goc: cung co chu, cung le trai. O nho o bo loc
        // (form-control-sm) va o to man tai xe khac nhau nen doc tu chinh o do
        var style = getComputedStyle(input);
        text.style.left = (parseFloat(style.paddingLeft) + parseFloat(style.borderLeftWidth)) + 'px';
        text.style.fontSize = style.fontSize;

        function refresh() {
            var hasValue = input.value !== '';
            text.textContent = hasValue ? formatDate(input.value) : 'dd/mm/yyyy';
            text.classList.toggle('is-empty', !hasValue);
            text.style.color = hasValue ? style.color : '';
        }

        input.addEventListener('input', refresh);
        input.addEventListener('change', refresh);
        input.addEventListener('click', function () {
            openPicker(input);
        });
        input.addEventListener('keydown', function (event) {
            if (event.ctrlKey || event.metaKey || event.altKey) {
                return;
            }
            if (event.key === ' ' || event.key === 'ArrowDown') {
                event.preventDefault();
                openPicker(input);
            } else if (event.key === 'Backspace' || event.key === 'Delete') {
                event.preventDefault();
                clearValue(input);
            } else if (event.key.length === 1 || event.key.indexOf('Arrow') === 0) {
                event.preventDefault();
            }
        });
        // Nut Back cua trinh duyet tra lai gia tri cu cho o ma khong ban su kien nao
        window.addEventListener('pageshow', refresh);
        if (input.form) {
            input.form.addEventListener('reset', function () {
                setTimeout(refresh);
            });
        }
        refresh();
    }

    document.querySelectorAll('input[type="date"]').forEach(enhance);
})();
