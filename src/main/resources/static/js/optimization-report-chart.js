/*
 * Bieu do cot doi "Muc giam quang duong theo ngay" cua bao cao RPT-03 (CN-08-03).
 *
 * Moi ngay co phan tuyen la mot cap cot: cot xanh la % giam so voi moc A, cot cam la % giam so
 * voi moc B. So lieu doc thang tu bang "Chi tiet theo ngay giao" ben duoi (moi dong <tr> mang
 * data-label / data-a / data-b), nen bieu do va bang khong bao gio lech nhau. Chi ve cac ngay CO
 * trong bang — ngay khong phan tuyen thi khong co gi de so sanh voi moc.
 *
 * Ve muc GIAM chu khong ve quang duong: quang duong len xuong theo so don tung ngay, con muc
 * giam cho thay thuat toan on dinh den dau.
 *
 * Ve lai moi khi khung doi kich thuoc, de chu luon dung co that chu khong co gian theo viewBox.
 * Khong dung thu vien bieu do: trang van ve duoc khi may khong co mang.
 */
(function () {
    'use strict';

    var host = document.getElementById('optimization-chart');
    if (!host) {
        return;
    }

    var SVG_NS = 'http://www.w3.org/2000/svg';

    // Le vung ve (px): ben trai cho nhan "80%", tren cho so tren dau cot, duoi cho nhan ngay
    var PAD_LEFT = 40;
    var PAD_RIGHT = 6;
    var PAD_TOP = 20;
    var PAD_BOTTOM = 26;

    // Be rong uoc luong mot ky tu co 12px, chi de quyet dinh chu co lot vua cho hay khong
    var CHAR_WIDTH = 7;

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

    // Phan tram viet kieu Viet Nam: 59,7%
    function formatPercent(value) {
        return value.toFixed(1).replace('.', ',') + '%';
    }

    function readDays() {
        var source = document.getElementById(host.dataset.source);
        if (!source) {
            return [];
        }
        return Array.prototype.map.call(source.querySelectorAll('tr[data-label]'), function (row) {
            return {
                label: row.dataset.label,
                date: row.dataset.date,
                a: parseFloat(row.dataset.a) || 0,
                b: parseFloat(row.dataset.b) || 0
            };
        });
    }

    /*
     * Truc dung chia 4 khoang deu. Buoc la so "dep" nho nhat >= so lon nhat / 4.
     * Vi du cot cao nhat 71,2%: can buoc >= 17,8 -> 20 -> truc 0, 20, 40, 60, 80%.
     * Muc giam am (sau toi uu dai hon moc) ve sat duong day, so tren cot van ghi dung gia tri.
     */
    function niceStep(rawStep) {
        var steps = [5, 10, 15, 20, 25, 30, 40, 50];
        for (var i = 0; i < steps.length; i++) {
            if (steps[i] >= rawStep) {
                return steps[i];
            }
        }
        return 50;
    }

    var days = readDays();
    if (days.length === 0) {
        return;
    }

    function render() {
        var width = host.clientWidth;
        var height = host.clientHeight;
        if (width === 0 || height === 0) {
            return;
        }

        var maxPercent = 0;
        days.forEach(function (day) {
            maxPercent = Math.max(maxPercent, day.a, day.b);
        });
        var step = niceStep(maxPercent / 4);
        var axisMax = step * 4;

        var plotRight = width - PAD_RIGHT;
        var baseline = height - PAD_BOTTOM;
        var plotHeight = baseline - PAD_TOP;
        var slot = (plotRight - PAD_LEFT) / days.length;

        // Hai cot sat nhau chiem khoang 60% moi o, moi cot toi da 22px cho khong thanh mang
        var gap = 3;
        var barWidth = Math.max(2, Math.min(22, (slot * 0.6 - gap) / 2));

        // So tren dau cot chi ghi khi cot du rong cho hai chu so
        var showValues = barWidth >= 12;
        var tickEvery = Math.max(1, Math.ceil((5 * CHAR_WIDTH + 8) / slot));

        var svg = svgElement('svg', {
            'class': 'bar-chart',
            width: width,
            height: height,
            viewBox: '0 0 ' + width + ' ' + height,
            role: 'img',
            'aria-label': 'Biểu đồ cột mức giảm quãng đường theo ngày so với mốc A và mốc B'
        });

        for (var level = 0; level <= 4; level++) {
            var y = baseline - (level / 4) * plotHeight;
            svg.appendChild(svgElement('line', {
                'class': level === 0 ? 'baseline' : 'grid',
                x1: PAD_LEFT, x2: plotRight, y1: y, y2: y
            }));
            svg.appendChild(svgElement('text', {
                'class': 'axis-label', x: PAD_LEFT - 8, y: y + 4, 'text-anchor': 'end'
            }, (level * step) + '%'));
        }

        days.forEach(function (day, index) {
            var centre = PAD_LEFT + slot * (index + 0.5);

            [
                {value: day.a, x: centre - gap / 2 - barWidth, css: 'bar bar-a', name: 'mốc A'},
                {value: day.b, x: centre + gap / 2, css: 'bar bar-b', name: 'mốc B'}
            ].forEach(function (series) {
                var clamped = Math.max(0, Math.min(series.value, axisMax));
                var barHeight = clamped / axisMax * plotHeight;

                if (barHeight > 0) {
                    var bar = svgElement('rect', {
                        'class': series.css,
                        x: series.x,
                        y: baseline - barHeight,
                        width: barWidth,
                        height: barHeight,
                        rx: Math.min(2, barWidth / 4)
                    });
                    bar.appendChild(svgElement('title', {},
                        day.date + ': giảm ' + formatPercent(series.value) + ' so với ' + series.name));
                    svg.appendChild(bar);
                }

                if (showValues) {
                    svg.appendChild(svgElement('text', {
                        'class': 'bar-value bar-value-small',
                        x: series.x + barWidth / 2,
                        y: baseline - barHeight - 5,
                        'text-anchor': 'middle'
                    }, String(Math.round(series.value))));
                }
            });

            if (index % tickEvery === 0) {
                svg.appendChild(svgElement('text', {
                    'class': 'axis-label', x: centre, y: baseline + 17, 'text-anchor': 'middle'
                }, day.label));
            }
        });

        host.replaceChildren(svg);
    }

    render();

    // Ve lai khi khung doi kich thuoc. Gom nhieu lan doi trong cung mot khung hinh thanh mot lan ve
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
