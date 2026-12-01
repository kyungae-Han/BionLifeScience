(function () {
	'use strict';

	var CFG = window.BION_BOOKING;
	if (!CFG) { return; }

	var form = document.getElementById('bookingForm');
	if (!form) { return; }

	var $ = function (id) { return document.getElementById(id); };
	var DOW = CFG.dow;
	var state = { page: 1, view: null, selDate: null, selSlot: null, slots: null, verified: false };

	// 1) 날짜 셈
	function s2d(s) { return new Date(s + 'T12:00:00Z'); }
	function dow(s) { return s2d(s).getUTCDay(); }
	function ym(s) { return s.slice(0, 7); }
	function shiftMonth(v, n) {
		var y = +v.slice(0, 4), m = +v.slice(5, 7) - 1 + n;
		y += Math.floor(m / 12);
		m = ((m % 12) + 12) % 12;
		return y + '-' + (m < 9 ? '0' : '') + (m + 1);
	}
	function human(s) {
		return (+s.slice(5, 7)) + '월 ' + (+s.slice(8, 10)) + '일 (' + DOW[dow(s)] + ')';
	}

	// 2) 쪽 이동
	var pages = document.querySelectorAll('.bk-page[data-page]');

	function showPage(p) {
		state.page = p;
		pages.forEach(function (el) {
			el.hidden = Number(el.getAttribute('data-page')) !== p;
		});
		if (p === 2) { buildReview(); loadQuote(); }
		var flow = form.querySelector('.flow');
		if (flow) {
			var top = flow.getBoundingClientRect().top + window.pageYOffset - 110;
			window.scrollTo({ top: top < 0 ? 0 : top, behavior: 'smooth' });
		}
	}

	form.addEventListener('click', function (e) {
		var btn = e.target.closest('[data-go]');
		if (!btn) { return; }
		var to = Number(btn.getAttribute('data-go'));
		if (to > state.page && !canLeaveFirst()) { return; }
		showPage(to);
	});

	function canLeaveFirst() {
		var type = currentType();
		if (!type) { return warn(CFG.alerts.type); }
		if (type === 'SHIP' && num('sampleCount') < 1) { return warn(CFG.alerts.ship); }
		if (isVisit() && num('visit4hCount') + num('visit8hCount') < 1) { return warn(CFG.alerts.visit); }
		if (type === 'SHIP' && !val('shipDate')) { return warn(CFG.alerts.shipDate); }
		if (isVisit() && (!state.selDate || !state.selSlot)) { return warn(CFG.alerts.wish); }
		return true;
	}

	function condText() {
		var cond = [];
		if (currentType() === 'SHIP') {
			cond.push(CFG.labels.sample + ' ' + num('sampleCount'));
			if (num('extraPointSets') > 0) { cond.push(CFG.labels.extraPoint + ' ' + num('extraPointSets')); }
		} else {
			if (num('visit4hCount') > 0) { cond.push(CFG.labels.visit4h + ' ' + num('visit4hCount')); }
			if (num('visit8hCount') > 0) { cond.push(CFG.labels.visit8h + ' ' + num('visit8hCount')); }
		}
		if (num('reportCount') > 0) { cond.push(CFG.labels.report + ' ' + num('reportCount')); }
		if (checked('urgent')) { cond.push(CFG.labels.urgent); }
		return cond.join(' / ');
	}

	function warn(message) { window.alert(message); return false; }

	// 3) 유형에 따라 보일 칸
	function currentType() {
		var picked = form.querySelector('input[name=bookingType]:checked');
		return picked ? picked.value : null;
	}
	function isVisit() {
		var t = currentType();
		return t === 'VISIT' || t === 'VISIT_SELF';
	}
	function applyType() {
		var type = currentType();
		document.querySelectorAll('[data-when]').forEach(function (el) {
			var allowed = el.getAttribute('data-when').split(/\s+/);
			var on = type ? allowed.indexOf(type) >= 0 : el.hasAttribute('data-idle');
			el.style.display = on ? '' : 'none';
		});
		if ($('visitCal')) { $('visitCal').classList.toggle('is-locked', !type); }
		if ($('needType')) { $('needType').style.display = type ? 'none' : ''; }
		if ($('typeDesc')) { $('typeDesc').textContent = type ? (CFG.typeDesc[type] || '') : ''; }
		if (calc && type) { calc.setType(type); }
		applyDuration();
		if (!isVisit()) { clearWish(); }
		loadCalendar();
		renderShip();
	}
	form.querySelectorAll('input[name=bookingType]').forEach(function (r) {
		r.addEventListener('change', applyType);
	});

	// 3-1) 반일이면 4시간 줄만, 종일이면 8시간 줄만 남긴다.
	// 둘 다 0 보다 크면 희망 시간대에 오전·오후·종일이 모두 열려 헷갈린다
	// (allowedKinds 참고). 한쪽만 쓰게 해서 고를 칸을 하나로 좁힌다.
	form.querySelectorAll('input[name=visitDuration]').forEach(function (r) {
		r.addEventListener('change', applyDuration);
	});

	function currentDuration() {
		var picked = form.querySelector('input[name=visitDuration]:checked');
		return picked ? picked.value : null;
	}

	function applyDuration() {
		if (!isVisit()) { return; }
		var full = currentDuration() === 'FULL';

		hideField('visit4hCount', full);
		hideField('visit8hCount', !full);

		setCount('visit4hCount', full ? 0 : Math.max(1, num('visit4hCount')));
		setCount('visit8hCount', full ? Math.max(1, num('visit8hCount')) : 0);

		if (state.selSlot && allowedKinds().indexOf(state.selSlot) < 0) { clearWish(); }
		renderMonth();
	}

	function hideField(name, hidden) {
		var el = field(name);
		var row = el ? el.closest('.field') : null;
		if (row) { row.hidden = hidden; }
	}

	/** 값을 바꾸고 계산기에게 알린다. 숫자만 바꾸면 금액도 단추 잠김도 따라오지 않는다 */
	function setCount(name, value) {
		var el = field(name);
		if (!el || Number(el.value) === value) { return; }
		el.value = value;
		el.dispatchEvent(new Event('input', { bubbles: true }));
	}

	// 4) 달력
	function stateOf(date, half) {
		if (!state.slots) { return 'closed'; }
		var row = state.slots[date];
		return (row && row[half]) || 'closed';
	}
	/**
	 * 달력에서 고를 수 있는 날인지.
	 *
	 * 종일을 고른 상태에서는 **반쪽만 빈 날을 고를 수 없게** 한다.
	 * 한쪽만 비어 있어도 '가능' 으로 보이면, 눌러 본 뒤에야 시간대 세 칸이
	 * 모두 잠겨 있는 것을 알게 된다 (2026-11-30 확인).
	 */
	function bookable(date) {
		var am = stateOf(date, 'am') === 'open';
		var pm = stateOf(date, 'pm') === 'open';
		if (isVisit() && currentDuration() === 'FULL') {
			return am && pm;
		}
		return am || pm;
	}
	function word(st) {
		return st === 'open' ? CFG.words.open : st === 'booked' ? CFG.words.booked : CFG.words.closed;
	}

	function isPicked(date, kind) {
		if (!state.selDate || state.selDate !== date) { return false; }
		return state.selSlot === kind || state.selSlot === 'FULL_DAY';
	}

	function renderMonth() {
		var v = state.view;
		if (!v) { return; }
		var y = +v.slice(0, 4), m = +v.slice(5, 7);
		$('month').textContent = y + '년 ' + m + '월';
		$('prev').disabled = v <= ym(CFG.today);
		$('next').disabled = v >= ym(CFG.latest);

		var start = v + '-01', lead = dow(start);
		var days = new Date(Date.UTC(y, m, 0)).getUTCDate();
		var html = DOW.map(function (w, i) {
			return '<div class="dow' + (i === 0 ? ' sun' : '') + '">' + w + '</div>';
		}).join('');
		for (var i = 0; i < lead; i++) { html += '<div></div>'; }

		for (var dd = 1; dd <= days; dd++) {
			var s = v + '-' + (dd < 10 ? '0' : '') + dd;
			var am = stateOf(s, 'am'), pm = stateOf(s, 'pm');
			var pick = state.slots && bookable(s);
			var cls = 'day' + (pick ? ' pick' : ' off') + (s === state.selDate ? ' sel' : '')
				+ (s === CFG.today ? ' today' : '');
			var aria = (+s.slice(5, 7)) + '월 ' + dd + '일 ' + DOW[dow(s)] + ', '
				+ CFG.slotLabels.MORNING + ' ' + word(am) + ', ' + CFG.slotLabels.AFTERNOON + ' ' + word(pm);
			html += pick
				? '<button type="button" class="' + cls + '" data-d="' + s + '" aria-label="' + aria + '">'
				: '<div class="' + cls + '" aria-label="' + aria + '">';
				html += '<span class="d">' + dd + '</span><span class="bars">'
				+ bar('MORNING', am) + bar('AFTERNOON', pm) + '</span>';
			html += pick ? '</button>' : '</div>';
		}
		$('grid').innerHTML = html;
	}

	function bar(kind, st) {
		return '<i class="' + st + '"><em>' + CFG.slotLabels[kind] + '</em><b>' + shortWord(st) + '</b></i>';
	}

	function shortWord(st) {
		return st === 'open' ? CFG.words.open : st === 'booked' ? CFG.words.booked : CFG.words.closedShort;
	}

	function loadCalendar() {
		if (!$('grid')) { return; }
		if (!state.view) { state.view = ym(CFG.earliest || CFG.today); }
		renderMonth();

		fetch(CFG.urls.calendar + '?month=' + encodeURIComponent(state.view))
			.then(function (r) { return r.ok ? r.json() : Promise.reject(r); })
			.then(function (data) {
				state.slots = {};
				(data.days || []).forEach(function (d) {
					state.slots[d.date] = { am: toWord(d.morning), pm: toWord(d.afternoon) };
				});
				$('status').className = 'status';
				$('status').textContent = CFG.labels.earliest.replace('{0}', human(data.earliest || CFG.earliest));
				renderMonth();
			})
			.catch(function () {
				state.slots = null;
				$('status').className = 'status err';
				$('status').textContent = CFG.labels.loadFail;
				renderMonth();
			});
	}

	function toWord(s) {
		if (s === 'OPEN') { return 'open'; }
		if (s === 'FULL') { return 'booked'; }
		return 'closed';
	}

	if ($('prev')) {
		$('prev').addEventListener('click', function () { state.view = shiftMonth(state.view, -1); loadCalendar(); });
		$('next').addEventListener('click', function () { state.view = shiftMonth(state.view, 1); loadCalendar(); });
		$('grid').addEventListener('click', function (e) {
			var b = e.target.closest('[data-d]');
			if (b) { pickDate(b.dataset.d); }
		});
	}

	// 4-1) 발송 예정일 달력
	var shipView = null;

	function shipFrom() { return CFG.earliest || CFG.today; }


	function renderShip() {
		if (!$('sGrid')) { return; }
		if (!shipView) { shipView = ym(shipFrom()); }

		var y = +shipView.slice(0, 4), m = +shipView.slice(5, 7);
		$('sMonth').textContent = y + '\ub144 ' + m + '\uc6d4';
		$('sPrev').disabled = shipView <= ym(shipFrom());
		$('sNext').disabled = shipView >= ym(CFG.latest);

		var start = shipView + '-01', lead = dow(start);
		var days = new Date(Date.UTC(y, m, 0)).getUTCDate();
		var picked = val('shipDate');
		var html = DOW.map(function (w, i) {
			return '<div class="dow' + (i === 0 ? ' sun' : '') + '">' + w + '</div>';
		}).join('');
		for (var i = 0; i < lead; i++) { html += '<div></div>'; }

		for (var dd = 1; dd <= days; dd++) {
			var d = shipView + '-' + (dd < 10 ? '0' : '') + dd;
			var ok = d >= shipFrom() && d <= CFG.latest;
			var cls = 'day plain' + (ok ? ' pick' : ' off') + (d === picked ? ' sel' : '')
				+ (d === CFG.today ? ' today' : '');
			html += ok
				? '<button type="button" class="' + cls + '" data-ship="' + d + '"><span class="d">' + dd + '</span></button>'
				: '<div class="' + cls + '"><span class="d">' + dd + '</span></div>';
		}
		$('sGrid').innerHTML = html;
	}

	if ($('sPrev')) {
		$('sPrev').addEventListener('click', function () { shipView = shiftMonth(shipView, -1); renderShip(); });
		$('sNext').addEventListener('click', function () { shipView = shiftMonth(shipView, 1); renderShip(); });
		$('sGrid').addEventListener('click', function (e) {
			var b = e.target.closest('[data-ship]');
			if (!b) { return; }
			$('shipDate').value = b.getAttribute('data-ship');
			if ($('sStatus')) {
				$('sStatus').textContent = CFG.labels.shipPicked.replace('{0}', human($('shipDate').value));
			}
			renderShip();
		});
	}

	// 5) 고를 수 있는 칸
	function allowedKinds() {
		var v4 = num('visit4hCount'), v8 = num('visit8hCount');
		if (v4 > 0 && v8 > 0) { return ['MORNING', 'AFTERNOON', 'FULL_DAY']; }
		if (v8 > 0) { return ['FULL_DAY']; }
		if (v4 > 0) { return ['MORNING', 'AFTERNOON']; }
		return ['MORNING', 'AFTERNOON', 'FULL_DAY'];
	}

	function pickDate(s) {
		state.selDate = s;
		var am = stateOf(s, 'am') === 'open', pm = stateOf(s, 'pm') === 'open';
		var allowed = allowedKinds();
		var open = { MORNING: am, AFTERNOON: pm, FULL_DAY: am && pm };
		var ok = {};
		['MORNING', 'AFTERNOON', 'FULL_DAY'].forEach(function (k) {
			ok[k] = open[k] && allowed.indexOf(k) >= 0;
		});

		state.selSlot = ['FULL_DAY', 'MORNING', 'AFTERNOON'].filter(function (k) { return ok[k]; })[0] || null;
		$('p-date').textContent = human(s);

		$('slots').innerHTML = ['MORNING', 'AFTERNOON', 'FULL_DAY'].map(function (k) {
			return '<button type="button" class="slot" data-s="' + k + '" aria-pressed="' + (k === state.selSlot) + '"'
				+ (ok[k] ? '' : ' disabled') + '><b>' + CFG.slotLabels[k] + '</b><span>' + CFG.slotTimes[k] + '</span></button>';
		}).join('');

		writeWish();
		renderMonth();
	}

	if ($('slots')) {
		$('slots').addEventListener('click', function (e) {
			var b = e.target.closest('[data-s]');
			if (!b || b.disabled) { return; }
			state.selSlot = b.dataset.s;
			Array.prototype.forEach.call($('slots').children, function (x) {
				x.setAttribute('aria-pressed', x === b);
			});
			writeWish();
			renderMonth();
		});
	}

	// 6) 희망 일정
	function writeWish() {
		var holder = $('wishHolder');
		if (!holder) { return; }
		holder.innerHTML = '';

		if (!state.selDate || !state.selSlot) {
			if ($('wishNote')) { $('wishNote').textContent = ''; }
			return;
		}
		holder.appendChild(hidden('wishDates', state.selDate));
		holder.appendChild(hidden('wishSlots', state.selSlot));
		if ($('wishNote')) {
			$('wishNote').textContent = CFG.labels.picked
				.replace('{0}', human(state.selDate))
				.replace('{1}', CFG.slotLabels[state.selSlot]);
		}
	}

	function clearWish() {
		state.selDate = null;
		state.selSlot = null;
		writeWish();
		if ($('p-date')) { $('p-date').textContent = CFG.labels.pickEmpty; }
		if ($('slots')) { $('slots').innerHTML = ''; }
	}

	function hidden(name, value) {
		var input = document.createElement('input');
		input.type = 'hidden';
		input.name = name;
		input.value = value;
		return input;
	}

	// 7) 이메일 인증
	if ($('sendCode')) {
		$('sendCode').addEventListener('click', function () {
			var email = val('email');
			if (!email) { warn(CFG.alerts.applicant); return; }

			$('sendCode').disabled = true;
			post(CFG.urls.send, { email: email })
				.then(function (res) {
					note($('sendNote'), res.body.message || '', res.ok);
					if (res.ok) {
						$('codeRow').hidden = false;
						$('sendCode').textContent = CFG.labels.resend;
						$('verifyCode').focus();
					}
				})
				.finally(function () { $('sendCode').disabled = false; });
		});
	}

	if ($('checkCode')) {
		$('checkCode').addEventListener('click', function () {
			var code = val('verifyCode');
			if (!code) { return; }

			$('checkCode').disabled = true;
			post(CFG.urls.check, { email: val('email'), code: code })
				.then(function (res) {
					if (res.ok && res.body.token) {
						$('verifyToken').value = res.body.token;
						state.verified = true;
						note($('checkNote'), CFG.labels.verifyDone, true);
					} else {
						note($('checkNote'), res.body.message || '', false);
					}
				})
				.finally(function () { $('checkCode').disabled = false; });
		});
	}

	if ($('email')) {
		$('email').addEventListener('input', function () {
			state.verified = false;
			$('verifyToken').value = '';
			note($('checkNote'), '', true);
		});
	}

	function note(el, message, ok) {
		if (!el) { return; }
		el.textContent = message;
		el.className = 'note ' + (ok ? 'ok' : 'no');
	}

	// 8) 견적 계산기
	var calc = null;
	if (window.BionQuote && $('quoteCalc')) {
		calc = window.BionQuote.mount($('quoteCalc'), {
			type: currentType() || 'SHIP',
			segment: false,
			form: true
		});
	}

	// 9) 금액
	function loadQuote() {
		var type = currentType();
		if (!type) { return; }

		post(CFG.urls.quote, {
			bookingType: type,
			sampleCount: num('sampleCount'),
			extraPointSets: num('extraPointSets'),
			visit4hCount: num('visit4hCount'),
			visit8hCount: num('visit8hCount'),
			reportCount: num('reportCount')
		}).then(function (res) {
			if (res.ok) { renderQuote(res.body); }
		});
	}

	function renderQuote(data) {
		var body = $('priceTable').querySelector('tbody');
		body.innerHTML = '';
		var lines = data.lines || [];
		$('priceEmpty').hidden = lines.length > 0;

		lines.forEach(function (line) { body.appendChild(tr(line.label, line.amount, '')); });
		if (lines.length > 0) {
			body.appendChild(tr(CFG.labels.subtotal, data.subtotal, 'sum'));
			body.appendChild(tr(CFG.labels.vat, data.vat, 'sub'));
			body.appendChild(tr(CFG.labels.total, data.total, 'sub'));
		}
	}

	function tr(label, amount, cls) {
		var row = document.createElement('tr');
		if (cls) { row.className = cls; }
		var left = document.createElement('td');
		left.textContent = label;
		var right = document.createElement('td');
		right.className = 'amt';
		right.textContent = won(amount);
		row.appendChild(left);
		row.appendChild(right);
		return row;
	}

	function won(v) { return Number(v || 0).toLocaleString('ko-KR') + '원'; }

	// 10) 확인 화면
	function buildReview() {
		var dl = $('review');
		if (!dl) { return; }
		dl.innerHTML = '';

		add(dl, CFG.labels.type, CFG.typeLabels[currentType()] || '');

		add(dl, CFG.labels.condition, condText());

		if (currentType() === 'SHIP') {
			add(dl, CFG.labels.shipDate, val('shipDate'));
		} else {
			add(dl, CFG.labels.schedule, state.selDate
				? human(state.selDate) + ' ' + CFG.slotLabels[state.selSlot] + ' · ' + CFG.slotTimes[state.selSlot]
				: '');
		}

		add(dl, CFG.labels.company, val('companyName'));
		add(dl, CFG.labels.name, val('applicantName'));
		add(dl, CFG.labels.phone, val('phone'));
		add(dl, CFG.labels.email, val('email'));
		if (val('sampleNote')) { add(dl, CFG.labels.note, val('sampleNote')); }
	}

	function add(dl, label, value) {
		var dt = document.createElement('dt');
		dt.textContent = label;
		var dd = document.createElement('dd');
		dd.textContent = value || '-';
		dl.appendChild(dt);
		dl.appendChild(dd);
	}

	// 11) 제출
	$('idempotencyKey').value = newKey();

	form.addEventListener('submit', function (e) {
		if (!val('companyName') || !val('applicantName') || !val('phone') || !val('email')) {
			e.preventDefault();
			warn(CFG.alerts.applicant);
			return;
		}
		if (!$('privacyAgree').checked) {
			e.preventDefault();
			warn(CFG.alerts.agree);
			return;
		}
		if (!state.verified || !$('verifyToken').value) {
			e.preventDefault();
			warn(CFG.labels.verifyNeed);
			return;
		}
		$('submitBtn').disabled = true;
	});

	function newKey() {
		if (window.crypto && window.crypto.randomUUID) {
			return window.crypto.randomUUID().replace(/-/g, '');
		}
		return String(Date.now()) + Math.random().toString(16).slice(2, 10);
	}

	// 12) 모달
	setupModal('priceModal', 'priceClose', '[data-open-pricing]', fillPricing);
	setupModal('privacyModal', 'privacyClose', '[data-open-privacy]', fillFrame);

	function setupModal(modalId, closeId, openSelector, fill) {
		var modal = $(modalId);
		if (!modal) { return; }
		var loaded = false;

		var open = function (e) {
			if (e) { e.preventDefault(); }
			modal.hidden = false;
			document.body.style.overflow = 'hidden';
			if ($(closeId)) { $(closeId).focus(); }
			if (!loaded) {
				fill(modal);
				loaded = true;
			}
		};
		var close = function () {
			modal.hidden = true;
			document.body.style.overflow = '';
		};

		document.querySelectorAll(openSelector).forEach(function (b) {
			b.addEventListener('click', open);
		});
		if ($(closeId)) { $(closeId).addEventListener('click', close); }
		modal.addEventListener('click', function (e) { if (e.target === modal) { close(); } });
		document.addEventListener('keydown', function (e) {
			if (e.key === 'Escape' && !modal.hidden) { close(); }
		});
	}

	function fillPricing(modal) {
		var box = modal.querySelector('.modal-body');
		if (!box) { return; }

		box.textContent = box.dataset.loading || '';
		fetch(box.dataset.src)
			.then(function (r) { return r.ok ? r.text() : Promise.reject(r); })
			.then(function (html) {
				box.innerHTML = html;
				var target = box.querySelector('#pricingCalc');
				if (target && window.BionQuote) {
					window.BionQuote.mount(target, {
						type: 'SHIP', segment: true, form: false, caption: CFG.labels.calcExample
					});
				}
			})
			.catch(function () { box.textContent = CFG.alerts.network; });
	}

	function fillFrame(modal) {
		var frame = modal.querySelector('iframe');
		if (frame && !frame.getAttribute('src')) {
			frame.setAttribute('src', frame.dataset.src);
		}
	}

	// 13) 도움 함수
	function post(url, params) {
		var body = new URLSearchParams();
		Object.keys(params).forEach(function (k) { body.append(k, params[k]); });

		return fetch(url, {
			method: 'POST',
			headers: { 'Content-Type': 'application/x-www-form-urlencoded; charset=UTF-8' },
			body: body.toString()
		}).then(function (r) {
			return r.json().then(function (json) {
				return { ok: r.ok, body: json || {} };
			}).catch(function () {
				return { ok: false, body: { message: CFG.alerts.network } };
			});
		}).catch(function () {
			return { ok: false, body: { message: CFG.alerts.network } };
		});
	}

	function field(name) {
		return form.querySelector('[name="' + name + '"]') || $(name);
	}
	function val(name) { var el = field(name); return el ? el.value.trim() : ''; }
	function num(name) {
		var el = field(name);
		var n = el ? parseInt(el.value, 10) : 0;
		return isNaN(n) || n < 0 ? 0 : n;
	}
	function checked(name) {
		var el = field(name);
		return !!(el && el.checked);
	}

	applyType();
	writeWish();
})();
