/*
 * Hai man hinh tai xe: Tuyen hom nay (SCR-12) va Lich su tuyen (CN-05-11).
 *
 * Moi thu o day chi la an / hien tren trang da ve san tu may chu:
 *   1. Nut menu goc phai
 *   2. Bam ten mot diem giao de mo / dong thong tin cua diem do
 *   3. Tam truot tu duoi len cho Giao that bai / Hoan / Bao su co
 *   4. Lay toa do GPS dien vao form truoc khi gui (BR05-08)
 *   5. Mo o bat buoc theo lua chon: ly do "Khac" (BR05-06, BR06-01), muc do su co (BR06-04)
 *   6. Man lich su: o tim kiem va xem lai mot ngay
 *
 * Phan 4, 5 la TIEN NGHI. May chu van chan lai bang dung luat do o DeliveryService va
 * IncidentService — tat JavaScript roi gui thang len van bi tu choi (CBR-15).
 */
(function () {
    'use strict';

    setUpMenu();
    setUpStopToggles();
    setUpSheets();
    setUpRequiredChoices();
    setUpFailureReason();
    setUpIncidentForm();
    askForPosition();
    setUpHistory();

    // ==================== 1. Menu ====================

    function setUpMenu() {
        var toggle = document.querySelector('.driver-menu-toggle');
        if (!toggle) {
            return;
        }
        var panel = document.getElementById(toggle.getAttribute('aria-controls'));
        var backdrop = toggle.parentElement.querySelector('.driver-menu-backdrop');

        function setOpen(open) {
            panel.hidden = !open;
            backdrop.hidden = !open;
            toggle.setAttribute('aria-expanded', String(open));
        }

        toggle.addEventListener('click', function () {
            setOpen(panel.hidden);
        });
        backdrop.addEventListener('click', function () {
            setOpen(false);
        });
        document.addEventListener('keydown', function (event) {
            if (event.key === 'Escape' && !panel.hidden) {
                setOpen(false);
                toggle.focus();
            }
        });
    }

    // ==================== 2. Mo / dong tung diem giao ====================

    /*
     * Khong dung collapse cua Bootstrap: o day chi can dao thuoc tinh hidden, va giu
     * aria-expanded tren nut de CSS xoay mui ten theo — mot nguon trang thai duy nhat.
     */
    function setUpStopToggles() {
        document.querySelectorAll('.driver-stop-head').forEach(function (head) {
            var body = document.getElementById(head.getAttribute('aria-controls'));
            if (!body) {
                return;
            }
            head.addEventListener('click', function () {
                var open = head.getAttribute('aria-expanded') !== 'true';
                head.setAttribute('aria-expanded', String(open));
                body.hidden = !open;
            });
        });
    }

    // ==================== 3. Tam truot tu duoi len ====================

    function setUpSheets() {
        var openSheet = null;
        var opener = null;

        function open(layer, button) {
            close();
            openSheet = layer;
            opener = button;
            layer.hidden = false;
            document.body.classList.add('driver-sheet-open');
            layer.querySelector('.driver-sheet').focus();
        }

        function close() {
            if (!openSheet) {
                return;
            }
            openSheet.hidden = true;
            openSheet = null;
            document.body.classList.remove('driver-sheet-open');
            if (opener) {
                opener.focus();
                opener = null;
            }
        }

        document.querySelectorAll('[data-sheet-open]').forEach(function (button) {
            var layer = document.getElementById(button.getAttribute('data-sheet-open'));
            if (layer) {
                button.addEventListener('click', function () {
                    open(layer, button);
                });
            }
        });

        // Bam Huy hoac bam ra vung toi phia tren deu dong, nhung KHONG xoa lua chon da nhap:
        // tai xe lo tay dong thi mo lai van con nguyen
        document.querySelectorAll('[data-sheet-close]').forEach(function (element) {
            element.addEventListener('click', close);
        });

        document.addEventListener('keydown', function (event) {
            if (event.key === 'Escape') {
                close();
            }
        });
    }

    // ==================== 5. Nhom nut chon bat buoc ====================

    /*
     * Nhom radio KHONG dat required: form-validation.js kiem tung o mot, nen se bao loi duoi
     * MOI nut tron chua chon. O day kiem ca nhom mot lan va hien dung mot dong chu do.
     */
    function setUpRequiredChoices() {
        document.querySelectorAll('fieldset[data-choice-message]').forEach(function (group) {
            var form = group.closest('form');

            function clear() {
                var error = group.querySelector('.driver-choice-error');
                if (error) {
                    error.remove();
                }
            }

            form.addEventListener('submit', function (event) {
                if (group.querySelector('input[type="radio"]:checked')) {
                    return;
                }
                // Nhom phia tren da chan roi thi giu con tro o nhom do, dung nhay xuong nhom duoi
                var firstError = !event.defaultPrevented;
                event.preventDefault();
                clear();
                var error = document.createElement('div');
                error.className = 'driver-choice-error';
                error.textContent = group.getAttribute('data-choice-message');
                group.appendChild(error);
                if (firstError) {
                    group.querySelector('input[type="radio"]').focus();
                }
            });

            group.addEventListener('change', clear);
        });
    }

    function setRequired(input, mark, required) {
        input.required = required;
        if (mark) {
            mark.hidden = !required;
        }
        if (!required && input.classList.contains('is-invalid')) {
            // Bo bat buoc thi bo luon dong chu do dang treo duoi o
            input.dispatchEvent(new Event('input', { bubbles: true }));
        }
    }

    // BR05-06 — ly do "Khac" thi bat buoc mo ta
    function setUpFailureReason() {
        var note = document.querySelector('.failure-note');
        if (!note) {
            return;
        }
        var mark = document.querySelector('.failure-note-mark');
        document.querySelectorAll('.failure-reason').forEach(function (radio) {
            radio.addEventListener('change', function () {
                setRequired(note, mark, radio.value === 'OTHER');
            });
        });
    }

    // BR06-01, BR06-04 — bieu mau bao su co
    function setUpIncidentForm() {
        var note = document.querySelector('.incident-note');
        if (!note) {
            return;   // tuyen chua chay thi khong co nut bao su co
        }
        var noteMark = document.querySelector('.incident-note-mark');
        var delayBox = document.querySelector('.incident-delay-box');
        var delay = document.querySelector('.incident-delay');
        var stopBox = document.querySelector('.incident-stop-box');

        // BR06-01 — loai "Khac" thi bat buoc mo ta
        document.querySelectorAll('.incident-type').forEach(function (radio) {
            radio.addEventListener('change', function () {
                setRequired(note, noteMark, radio.value === 'OTHER');
            });
        });

        // BR06-04 — "Van tiep tuc duoc" thi bat buoc nhap so phut cham tre.
        // "Khong the tiep tuc" thi bao truoc cho tai xe biet xe se sang Bao tri.
        document.querySelectorAll('.incident-severity').forEach(function (radio) {
            radio.addEventListener('change', function () {
                var canContinue = radio.value === 'CAN_CONTINUE';
                delayBox.hidden = !canContinue;
                setRequired(delay, null, canContinue);
                stopBox.hidden = canContinue;
            });
        });
    }

    // ==================== 4. BR05-08 toa do luc bam nut ====================

    /**
     * Hoi vi tri MOT LAN ngay khi mo trang roi dien san vao moi form.
     *
     * Hoi truoc chu khong hoi luc bam nut, vi hai ly do:
     *   - trinh duyet hoi quyen bang mot hop thoai, bat tai xe cho no giua luc bam "Da giao"
     *     la lam cham dung luc anh ta dang voi
     *   - lay toa do co the mat vai giay; bam nut xong ma phai cho thi tai xe se bam lan nua
     *
     * KHONG CHAN VIEC GUI khi khong lay duoc toa do. Trinh duyet co the tu choi quyen, dien
     * thoai co the dang trong ham, va tai xe thi van dang dung truoc cua hang can bao ket qua.
     * Toa do la thu tot-neu-co, khong phai dieu kien.
     */
    function askForPosition() {
        var forms = document.querySelectorAll('.needs-position');
        if (forms.length === 0 || !navigator.geolocation) {
            return;
        }

        navigator.geolocation.getCurrentPosition(function (position) {
            forms.forEach(function (form) {
                setValue(form, '.position-latitude', position.coords.latitude);
                setValue(form, '.position-longitude', position.coords.longitude);
            });
        }, function (error) {
            // Nuot loi co chu dich, chi ghi log de con biet vi sao cot toa do trong
            console.warn('Khong lay duoc vi tri:', error.message);
        }, { enableHighAccuracy: true, timeout: 10000, maximumAge: 60000 });
    }

    function setValue(form, selector, value) {
        var input = form.querySelector(selector);
        if (input) {
            input.value = value;
        }
    }

    // ==================== 6. Man lich su ====================

    function setUpHistory() {
        var listView = document.querySelector('.history-list-view');
        if (!listView) {
            return;
        }
        var details = document.querySelectorAll('.history-detail');
        var back = document.querySelector('.driver-back');
        var backHref = back.getAttribute('href');
        var openedFromList = false;

        setUpHistorySearch(listView);

        /*
         * Ngay dang xem nam tren dia chi (#route-12) chu khong chi trong bien JavaScript: nut
         * Back cua dien thoai dua ve danh sach, va tai lai trang van mo dung ngay do.
         */
        function render() {
            var match = /^#route-(\d+)$/.exec(location.hash);
            var shown = null;
            details.forEach(function (detail) {
                var isShown = match !== null && detail.getAttribute('data-route-id') === match[1];
                detail.hidden = !isShown;
                if (isShown) {
                    shown = detail;
                }
            });
            listView.hidden = shown !== null;
            back.setAttribute('aria-label', shown ? 'Về lịch sử tuyến' : 'Về tuyến hôm nay');
            back.setAttribute('href', shown ? '#' : backHref);
            if (!shown) {
                openedFromList = false;
            }
            window.scrollTo(0, 0);
        }

        listView.addEventListener('click', function (event) {
            if (event.target.closest('.history-entry')) {
                openedFromList = true;
            }
        });

        back.addEventListener('click', function (event) {
            if (listView.hidden) {
                event.preventDefault();
                // Mo tu danh sach thi lui mot buoc, de nut Back cua may khong phai bam hai lan
                if (openedFromList) {
                    history.back();
                } else {
                    location.hash = '';
                }
            }
        });

        window.addEventListener('hashchange', render);
        render();
    }

    function setUpHistorySearch(listView) {
        var input = listView.querySelector('.history-search');
        if (!input) {
            return;   // chua co tuyen nao
        }
        var entries = listView.querySelectorAll('.history-entry');
        var noMatch = listView.querySelector('.history-no-match');

        // Chu tren dong (ngay, thu, ten diem) + data-search (ma tuyen, ma don, moi ten diem)
        var haystacks = Array.prototype.map.call(entries, function (entry) {
            return normalize(entry.textContent + ' ' + (entry.getAttribute('data-search') || ''));
        });

        input.addEventListener('input', function () {
            var words = normalize(input.value).split(' ').filter(Boolean);
            var shownCount = 0;
            entries.forEach(function (entry, index) {
                var hit = words.every(function (word) {
                    return haystacks[index].indexOf(word) !== -1;
                });
                entry.hidden = !hit;
                if (hit) {
                    shownCount++;
                }
            });
            noMatch.hidden = shownCount > 0;
        });
    }

    /*
     * Bo dau tieng Viet truoc khi so: tai xe go "mai lan" van ra "Tap hoa Mai Lan".
     * NFD tach chu co dau thanh chu goc + dau roi xoa dau; rieng "d" khong tach duoc nen doi tay.
     */
    function normalize(text) {
        return text.toLowerCase()
            .normalize('NFD').replace(/[̀-ͯ]/g, '')
            .replace(/đ/g, 'd')
            .replace(/\s+/g, ' ')
            .trim();
    }
})();
