(function (global) {
	'use strict';

	// 1) 설정
	function prices() { return global.BION_PRICES || {}; }

	var COLORS = ['var(--q1)', 'var(--q2)', 'var(--q3)', 'var(--q4)'];

	var FIELDS = {
		SHIP: [
			{ key: 'sampleCount', name: 'sampleCount', min: 0, max: 10, floor: 1, value: 3 },
			{ key: 'extraPointSets', name: 'extraPointSets', min: 0, max: 10, value: 2 },
			{ key: 'reportCount', name: 'reportCount', min: 0, max: 5, value: 1 }
		],
		VISIT: [
			{ key: 'visit4hCount', name: 'visit4hCount', min: 0, max: 5, value: 0 },
			{ key: 'visit8hCount', name: 'visit8hCount', min: 0, max: 5, value: 1 },
			{ key: 'reportCount', name: 'reportCount', min: 0, max: 5, value: 1 }
		]
	};
	FIELDS.VISIT_SELF = FIELDS.VISIT;

	function won(n) { return Math.round(n).toLocaleString('ko-KR'); }

	// 2) 계산
	function compute(type, v) {
		var p = prices();
		var lines = [];
		var sub = 0;

		if (type === 'SHIP') {
			if (v.sampleCount > 0) {
				lines.push({ label: p.labels.sample + ' ' + v.sampleCount, amount: p.shipSample * v.sampleCount });
			}
			if (v.extraPointSets > 0) {
				lines.push({ label: p.labels.extraPoint + ' ' + v.extraPointSets, amount: p.shipExtraPoint * v.extraPointSets });
			}
		} else {
			var base = (p.visit4h * v.visit4hCount) + (p.visit8h * v.visit8hCount);
			if (type === 'VISIT_SELF') {
				if (base > 0) {
					lines.push({ label: p.labels.visitSelf + ' ' + (v.visit4hCount + v.visit8hCount), amount: Math.round(base * p.visitSelfRate) });
				}
			} else {
				if (v.visit4hCount > 0) { lines.push({ label: p.labels.visit4h + ' ' + v.visit4hCount, amount: p.visit4h * v.visit4hCount }); }
				if (v.visit8hCount > 0) { lines.push({ label: p.labels.visit8h + ' ' + v.visit8hCount, amount: p.visit8h * v.visit8hCount }); }
			}
		}

		if (v.reportCount > 0) {
			lines.push({ label: p.labels.report + ' ' + v.reportCount, amount: p.report * v.reportCount });
		}

		lines.forEach(function (l) { sub += l.amount; });
		var vat = Math.round(sub * (p.vatPercent || 0) / 100);
		return { lines: lines, subtotal: sub, vat: vat, total: sub + vat };
	}

	// 3) 화면 그리기
	function stepButton(sign, delta, word, key, p) {
		var b = document.createElement('button');
		b.type = 'button';
		b.className = 'bk-step-btn';
		b.textContent = sign;
		b.setAttribute('data-delta', delta);
		b.setAttribute('aria-label', (p.labels[key] || '') + ' ' + (word || ''));
		return b;
	}

	function mount(root, opts) {
		if (!root) { return null; }
		var p = prices();
		var options = opts || {};
		var type = options.type || 'SHIP';
		var withSegment = options.segment !== false;
		var asForm = options.form === true;

		var controls = document.createElement('div');
		controls.className = 'controls';
		var result = document.createElement('div');
		result.className = 'result';
		root.classList.add('calc');
		root.appendChild(controls);
		root.appendChild(result);

		var seg = null;
		if (withSegment) {
			seg = document.createElement('div');
			seg.className = 'types';
			seg.setAttribute('role', 'group');
			['SHIP', 'VISIT', 'VISIT_SELF'].forEach(function (k) {
				var b = document.createElement('button');
				b.type = 'button';
				b.className = 'box';
				b.textContent = p.typeLabels[k];
				b.setAttribute('data-type', k);
				b.setAttribute('aria-pressed', k === type);
				b.addEventListener('click', function () {
					type = k;
					Array.prototype.forEach.call(seg.children, function (x) { x.setAttribute('aria-pressed', x === b); });
					build();
				});
				seg.appendChild(b);
			});
			controls.appendChild(seg);
		}

		var fieldBox = document.createElement('div');
		fieldBox.style.display = 'grid';
		fieldBox.style.gap = '16px';
		controls.appendChild(fieldBox);

		var urgentWrap = null;
		var inputs = {};

		function build() {
			fieldBox.innerHTML = '';
			inputs = {};

			FIELDS[type].forEach(function (f) {
				var wrap = document.createElement('div');
				wrap.className = 'field';

				var label = document.createElement('label');
				label.setAttribute('for', 'q-' + f.key);
				label.textContent = p.labels[f.key];

				var input = document.createElement('input');
				input.type = 'range';
				input.id = 'q-' + f.key;
				input.min = f.min;
				input.max = f.max;
				input.step = 1;
				input.value = f.value;
				if (asForm) { input.name = f.name; }

				var out = document.createElement('b');
				var less = stepButton('\u2212', -1, p.labels.less, f.key, p);
				var more = stepButton('+', 1, p.labels.more, f.key, p);

				var stepper = document.createElement('span');
				stepper.className = 'bk-stepper';
				stepper.appendChild(less);
				stepper.appendChild(out);
				stepper.appendChild(more);

				var top = document.createElement('div');
				top.className = 'bk-field-top';
				top.appendChild(label);
				top.appendChild(stepper);

				var floor = f.floor || Number(f.min);

				var sync = function () {
					out.textContent = input.value;
					less.disabled = Number(input.value) <= floor;
					more.disabled = Number(input.value) >= Number(input.max);
				};

				[less, more].forEach(function (b) {
					b.addEventListener('click', function () {
						var next = Number(input.value) + Number(b.getAttribute('data-delta'));
						next = Math.min(Number(input.max), Math.max(floor, next));
						if (next === Number(input.value)) { return; }
						input.value = next;
						sync();
						draw();
					});
				});

				input.addEventListener('input', function () {
					if (Number(input.value) < floor) { input.value = floor; }
					sync();
					draw();
				});
				sync();

				wrap.appendChild(top);
				wrap.appendChild(input);
				fieldBox.appendChild(wrap);
				inputs[f.key] = input;
			});

			if (type === 'SHIP') {
				urgentWrap = document.createElement('label');
				urgentWrap.className = 'check';
				var cb = document.createElement('input');
				cb.type = 'checkbox';
				cb.id = 'q-urgent';
				if (asForm) { cb.name = 'urgent'; cb.value = 'true'; }
				cb.addEventListener('change', draw);
				var cbText = document.createElement('span');
				cbText.textContent = p.labels.urgent;
				urgentWrap.appendChild(cb);
				urgentWrap.appendChild(cbText);
				fieldBox.appendChild(urgentWrap);
				inputs.urgent = cb;
			} else {
				urgentWrap = null;
				inputs.urgent = null;
			}

			draw();
		}

		function values() {
			var v = {};
			['sampleCount', 'extraPointSets', 'visit4hCount', 'visit8hCount', 'reportCount'].forEach(function (k) {
				v[k] = inputs[k] ? parseInt(inputs[k].value, 10) || 0 : 0;
			});
			v.urgent = !!(inputs.urgent && inputs.urgent.checked);
			return v;
		}

		function draw() {
			var v = values();
			var q = compute(type, v);

			result.innerHTML = '';

			var cap = document.createElement('span');
			cap.className = 'eyebrow';
			cap.textContent = p.labels.estimateCaption;
			result.appendChild(cap);

			var total = document.createElement('div');
			total.className = 'total';
			total.innerHTML = won(q.subtotal) + ' <small>' + p.labels.wonUnit + '</small>';
			result.appendChild(total);

			var stack = document.createElement('div');
			stack.className = 'stack';
			q.lines.forEach(function (l, i) {
				var s = document.createElement('span');
				s.style.background = COLORS[i % COLORS.length];
				s.style.width = (q.subtotal > 0 ? (l.amount / q.subtotal * 100) : 0) + '%';
				stack.appendChild(s);
			});
			result.appendChild(stack);

			var legend = document.createElement('div');
			legend.className = 'qlegend';
			q.lines.forEach(function (l, i) {
				var row = document.createElement('div');
				var left = document.createElement('span');
				left.innerHTML = '<i style="background:' + COLORS[i % COLORS.length] + '"></i>';
				left.appendChild(document.createTextNode(l.label));
				var right = document.createElement('span');
				right.className = 'num';
				right.textContent = won(l.amount);
				row.appendChild(left);
				row.appendChild(right);
				legend.appendChild(row);
			});
			result.appendChild(legend);

			var vat = document.createElement('p');
			vat.className = 'example';
			vat.textContent = p.labels.withVat.replace('{0}', won(q.total));
			result.appendChild(vat);

			if (v.urgent && p.guides && p.guides.urgent) {
				var urgent = document.createElement('p');
				urgent.className = 'example';
				urgent.style.color = 'var(--accent)';
				urgent.textContent = p.guides.urgent;
				result.appendChild(urgent);
			}

			if (options.caption) {
				var note = document.createElement('p');
				note.className = 'example';
				note.textContent = options.caption;
				result.appendChild(note);
			}

			if (typeof options.onChange === 'function') { options.onChange(type, v, q); }
		}

		build();

		return {
			setType: function (next) {
				type = next;
				if (seg) {
					Array.prototype.forEach.call(seg.children, function (x) {
						x.setAttribute('aria-pressed', x.getAttribute('data-type') === next);
					});
				}
				build();
			},
			values: values,
			redraw: draw
		};
	}

	global.BionQuote = { mount: mount, compute: compute };
})(window);
