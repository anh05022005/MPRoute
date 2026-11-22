/*
 * Danh sach su co (CN-06-06): loc theo trang thai, khoang ngay, loai su co va chia trang
 * ngay tren trinh duyet.
 *
 * Vi sao loc o day chu khong o may chu: IncidentController dua san toan bo su co va khong
 * nhan tham so loc, ma man nay chi doi giao dien. Moi dong <tr> mang san du lieu can loc
 * trong data-status / data-type / data-date (yyyy-MM-dd).
 *
 * Bam Loc khong tai lai trang nhung van ghi dieu kien len dia chi (history.replaceState): tai
 * lai trang thi Thymeleaf doc lai cac tham so do vao o loc, file nay loc lai y nhu cu.
 */
(function () {
    'use strict';

    var form = document.getElementById('incident-filter-form');
    var tbody = document.getElementById('incident-rows');
    var pager = document.getElementById('incident-pager');
    var summary = document.getElementById('incident-summary');
    var noMatchRow = document.getElementById('incident-no-match');
    if (!form || !tbody || !pager) {
        return;
    }

    // Cung so dong moi trang voi danh sach don hang
    var PAGE_SIZE = 15;
    var FILTER_FIELDS = ['status', 'fromDate', 'toDate', 'type'];

    var rows = Array.prototype.slice.call(tbody.querySelectorAll('tr[data-status]'));
    var currentPage = Math.max(parseInt(new URLSearchParams(window.location.search).get('page'), 10) || 0, 0);

    function readFilter() {
        var filter = {};
        FILTER_FIELDS.forEach(function (name) {
            filter[name] = form.elements[name].value;
        });
        return filter;
    }

    function matches(row, filter) {
        if (filter.status && row.dataset.status !== filter.status) {
            return false;
        }
        if (filter.type && row.dataset.type !== filter.type) {
            return false;
        }
        // Ngay dang yyyy-MM-dd nen so sanh chuoi la so sanh dung thu tu ngay
        if (filter.fromDate && row.dataset.date < filter.fromDate) {
            return false;
        }
        if (filter.toDate && row.dataset.date > filter.toDate) {
            return false;
        }
        return true;
    }

    function pageItem(label, page, disabled, active, ariaLabel) {
        var item = document.createElement('li');
        item.className = 'page-item' + (disabled ? ' disabled' : '') + (active ? ' active' : '');
        var link = document.createElement('a');
        link.className = 'page-link';
        link.href = '#';
        link.textContent = label;
        if (ariaLabel) {
            link.setAttribute('aria-label', ariaLabel);
        }
        link.addEventListener('click', function (event) {
            event.preventDefault();
            if (!disabled && !active) {
                currentPage = page;
                render();
                updateAddress();
            }
        });
        item.appendChild(link);
        return item;
    }

    function render() {
        var filter = readFilter();
        var matched = rows.filter(function (row) {
            return matches(row, filter);
        });

        var totalPages = Math.max(Math.ceil(matched.length / PAGE_SIZE), 1);
        // Loc lai ra it dong hon thi trang dang dung co the khong con ton tai
        currentPage = Math.min(currentPage, totalPages - 1);
        var start = currentPage * PAGE_SIZE;
        var end = start + PAGE_SIZE;

        rows.forEach(function (row) {
            row.hidden = true;
        });
        matched.forEach(function (row, index) {
            row.hidden = index < start || index >= end;
        });

        if (noMatchRow) {
            noMatchRow.hidden = rows.length === 0 || matched.length > 0;
        }
        if (summary) {
            summary.textContent = rows.length === 0 ? ''
                : 'Tổng ' + matched.length + ' sự cố' + (totalPages > 1
                    ? ' — trang ' + (currentPage + 1) + '/' + totalPages : '');
        }

        // Giong fragments/pagination.html: chi mot trang thi khong ve thanh phan trang
        pager.textContent = '';
        if (totalPages <= 1) {
            return;
        }
        pager.appendChild(pageItem('«', currentPage - 1, currentPage === 0, false, 'Trang trước'));
        for (var page = 0; page < totalPages; page++) {
            pager.appendChild(pageItem(String(page + 1), page, false, page === currentPage));
        }
        pager.appendChild(pageItem('»', currentPage + 1, currentPage === totalPages - 1, false, 'Trang sau'));
    }

    function updateAddress() {
        var params = new URLSearchParams();
        var filter = readFilter();
        FILTER_FIELDS.forEach(function (name) {
            if (filter[name]) {
                params.set(name, filter[name]);
            }
        });
        if (currentPage > 0) {
            params.set('page', String(currentPage));
        }
        var query = params.toString();
        window.history.replaceState(null, '', window.location.pathname + (query ? '?' + query : ''));
    }

    form.addEventListener('submit', function (event) {
        event.preventDefault();
        // Doi dieu kien loc thi ket qua khac han, quay ve trang dau
        currentPage = 0;
        render();
        updateAddress();
    });

    render();
})();
