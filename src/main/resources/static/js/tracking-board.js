/*
 * SCR-10 — bam mot tuyen o bang ben trai thi bang chi tiet ben phai doi ngay, khong tai lai trang.
 *
 * Trang da ve san chi tiet cua MOI tuyen, chi hien tuyen dang chon. Ma tuyen van la lien ket
 * that toi ?route=...: JavaScript loi thi bam vao van tai lai trang va may chu chon dung tuyen.
 * Doi xong thi ghi lai dia chi tren thanh dia chi, de F5 van o dung tuyen vua xem.
 */
(function () {
    'use strict';

    var table = document.querySelector('.tracking-route-table');
    if (!table) {
        return;
    }

    function select(row) {
        var code = row.dataset.route;

        table.querySelectorAll('tbody tr[data-route]').forEach(function (other) {
            var isSelected = other === row;
            var link = other.querySelector('a');
            other.classList.toggle('is-selected', isSelected);
            if (isSelected) {
                link.setAttribute('aria-current', 'true');
            } else {
                link.removeAttribute('aria-current');
            }
        });

        document.querySelectorAll('.tracking-route-detail').forEach(function (detail) {
            detail.hidden = detail.dataset.route !== code;
        });

        history.replaceState(null, '', row.querySelector('a').href);
    }

    // Bam vao dau tren dong cung chon tuyen, khong bat phai nham trung ma tuyen
    table.addEventListener('click', function (event) {
        var row = event.target.closest('tbody tr[data-route]');
        if (!row) {
            return;
        }
        // Ctrl/Shift + bam: de trinh duyet mo tab moi nhu lien ket thuong
        if (event.ctrlKey || event.metaKey || event.shiftKey || event.button !== 0) {
            return;
        }
        event.preventDefault();
        select(row);
    });
})();
