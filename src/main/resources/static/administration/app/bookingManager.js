(function () {
	'use strict';

	// 1) 되돌릴 수 없는 동작 확인
	var guards = [
		{ action: '/admin/booking/reject', message: '반려하면 신청자에게 사유가 메일로 나갑니다. 반려하시겠습니까?', needReason: true },
		{ action: '/admin/booking/cancel', message: '취소하면 잡고 있던 달력 칸이 풀리고 신청자에게 메일이 나갑니다. 취소하시겠습니까?', needReason: true },
		{ action: '/admin/booking/approve', message: '확정하면 그 칸이 달력에서 마감됩니다. 승인하시겠습니까?', needReason: false },
		{ action: '/admin/booking/holiday/delete', message: '이 휴무일을 지우시겠습니까?', needReason: false },
		{ action: '/admin/booking/ical/regenerate', message: '주소를 새로 만들면 지금 주소는 바로 죽습니다. 구독 중인 분들은 모두 새 주소로 다시 등록해야 합니다. 계속할까요?', needReason: false },
		{ action: '/admin/booking/ical/revoke', message: '구독을 닫으면 지금 주소로는 아무도 일정을 볼 수 없습니다. 계속할까요?', needReason: false }
	];

	document.querySelectorAll('form[method=post]').forEach(function (form) {
		var action = form.getAttribute('action') || '';
		var guard = guards.filter(function (g) { return action.indexOf(g.action) >= 0; })[0];
		if (!guard) { return; }

		form.addEventListener('submit', function (e) {
			if (guard.needReason) {
				var reason = form.querySelector('[name=reason]');
				if (reason && reason.value.trim() === '') {
					e.preventDefault();
					window.alert('사유를 적어 주세요. 신청자에게 그대로 전달됩니다.');
					reason.focus();
					return;
				}
			}
			if (!window.confirm(guard.message)) {
				e.preventDefault();
			}
		});
	});

	// 2) 구독 주소 복사
	var copyBtn = document.getElementById('icalCopy');
	if (copyBtn) {
		copyBtn.addEventListener('click', function () {
			var field = document.getElementById('icalUrl');
			if (!field) { return; }

			field.select();
			var done = function () {
				copyBtn.textContent = '복사했습니다';
				window.setTimeout(function () { copyBtn.textContent = '복사'; }, 1500);
			};

			if (navigator.clipboard && navigator.clipboard.writeText) {
				navigator.clipboard.writeText(field.value).then(done, function () {
					document.execCommand('copy');
					done();
				});
				return;
			}
			document.execCommand('copy');
			done();
		});
	}

	// 3) 확정 날짜와 시간대 짝 맞추기
	var approveForm = document.querySelector('form[action*="/admin/booking/approve"], form[action*="/admin/booking/reschedule"]');
	if (approveForm) {
		approveForm.addEventListener('submit', function (e) {
			var date = approveForm.querySelector('[name=date]');
			if (date && date.value === '') {
				e.preventDefault();
				window.alert('확정할 날짜를 골라 주세요.');
				date.focus();
			}
		});
	}
})();
