(function () {
	'use strict';

	var CFG = window.BION_SCHEDULE;
	if (!CFG) { return; }

	var $ = function (id) { return document.getElementById(id); };
	var IDS = CFG.ids || {};
	var ID = {
		prev:   IDS.prev   || 'prev',
		month:  IDS.month  || 'month',
		next:   IDS.next   || 'next',
		grid:   IDS.grid   || 'grid',
		status: IDS.status || 'status'
	};
	var DOW = CFG.dow;
	var view = null;
	var slots = null;

	function s2d(s) { return new Date(Date.UTC(+s.slice(0, 4), +s.slice(5, 7) - 1, +s.slice(8, 10), 12)); }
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

	function stateOf(date, half) {
		if (!slots) { return 'closed'; }
		var row = slots[date];
		return (row && row[half]) || 'closed';
	}
	function word(st) {
		return st === 'open' ? CFG.words.open : st === 'booked' ? CFG.words.booked : CFG.words.closed;
	}
	function shortWord(st) {
		return st === 'open' ? CFG.words.open : st === 'booked' ? CFG.words.booked : CFG.words.closedShort;
	}
	function bar(kind, st) {
		return '<i class="' + st + '"><em>' + CFG.slotLabels[kind] + '</em><b>' + shortWord(st) + '</b></i>';
	}

	function renderMonth() {
		if (!view) { return; }
		var y = +view.slice(0, 4), m = +view.slice(5, 7);
		$(ID.month).textContent = y + '년 ' + m + '월';
		$(ID.prev).disabled = view <= ym(CFG.today);
		$(ID.next).disabled = view >= ym(CFG.latest);

		var start = view + '-01', lead = dow(start);
		var days = new Date(Date.UTC(y, m, 0)).getUTCDate();
		var html = DOW.map(function (w, i) {
			return '<div class="dow' + (i === 0 ? ' sun' : '') + '">' + w + '</div>';
		}).join('');
		for (var i = 0; i < lead; i++) { html += '<div></div>'; }

		for (var dd = 1; dd <= days; dd++) {
			var s = view + '-' + (dd < 10 ? '0' : '') + dd;
			var am = stateOf(s, 'am'), pm = stateOf(s, 'pm');
			var open = am === 'open' || pm === 'open';
			var cls = 'day' + (open ? '' : ' off') + (s === CFG.today ? ' today' : '');
			var aria = (+s.slice(5, 7)) + '월 ' + dd + '일 ' + DOW[dow(s)] + ', '
				+ CFG.slotLabels.MORNING + ' ' + word(am) + ', ' + CFG.slotLabels.AFTERNOON + ' ' + word(pm);
			html += '<div class="' + cls + '" aria-label="' + aria + '">'
				+ '<span class="d">' + dd + '</span><span class="bars">'
				+ bar('MORNING', am) + bar('AFTERNOON', pm) + '</span></div>';
		}
		$(ID.grid).innerHTML = html;
	}

	function toWord(s) {
		if (s === 'OPEN') { return 'open'; }
		if (s === 'FULL') { return 'booked'; }
		return 'closed';
	}

	function load() {
		if (!$(ID.grid)) { return; }
		if (!view) { view = ym(CFG.earliest || CFG.today); }
		renderMonth();

		fetch(CFG.urls.calendar + '?month=' + encodeURIComponent(view))
			.then(function (r) { return r.ok ? r.json() : Promise.reject(r); })
			.then(function (data) {
				slots = {};
				(data.days || []).forEach(function (d) {
					slots[d.date] = { am: toWord(d.morning), pm: toWord(d.afternoon) };
				});
				setStatus('status', CFG.labels.earliest.replace('{0}', human(data.earliest || CFG.earliest)));
				renderMonth();
			})
			.catch(function () {
				slots = null;
				setStatus('status err', CFG.labels.loadFail);
				renderMonth();
			});
	}

	function setStatus(cls, text) {
		var el = $(ID.status);
		if (!el) { return; }
		el.className = cls;
		el.textContent = text;
	}

	if ($(ID.prev) && $(ID.next)) {
		$(ID.prev).addEventListener('click', function () { view = shiftMonth(view, -1); load(); });
		$(ID.next).addEventListener('click', function () { view = shiftMonth(view, 1); load(); });
	}

	var modal = CFG.modal === false ? null : $('priceModal');
	if (modal) {
		var loaded = false;
		var open = function (e) {
			if (e) { e.preventDefault(); }
			modal.hidden = false;
			document.body.style.overflow = 'hidden';
			if ($('priceClose')) { $('priceClose').focus(); }
			if (loaded) { return; }
			loaded = true;

			var box = modal.querySelector('.modal-body');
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
				.catch(function () { box.textContent = CFG.labels.loadFail; });
		};
		var close = function () {
			modal.hidden = true;
			document.body.style.overflow = '';
		};

		document.querySelectorAll('[data-open-pricing]').forEach(function (b) {
			b.addEventListener('click', open);
		});
		if ($('priceClose')) { $('priceClose').addEventListener('click', close); }
		modal.addEventListener('click', function (e) { if (e.target === modal) { close(); } });
		document.addEventListener('keydown', function (e) {
			if (e.key === 'Escape' && !modal.hidden) { close(); }
		});
	}

	load();
})();
