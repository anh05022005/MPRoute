/*
 * Bieu do cot "So don theo ngay/tuan/thang" cua bao cao RPT-01 (CN-08-01).
 *
 * Vi sao ve o trinh duyet: bieu do phai co DU MOI KY trong khoang ngay — ngay khong co don van
 * giu cho cua no, nhin vao moi thay duoc khoang trong — kem mot dong "Thang 10 | Thang 11" ben
 * duoi. Ma bang "Don hang theo ky" chi co cac ky CO don. Nen o day lap lai tung ky tu fromDate
 * toi toDate, roi tra so don trong chinh bang do (moi dong <tr> mang data-label / data-count);
 * ky nao khong co dong thi la 0. Nhan ky phai viet giong het ReportService.periodLabel():
 * "dd/MM/yyyy", "Tuần 44/2026", "MM/yyyy".
 *
 * Ve lai moi khi khung doi kich thuoc, de chu tren truc luon dung co that chu khong bi co gian
 * theo viewBox. Khong dung thu vien bieu do: trang van ve duoc khi may khong co mang.
 */
(function () {
    'use strict';

    var host = document.getElementById('order-chart');
    if (!host) {
        return;
    }

    var SVG_NS = 'http://www.w3.org/2000/svg';
    var DAY_MS = 86400000;

    // Le cua vung ve, tinh bang px. Day duoi chua hai dong chu: nhan ky va dong thang/nam
    var PAD_LEFT = 30;
    var PAD_RIGHT = 6;
    var PAD_TOP = 18;
    var PAD_BOTTOM = 46;

    // Be rong uoc luong cua mot ky tu co 12px — chi de quyet dinh chu co lot vua cho hay khong
    var CHAR_WIDTH = 7;

    function pad2(n) {
        return (n < 10 ? '0' : '') + n;
    }

    // Dung gio UTC: cong 1 ngay bang setUTCDate khong bao gio lech vi doi gio mua he cua may
    function parseIsoDate(value) {
        var parts = value.split('-');
        return new Date(Date.UTC(+parts[0], +parts[1] - 1, +parts[2]));
    }

    function formatDayMonthYear(date) {
        return pad2(date.getUTCDate()) + '/' + pad2(date.getUTCMonth() + 1) + '/' + date.getUTCFullYear();
    }

    // Tuan theo chuan ISO nhu WeekFields.ISO o may chu: tuan bat dau thu Hai, tuan 1 la tuan
    // chua ngay thu Nam dau tien cua nam. Doi ve ngay thu Nam cung tuan thi nam cua ngay do
    // chinh la "nam cua tuan" (30/12/2024 thuoc tuan 1 nam 2025)
    function isoWeek(date) {
        var thursday = new Date(date.getTime());
        var dayOfWeek = date.getUTCDay() || 7;
        thursday.setUTCDate(thursday.getUTCDate() + 4 - dayOfWeek);
        var year = thursday.getUTCFullYear();
        var dayOfYear = Math.round((thursday - Date.UTC(year, 0, 1)) / DAY_MS);
        return {week: Math.floor(dayOfYear / 7) + 1, year: year};
    }

    /*
     * Danh sach ky tu fromDate toi toDate. Moi ky co:
     *   key        — trung nhan ky may chu dat, de tra so don trong bang
     *   tick       — chu ngan duoi cot; tickWide — chu dai hon, dung khi cot du rong
     *   groupMonth, groupYear — ky thuoc thang nao (gop theo ngay) hoac nam nao (gop tuan/thang),
     *                cho dong duoi cung
     * Duyet tung ngay roi bo ky trung lien nhau: cach nay dung cho ca tuan lan thang ma khong
     * phai tu tinh ngay dau tuan / dau thang.
     */
    function buildPeriods(from, to, grouping) {
        var periods = [];
        var day = new Date(from.getTime());

        while (day <= to) {
            var month = day.getUTCMonth() + 1;
            var year = day.getUTCFullYear();
            var period;

            if (grouping === 'WEEK') {
                var week = isoWeek(day);
                period = {
                    key: 'Tuần ' + week.week + '/' + week.year,
                    tick: String(week.week),
                    tickWide: 'Tuần ' + week.week,
                    groupMonth: 0,
                    groupYear: week.year
                };
            } else if (grouping === 'MONTH') {
                period = {
                    key: pad2(month) + '/' + year,
                    tick: pad2(month),
                    tickWide: 'Tháng ' + month,
                    groupMonth: 0,
                    groupYear: year
                };
            } else {
                period = {
                    key: formatDayMonthYear(day),
                    tick: pad2(day.getUTCDate()),
                    tickWide: pad2(day.getUTCDate()),
                    groupMonth: month,
                    groupYear: year
                };
            }

            if (periods.length === 0 || periods[periods.length - 1].key !== period.key) {
                periods.push(period);
            }
            day.setUTCDate(day.getUTCDate() + 1);
        }
        return periods;
    }

    /*
     * Gop cac ky lien nhau cung thang (hoac cung nam) thanh mot nhom cho dong duoi cung. Moi
     * nhom co vai cach ghi tu dai toi ngan, luc ve chon cach dai nhat con lot vua be rong nhom.
     * Khoang ngay vat qua hai nam thi nhom dau tien va nhom thang 1 ghi kem nam, cac nhom khac
     * khong can — nhin sang trai la biet dang o nam nao.
     */
    function buildGroups(periods) {
        var multiYear = periods[0].groupYear !== periods[periods.length - 1].groupYear;
        var groups = [];

        periods.forEach(function (period, index) {
            var last = groups[groups.length - 1];
            if (last && last.month === period.groupMonth && last.year === period.groupYear) {
                last.end = index;
                return;
            }

            var month = period.groupMonth;
            var year = period.groupYear;
            var labels;
            if (month === 0) {
                labels = ['Năm ' + year, String(year)];
            } else if (multiYear && (groups.length === 0 || month === 1)) {
                labels = ['Tháng ' + month + '/' + year, 'T' + month + '/' + year, 'T' + month];
            } else {
                labels = ['Tháng ' + month, 'T' + month];
            }
            groups.push({start: index, end: index, month: month, year: year, labels: labels});
        });
        return groups;
    }

    // So don cua tung ky, doc tu bang ben duoi
    function readCounts() {
        var counts = {};
        var source = document.getElementById(host.dataset.source);
        if (source) {
            source.querySelectorAll('tr[data-label]').forEach(function (row) {
                counts[row.dataset.label] = parseInt(row.dataset.count, 10) || 0;
            });
        }
        return counts;
    }

    /*
     * Buoc chia truc dung: truc chi co hai khoang (0, buoc, 2 x buoc) nen buoc phai >= nua so lon
     * nhat, lam tron len mot so "dep" va la so nguyen vi so don khong co phan le.
     * Vi du cot cao nhat 14 don: can buoc >= 7, so dep nho nhat la 8 -> truc 0, 8, 16.
     */
    function niceStep(rawStep) {
        if (rawStep <= 1) {
            return 1;
        }
        var power = Math.pow(10, Math.floor(Math.log10(rawStep)));
        var factors = [1, 1.5, 2, 2.5, 3, 4, 5, 6, 8, 10];
        for (var i = 0; i < factors.length; i++) {
            var step = factors[i] * power;
            if (step >= rawStep && Number.isInteger(step)) {
                return step;
            }
        }
        return 10 * power;
    }

    /*
     * Cot nao duoc ghi nhan ben duoi khi khong du cho ghi het (cu every cot ghi mot).
     * Gop theo ngay thi dem lai tu mung 1 moi thang, de nhan luon roi vao 01, 09, 17... chu khong
     * troi dan sang ngay le; nhan cuoi cua mot thang ma qua sat mung 1 thang sau thi bo.
     */
    function pickTicks(periods, groups, every, byDay) {
        var show = periods.map(function () {
            return every === 1;
        });
        if (every === 1) {
            return show;
        }
        if (!byDay) {
            for (var i = 0; i < periods.length; i += every) {
                show[i] = true;
            }
            return show;
        }
        groups.forEach(function (group, index) {
            var isLastGroup = index === groups.length - 1;
            for (var pos = group.start; pos <= group.end; pos += every) {
                if (!isLastGroup && pos > group.end + 1 - every) {
                    break;
                }
                show[pos] = true;
            }
        });
        return show;
    }

    function svgElement(name, attributes, text) {
        var element = document.createElementNS(SVG_NS, name);
        Object.keys(attributes).forEach(function (key) {
            element.setAttribute(key, attributes[key]);
        });
        if (text !== undefined) {
            element.textContent = text;
        }
        return element;
    }

    function textWidth(text) {
        return text.length * CHAR_WIDTH;
    }

    var grouping = host.dataset.grouping;
    var periods = buildPeriods(parseIsoDate(host.dataset.from), parseIsoDate(host.dataset.to), grouping);
    if (periods.length === 0) {
        return;
    }
    var groups = buildGroups(periods);
    var counts = readCounts();
    var unitName = grouping === 'WEEK' ? 'tuần' : (grouping === 'MONTH' ? 'tháng' : 'ngày');

    function render() {
        var width = host.clientWidth;
        var height = host.clientHeight;
        if (width === 0 || height === 0) {
            return;
        }

        var maxCount = 0;
        periods.forEach(function (period) {
            maxCount = Math.max(maxCount, counts[period.key] || 0);
        });
        var step = niceStep(maxCount / 2);
        var axisMax = step * 2;

        var plotRight = width - PAD_RIGHT;
        var baseline = height - PAD_BOTTOM;
        var plotHeight = baseline - PAD_TOP;
        var slot = (plotRight - PAD_LEFT) / periods.length;
        var barWidth = Math.max(1, Math.min(28, slot * 0.62));

        // Chu duoi cot: dung chu dai neu moi cot du rong, khong thi chu ngan; van chat thi cu
        // cach vai cot moi ghi mot nhan
        var useWide = periods.every(function (period) {
            return textWidth(period.tickWide) + 6 <= slot;
        });
        var longestTick = 0;
        periods.forEach(function (period) {
            longestTick = Math.max(longestTick, textWidth(useWide ? period.tickWide : period.tick));
        });
        var tickEvery = Math.max(1, Math.ceil((longestTick + 6) / slot));
        var showTick = pickTicks(periods, groups, tickEvery, grouping === 'DAY');
        var showValues = slot >= 16;

        var svg = svgElement('svg', {
            'class': 'bar-chart',
            width: width,
            height: height,
            viewBox: '0 0 ' + width + ' ' + height,
            role: 'img',
            'aria-label': 'Biểu đồ cột số đơn theo ' + unitName
        });

        // Duong luoi va nhan truc doc: 0, buoc, 2 x buoc
        for (var level = 0; level <= 2; level++) {
            var y = baseline - (level * step / axisMax) * plotHeight;
            svg.appendChild(svgElement('line', {
                'class': level === 0 ? 'baseline' : 'grid',
                x1: PAD_LEFT, x2: plotRight, y1: y, y2: y
            }));
            svg.appendChild(svgElement('text', {
                'class': 'axis-label', x: PAD_LEFT - 8, y: y + 4, 'text-anchor': 'end'
            }, String(level * step)));
        }

        periods.forEach(function (period, index) {
            var count = counts[period.key] || 0;
            var centre = PAD_LEFT + slot * (index + 0.5);

            if (count > 0) {
                var barHeight = count / axisMax * plotHeight;
                var bar = svgElement('rect', {
                    'class': 'bar',
                    x: centre - barWidth / 2,
                    y: baseline - barHeight,
                    width: barWidth,
                    height: barHeight,
                    rx: Math.min(2, barWidth / 4)
                });
                bar.appendChild(svgElement('title', {}, period.key + ': ' + count + ' đơn'));
                svg.appendChild(bar);

                if (showValues) {
                    svg.appendChild(svgElement('text', {
                        'class': 'bar-value', x: centre, y: baseline - barHeight - 5, 'text-anchor': 'middle'
                    }, String(count)));
                }
            }

            if (showTick[index]) {
                svg.appendChild(svgElement('text', {
                    'class': 'axis-label', x: centre, y: baseline + 17, 'text-anchor': 'middle'
                }, useWide ? period.tickWide : period.tick));
            }
        });

        // Dong thang / nam: vach dung o cot dau tien cua nhom, chu ghi ngay sau vach. Nhom qua
        // hep de ghi ca cach ngan nhat (vi du khoang bat dau tu ngay 31) thi chi ke vach
        groups.forEach(function (group) {
            var x = PAD_LEFT + slot * group.start;
            var groupWidth = slot * (group.end - group.start + 1);
            svg.appendChild(svgElement('line', {
                'class': 'group-tick', x1: x + 0.5, x2: x + 0.5, y1: baseline + 25, y2: baseline + 42
            }));
            var label = group.labels.find(function (candidate) {
                return textWidth(candidate) + 10 <= groupWidth;
            });
            if (label) {
                svg.appendChild(svgElement('text', {
                    'class': 'group-label', x: x + 6, y: baseline + 38
                }, label));
            }
        });

        host.replaceChildren(svg);
    }

    render();

    // Ve lai khi khung doi kich thuoc (keo cua so, the Tong hop cao len). Gom nhieu lan doi
    // trong cung mot khung hinh thanh mot lan ve
    if (window.ResizeObserver) {
        var pending = false;
        new ResizeObserver(function () {
            if (pending) {
                return;
            }
            pending = true;
            requestAnimationFrame(function () {
                pending = false;
                render();
            });
        }).observe(host);
    }
})();
