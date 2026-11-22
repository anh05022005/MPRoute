/*
 * Ban do man hinh phan tuyen (CN-03-02, CN-03-09).
 *
 * Ve ba thu, theo dung thu tu tu duoi len de lop tren khong bi che:
 *   1. DUONG DI cua tung tuyen, moi tuyen mot mau (CN-03-09)
 *   2. GHIM DANH SO cua cac diem da co tuyen, mau theo tuyen, so la thu tu giao
 *   3. Kho (o vuong dam) va cac don CHUA xep duoc tuyen (cham xam rong ruot)
 *
 * DIEM DE SAI NHAT: duong di phai lay mang geometry tu OSRM Route API, KHONG duoc noi
 * thang toa do cac khach voi nhau. May chu da lay san va da dao [kinh do, vi do] cua
 * GeoJSON thanh [vi do, kinh do] cua Leaflet, nen o day chi viec ve.
 *
 * Tuyen nao co approximate = true nghia la OSRM khong tra loi va may chu da lui ve doan
 * thang. Ve NET DUT cho truong hop do — nhin la biet ngay day khong phai duong that,
 * khong duoc ve giong het duong that roi de nguoi xem tuong nham (CBR-11).
 *
 * Hai tuyen TRUNG HET duong di (mot khach co hai don, xe dau khong cho het nen don thu hai
 * sang xe khac) thi chia doi net: moi tuyen mot nua be rong, nam sat nhau thanh MOT duong
 * hai mau; ghim cua chung xep canh nhau. Khong lam vay thi tuyen ve sau che khit tuyen ve
 * truoc, ban do chi con mot mau.
 *
 * File nay tach rieng khoi location-picker.js: hai man hinh dung ban do vao hai viec
 * khac han nhau. Ben kia la chon MOT toa do va ghi nguoc vao o nhap, ben nay la hien
 * NHIEU diem chi de nhin.
 */
(function () {
    'use strict';

    var container = document.getElementById('routing-map');
    if (!container) {
        return;   // trang nay khong co ban do phan tuyen
    }

    // Kho Phan Trong Tue — dung lam tam khi chua co diem nao
    var DEFAULT_CENTER = [20.9497, 105.8172];
    var DEFAULT_ZOOM = 12;

    var CUSTOMER_COLOR = '#1E77BF';
    var UNASSIGNED_COLOR = '#8B97A5';

    // Be rong mot duong di binh thuong. Tuyen trung duong voi tuyen khac chi duoc mot phan
    // be rong nay, de ca bo van day dung bang mot duong
    var LINE_WEIGHT = 4;
    // Khe ho giua hai ghim dat canh nhau
    var PIN_GAP = 2;

    /*
     * Polyline ve lech sang ngang mot so pixel co dinh — dung cho tung nua cua duong bi chia
     * doi.
     *
     * Lech tinh bang PIXEL chu khong bang met: phong to hay thu nho thi hai nua van nam sat
     * nhau. Vi vay phai lech SAU buoc doi toa do sang pixel (_projectLatlngs) — Leaflet goi
     * lai buoc nay moi lan doi muc phong to, nen net tu ve lai dung cho.
     */
    var OffsetPolyline = L.Polyline.extend({
        options: { offset: 0 },

        _projectLatlngs: function (latlngs, result, projectedBounds) {
            if (!this.options.offset || !(latlngs[0] instanceof L.LatLng)) {
                L.Polyline.prototype._projectLatlngs.call(this, latlngs, result, projectedBounds);
                return;
            }
            var leafletMap = this._map;
            var projected = latlngs.map(function (latlng) {
                return leafletMap.latLngToLayerPoint(latlng);
            });
            var shifted = offsetPoints(projected, latlngs, this.options.offset);
            shifted.forEach(function (point) {
                projectedBounds.extend(point);
            });
            result.push(shifted);
        }
    });

    var points = readJson('map-points-data');
    var routeLines = readJson('route-lines-data');

    /*
     * File nay dung chung cho man phan tuyen va man su co. Chi man phan tuyen:
     *   - ve don cho bang cham XAM ngay tu dau, khop chu thich "Chua xep tuyen";
     *   - ve kho co hinh ngoi nha va ten kho.
     * Man su co giu nguyen kieu cu: o do cham la diem con phai giao, va "vi tri su co" cung
     * duoc ve bang o vuong dam nhu kho — gan ngoi nha va ten len no la sai nghia.
     */
    var isRoutingScreen = container.dataset.screen === 'routing';
    var mutedPending = isRoutingScreen || routeLines.length > 0;

    var map = L.map('routing-map').setView(DEFAULT_CENTER, DEFAULT_ZOOM);
    // Nen OpenStreetMap chuan — vi sao khong dung CARTO, xem location-picker.js
    L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
        maxZoom: 19,
        attribution: '&copy; OpenStreetMap'
    }).addTo(map);

    // Gom toa do cua moi thu da ve de phong ban do vua khit o cuoi
    var drawnCoordinates = [];

    drawRoutes();
    drawPoints();
    fitToEverything();

    /** Doc khoi JSON do may chu dat san trong trang. */
    function readJson(elementId) {
        var block = document.getElementById(elementId);
        if (!block) {
            return [];
        }
        try {
            return JSON.parse(block.textContent) || [];
        } catch (ex) {
            console.warn('Du lieu ban do khong doc duoc (' + elementId + '):', ex);
            return [];
        }
    }

    // ==================== CN-03-09 duong di tung tuyen ====================

    function drawRoutes() {
        var strips = splitSharedPaths(routeLines);

        // Net chia doi ve SAU CUNG: doan ra khoi kho tuyen nao cung di chung, ve truoc thi
        // net day cua tuyen khac de len, mat han mot nua mau
        routeLines.map(function (line, index) {
            return index;
        }).sort(function (left, right) {
            return strips[right].weight - strips[left].weight;
        }).forEach(function (index) {
            drawPath(routeLines[index], strips[index]);
        });

        var pins = [];
        routeLines.forEach(function (line) {
            groupByLocation(line.stops || []).forEach(function (group) {
                pins.push({ line: line, group: group, label: sequenceLabel(group) });
            });
        });
        // Xep ghim sau khi da gom du ghim cua MOI tuyen: phai biet cho nay co bao nhieu
        // tuyen cung dung thi moi chia duoc vi tri
        placeSideBySide(pins);
        pins.forEach(drawPin);
    }

    /**
     * Be rong va do lech cua tung tuyen, cung thu tu voi routeLines.
     *
     * Tuyen khong trung duong voi ai: du be rong, nam dung tim duong nhu cu. Nhom k tuyen
     * trung HET duong di: moi tuyen rong 1/k, xep sat nhau quanh tim duong. Hai tuyen thi
     * moi tuyen rong 2px, lech -1px va +1px — ca bo rong 4px, dung bang mot duong.
     *
     * Chi gom nhung tuyen trung toan bo duong. Doan ra khoi kho thi tuyen nao cung di chung,
     * chia net o do thi 5 tuyen moi tuyen con 0,8px, khong con nhin ra mau.
     */
    function splitSharedPaths(lines) {
        var indexesByPath = {};
        lines.forEach(function (line, index) {
            var key = (line.path || []).map(function (coordinate) {
                return coordinate[0].toFixed(6) + ',' + coordinate[1].toFixed(6);
            }).join(';');
            (indexesByPath[key] = indexesByPath[key] || []).push(index);
        });

        var strips = [];
        Object.keys(indexesByPath).forEach(function (key) {
            var group = indexesByPath[key];
            var weight = LINE_WEIGHT / group.length;
            group.forEach(function (lineIndex, position) {
                strips[lineIndex] = {
                    weight: weight,
                    offset: (position - (group.length - 1) / 2) * weight
                };
            });
        });
        return strips;
    }

    /**
     * Doi mot day diem (toa do pixel) sang ngang `offset` pixel. `latlngs` la toa do goc cua
     * chinh cac diem do, dung de nhan ra doan duong da di qua.
     *
     * Moi dinh duoc day theo trung binh phap tuyen cua hai doan ke no, keo dai them o goc
     * cua de hai doan sau khi lech van noi khit nhau.
     */
    function offsetPoints(points, latlngs, offset) {
        /*
         * Phap tuyen tung doan: mac dinh la phia BEN TRAI huong di — truc y man hinh huong
         * xuong nen do la (dy, -dx) — nhan voi `side` (+1 / -1).
         *
         * Xe thuong di va ve tren cung mot doan duong (quay dau o nha khach, hoac doan sat
         * kho). Ben trai luc di la ben phai luc ve, nen giu nguyen "ben trai" thi nua mau cua
         * tuyen A luc di va nua mau cua tuyen B luc ve rot vao cung mot phia, tuyen ve sau lai
         * che mat tuyen ve truoc. Vi vay ghi nho phia da dung cho tung doan; gap lai doan do
         * theo chieu nguoc thi lat `side` de nam dung phia cu tren mat dat.
         */
        var sideBySegment = {};
        var side = 1;
        var normals = [];
        for (var i = 0; i < points.length - 1; i++) {
            var from = locationKey(latlngs[i]);
            var to = locationKey(latlngs[i + 1]);
            if (sideBySegment[to + '>' + from] !== undefined) {
                side = -sideBySegment[to + '>' + from];
            } else if (sideBySegment[from + '>' + to] !== undefined) {
                side = sideBySegment[from + '>' + to];
            }
            sideBySegment[from + '>' + to] = side;

            var dx = points[i + 1].x - points[i].x;
            var dy = points[i + 1].y - points[i].y;
            var length = Math.sqrt(dx * dx + dy * dy);
            // Hai diem roi vao cung mot pixel thi doan khong co huong, muon phap tuyen ben canh
            normals.push(length > 0 ? L.point(side * dy / length, -side * dx / length) : null);
        }
        fillGaps(normals);
        if (normals.length === 0 || !normals[0]) {
            return points;
        }

        return points.map(function (point, index) {
            var before = normals[index - 1] || normals[index];
            var after = normals[index] || normals[index - 1];
            var sumX = before.x + after.x;
            var sumY = before.y + after.y;
            var sumLength = Math.sqrt(sumX * sumX + sumY * sumY);
            if (sumLength < 1e-6) {
                return point.add(before.multiplyBy(offset));
            }
            // sumLength / 2 = cos(nua goc giua hai phap tuyen). Chia cho no de dinh o goc cua
            // van cach ca hai doan dung `offset`; chan o 0.5 de goc qua nhon khong vot xa
            // qua 2 lan offset
            var scale = offset / Math.max(sumLength / 2, 0.5);
            return point.add(L.point(sumX / sumLength * scale, sumY / sumLength * scale));
        });
    }

    function drawPath(line, strip) {
        if (!line.path || line.path.length < 2) {
            return;
        }

        var polyline = new OffsetPolyline(line.path, {
            color: line.color,
            weight: strip.weight,
            opacity: 0.85,
            offset: strip.offset,
            // Net dut = duong nay chi la doan thang noi diem, khong phai duong di that
            dashArray: line.approximate ? '6, 6' : null
        }).addTo(map);

        polyline.bindTooltip(escapeHtml(line.code) + ' — ' + escapeHtml(line.licensePlate)
            + (line.approximate ? '<br>Đường thẳng xấp xỉ, OSRM không chạy' : ''),
            { sticky: true });

        line.path.forEach(function (coordinate) {
            drawnCoordinates.push(coordinate);
        });
    }

    /**
     * Ghim danh so thu tu giao, to mau theo tuyen.
     *
     * So tren ghim chinh la cot "#" cua bang ket qua ben canh, nho vay dieu phoi vien doi
     * chieu duoc bang voi ban do ma khong phai dem tay.
     *
     * Nhieu don cua CUNG mot khach (cung toa do) nam lien nhau trong tuyen thi ve chung MOT
     * ghim "2–4". Ve rieng tung ghim thi ba ghim chong khit len nhau, chi doc duoc so tren
     * cung, nguoi xem tuong diem 2 va 3 bi mat.
     */
    function drawPin(pin) {
        var first = pin.group[0];
        var marker = L.marker([first.latitude, first.longitude], {
            icon: stopIcon(pin.label, pin.line.color, pin.shiftX),
            zIndexOffset: 500
        }).addTo(map);

        var text = pin.group.map(function (stop) {
            var lines = '<strong>' + escapeHtml(stop.customerName) + '</strong>'
                + '<br>' + escapeHtml(pin.line.code) + ' · điểm ' + stop.sequence
                + ' · ' + escapeHtml(stop.orderCode);
            if (stop.estimatedArrival) {
                lines += '<br>Dự kiến ' + escapeHtml(stop.estimatedArrival);
            }
            return lines;
        }).join('<hr class="my-1">');
        marker.bindTooltip(text, { direction: 'top' });

        drawnCoordinates.push([first.latitude, first.longitude]);
    }

    /**
     * Nhieu TUYEN cung dung o mot cho thi xep ghim cua chung thanh hang ngang canh nhau, tam
     * ca hang van nam dung toa do. Ghi vao moi ghim do lech ngang shiftX (pixel); cho chi co
     * mot ghim thi shiftX = 0, nam dung cho cu.
     */
    function placeSideBySide(pins) {
        var pinsByLocation = {};
        pins.forEach(function (pin) {
            var key = locationKey(pin.group[0]);
            (pinsByLocation[key] = pinsByLocation[key] || []).push(pin);
        });

        Object.keys(pinsByLocation).forEach(function (key) {
            var row = pinsByLocation[key];
            var totalWidth = PIN_GAP * (row.length - 1);
            row.forEach(function (pin) {
                totalWidth += pinWidth(pin.label);
            });

            var left = -totalWidth / 2;
            row.forEach(function (pin) {
                var width = pinWidth(pin.label);
                pin.shiftX = left + width / 2;
                left += width + PIN_GAP;
            });
        });
    }

    /**
     * Lam tron 6 chu so ~ 10 cm: hai diem lech nhau it hon vay coi nhu cung mot cho.
     * Nhan ca diem dung ({latitude, longitude}) lan L.LatLng ({lat, lng}).
     */
    function locationKey(location) {
        var latitude = location.lat !== undefined ? location.lat : location.latitude;
        var longitude = location.lng !== undefined ? location.lng : location.longitude;
        return latitude.toFixed(6) + ',' + longitude.toFixed(6);
    }

    /** Doan dai 0 (null) muon phap tuyen cua doan gan nhat phia truoc, khong co thi phia sau. */
    function fillGaps(normals) {
        for (var i = 1; i < normals.length; i++) {
            normals[i] = normals[i] || normals[i - 1];
        }
        for (var j = normals.length - 2; j >= 0; j--) {
            normals[j] = normals[j] || normals[j + 1];
        }
    }

    /** Gom cac diem trung toa do, giu thu tu giao. */
    function groupByLocation(stops) {
        var groups = [];
        var groupByKey = {};
        stops.forEach(function (stop) {
            var key = locationKey(stop);
            if (!groupByKey[key]) {
                groupByKey[key] = [];
                groups.push(groupByKey[key]);
            }
            groupByKey[key].push(stop);
        });
        return groups;
    }

    /** "3" cho mot diem, "2–4" khi cac so lien nhau, "2,5" khi xe quay lai cung cho sau. */
    function sequenceLabel(group) {
        var sequences = group.map(function (stop) {
            return stop.sequence;
        });
        if (sequences.length === 1) {
            return String(sequences[0]);
        }
        var consecutive = sequences.every(function (value, index) {
            return index === 0 || value === sequences[index - 1] + 1;
        });
        return consecutive
            ? sequences[0] + '–' + sequences[sequences.length - 1]
            : sequences.join(',');
    }

    /**
     * Ghim tron co so ben trong, dung divIcon vi Leaflet khong ve san kieu nay. Nhan dai
     * ("2–4") thi ghim gian thanh hinh vien thuoc; uoc do rong de tam ghim van dung toa do.
     */
    function stopIcon(label, color, shiftX) {
        var width = pinWidth(label);
        return L.divIcon({
            className: '',
            html: '<div class="route-pin" style="background:' + color + '">' + escapeHtml(label) + '</div>',
            iconSize: [width, 24],
            // Diem neo lui sang trai bao nhieu thi ghim dich sang phai bay nhieu
            iconAnchor: [width / 2 - shiftX, 12],
            // Tooltip hien ngay tren ghim nay, khong lech ve tam ca hang ghim
            tooltipAnchor: [shiftX, 0]
        });
    }

    function pinWidth(label) {
        return Math.max(24, 10 + label.length * 7);
    }

    // ==================== CN-03-02 kho va don chua xep tuyen ====================

    function drawPoints() {
        points.forEach(function (point) {
            var marker = point.depot ? depotMarker(point) : unassignedMarker(point);
            marker.addTo(map);

            /*
             * Tooltip chu khong phai popup: re chuot la hien, khong phai bam.
             * Dieu phoi vien quet mat qua ca vung ban do de tim diem le loi, bam tung
             * cai mot thi cham.
             */
            marker.bindTooltip(tooltipHtml(point), { direction: 'top' });
            drawnCoordinates.push([point.latitude, point.longitude]);
        });
    }

    /**
     * Kho ve thanh o vuong dam co hinh ngoi nha de phan biet ngay voi ghim khach (docs/05).
     * Ten kho luon hien ben duoi: moi tuyen deu xuat phat va quay ve day, la diem moc de nhin.
     */
    function depotMarker(point) {
        var icon = isRoutingScreen
            ? L.divIcon({
                className: '',
                html: '<div class="depot-pin">'
                    + '<svg viewBox="0 0 16 16" aria-hidden="true"><path d="M8 2 1.5 8H4v6h8V8h2.5z"/></svg>'
                    + '<span class="depot-pin-label">' + escapeHtml(point.name) + '</span>'
                    + '</div>',
                iconSize: [26, 26],
                iconAnchor: [13, 13]
            })
            : L.divIcon({
                className: '',
                html: '<div style="width:16px;height:16px;background:#0B2C4A;'
                    + 'border:2px solid #fff;box-shadow:0 0 3px rgba(0,0,0,.6);"></div>',
                iconSize: [16, 16],
                iconAnchor: [8, 8]
            });
        return L.marker([point.latitude, point.longitude], { icon: icon, zIndexOffset: 1000 });
    }

    /**
     * Don chua xep duoc vao tuyen nao: cham RONG RUOT mau xam.
     *
     * Co y ve khac han ghim danh so — chua co tuyen nghia la chua co ai di giao, dieu phoi
     * vien phai nhin ra ngay chu khong de lan vao dam diem da xep (CN-03-14).
     */
    function unassignedMarker(point) {
        return L.circleMarker([point.latitude, point.longitude], {
            radius: 7,
            color: mutedPending ? UNASSIGNED_COLOR : CUSTOMER_COLOR,
            weight: 2,
            fillColor: '#fff',
            fillOpacity: mutedPending ? 1 : 0.9
        });
    }

    /*
     * Dung chuoi tooltip bang cach noi chuoi HTML, nhung ten khach do nguoi dung nhap
     * nen phai thay the cac ky tu dac biet truoc — khong lam la mo duong cho ma doc
     * chay ngay tren man hinh dieu phoi.
     */
    function tooltipHtml(point) {
        var title = '<strong>' + escapeHtml(point.name) + '</strong>';
        return point.description ? title + '<br>' + escapeHtml(point.description) : title;
    }

    function fitToEverything() {
        if (drawnCoordinates.length === 0) {
            return;
        }
        // Chua thua vien 30px de ghim o mep khong bi cat mat mot nua
        map.fitBounds(L.latLngBounds(drawnCoordinates), { padding: [30, 30] });
    }

    function escapeHtml(text) {
        var holder = document.createElement('div');
        holder.textContent = text == null ? '' : text;
        return holder.innerHTML;
    }
})();
