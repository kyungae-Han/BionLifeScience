package com.dev.BionLifeScienceWeb.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.dev.BionLifeScienceWeb.model.NavMenu;
import com.dev.BionLifeScienceWeb.repository.NavMenuRepository;
import com.dev.BionLifeScienceWeb.util.EnText;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 상단 메뉴(GNB) 최상위 항목.
 *
 * 화면에서 이렇게 쓴다.
 *   &lt;li th:each="m : ${@navMenu.visible()}"&gt;
 *   &lt;span th:text="${@navMenu.label(m)}"&gt;
 *
 * 머리말은 모든 화면에 들어가므로 한 번 읽어 들고 있는다.
 * 관리자에서 저장하면 비운다. PageTextService 와 같은 방식이다.
 */
@Slf4j
@Service("navMenu")
@RequiredArgsConstructor
public class NavMenuService {

	private final NavMenuRepository navMenuRepository;
	private final EnText enText;

	private final AtomicReference<List<NavMenu>> cache = new AtomicReference<>();

	/** 화면에 그릴 메뉴. 숨긴 것은 빠진다 */
	public List<NavMenu> visible() {
		List<NavMenu> list = new ArrayList<>();
		for (NavMenu menu : all()) {
			if (menu.isVisible()) {
				list.add(menu);
			}
		}
		return list;
	}

	/** 보고 있는 언어에 맞는 이름. 영문이 비면 한글로 떨어진다 */
	public String label(NavMenu menu) {
		return enText.pick(menu.getNameKo(), menu.getNameEn());
	}

	/** 관리자 목록. 숨긴 것도 들어 있다 */
	public List<NavMenu> all() {
		List<NavMenu> cached = cache.get();
		if (cached != null) {
			return cached;
		}

		List<NavMenu> rows;
		try {
			rows = navMenuRepository.findAllByOrderByMenuIndexAscMenuIdAsc();
		} catch (RuntimeException e) {
			// nav_menu 가 아직 없는 DB 일 수 있다 (SQL 을 돌리기 전에 배포한 경우).
			// 들고 있지 않는다. 그래야 SQL 을 돌린 뒤 톰캣을 다시 띄우지 않아도 따라온다
			log.warn("nav_menu 를 읽지 못했다. 기본 메뉴로 그린다", e);
			return fallback();
		}

		if (rows.isEmpty()) {
			// 표는 만들었는데 INSERT 를 안 돌린 경우다. 기본 6개를 한 번 넣어 준다.
			// 안 넣으면 관리자 화면에 줄이 보여도 아이디가 없어 저장이 먹지 않는다
			rows = seed();
		}

		List<NavMenu> fixed = List.copyOf(rows);
		cache.set(fixed);
		return fixed;
	}

	// saveAll 자체가 트랜잭션이다. private 메서드에는 @Transactional 이 먹지 않는다
	private List<NavMenu> seed() {
		try {
			List<NavMenu> saved = navMenuRepository.saveAll(defaults());
			log.info("nav_menu 가 비어 있어 기본 메뉴 {}개를 넣었다", saved.size());
			return navMenuRepository.findAllByOrderByMenuIndexAscMenuIdAsc();
		} catch (RuntimeException e) {
			log.warn("nav_menu 기본 메뉴를 넣지 못했다. 코드의 기본값으로 그린다", e);
			return fallback();
		}
	}

	/**
	 * 목록 한 번에 저장.
	 *
	 * 체크박스는 켠 것만 넘어오므로(끈 칸은 아예 안 넘어온다) 줄 값과 섞지 않고
	 * 아이디 목록으로 따로 받는다. 그래야 전부 끄고 저장해도 제대로 꺼진다.
	 */
	@Transactional
	public void saveAll(List<NavMenu> forms, Collection<Long> visibleIds,
			Collection<Long> newWindowIds, String adminId) {
		if (forms == null) {
			return;
		}
		Set<Long> visible = visibleIds == null ? Set.of() : new HashSet<>(visibleIds);
		Set<Long> newWindow = newWindowIds == null ? Set.of() : new HashSet<>(newWindowIds);

		for (NavMenu form : forms) {
			if (form == null || form.getMenuId() == null) {
				continue;
			}
			NavMenu row = navMenuRepository.findById(form.getMenuId()).orElse(null);
			if (row == null) {
				continue;
			}

			row.setNameKo(blankTo(form.getNameKo(), row.getNameKo()));
			row.setNameEn(emptyToNull(form.getNameEn()));
			row.setMenuIndex(form.getMenuIndex() == null ? row.getMenuIndex() : form.getMenuIndex());
			row.setVisibleYn(visible.contains(row.getMenuId()) ? "Y" : "N");
			row.setNewWindowYn(newWindow.contains(row.getMenuId()) ? "Y" : "N");

			// 제품·고객문의는 주소를 쓰지 않는다. 적어 보내도 무시한다
			if (row.isLink()) {
				row.setUrl(emptyToNull(form.getUrl()));
			}

			stamp(row, adminId);
			navMenuRepository.save(row);
		}
		clearCacheAfterCommit();
	}

	@Transactional
	public void add(String nameKo, String nameEn, String url, boolean newWindow, String adminId) {
		if (nameKo == null || nameKo.isBlank()) {
			throw new IllegalArgumentException("메뉴 이름을 적어 주세요.");
		}

		NavMenu row = new NavMenu();
		row.setMenuType(NavMenu.TYPE_LINK);
		row.setNameKo(nameKo.trim());
		row.setNameEn(emptyToNull(nameEn));
		row.setUrl(emptyToNull(url));
		row.setNewWindowYn(newWindow ? "Y" : "N");
		row.setVisibleYn("Y");
		row.setSystemYn("N");
		row.setMenuIndex(nextIndex());
		stamp(row, adminId);

		navMenuRepository.save(row);
		clearCacheAfterCommit();
	}

	@Transactional
	public void remove(Long menuId) {
		if (menuId == null) {
			return;
		}
		NavMenu row = navMenuRepository.findById(menuId).orElse(null);
		if (row == null) {
			return;
		}
		if (row.isSystem()) {
			throw new IllegalArgumentException("이 메뉴는 지울 수 없습니다. 숨기기만 할 수 있습니다.");
		}
		navMenuRepository.delete(row);
		clearCacheAfterCommit();
	}

	/**
	 * 테이블을 읽지 못할 때 그릴 메뉴.
	 * **화면이 통째로 비지 않게** 지금까지 템플릿에 박혀 있던 6개를 그대로 들고 있다.
	 * 아이디가 없으므로 관리자에서 저장되지는 않는다. SQL 을 돌리면 풀린다.
	 */
	private List<NavMenu> fallback() {
		return defaults();
	}

	/** navMenu.sql 의 INSERT 와 같은 내용이다. 한쪽만 고치지 않는다 */
	private List<NavMenu> defaults() {
		List<NavMenu> list = new ArrayList<>();
		list.add(def("product", NavMenu.TYPE_PRODUCT, "제품", "Products", null, 0, true));
		list.add(def("rnd", NavMenu.TYPE_LINK, "R&D", "R&D", "/rnd", 1, false));
		list.add(def("reference", NavMenu.TYPE_LINK, "자료실", "Resources", "/references", 2, false));
		list.add(def("analysis", NavMenu.TYPE_LINK, "광학 분석 서비스", "Optical Analysis Service",
				"/analysis-service/booking", 3, false));
		list.add(def("support", NavMenu.TYPE_MODAL, "고객문의", "Contact Us", null, 4, true));
		list.add(def("about", NavMenu.TYPE_LINK, "회사소개", "About Us", "/about", 5, false));
		return list;
	}

	private NavMenu def(String code, String type, String ko, String en, String url,
			int index, boolean system) {
		NavMenu menu = new NavMenu();
		menu.setMenuCode(code);
		menu.setMenuType(type);
		menu.setNameKo(ko);
		menu.setNameEn(en);
		menu.setUrl(url);
		menu.setMenuIndex(index);
		menu.setSystemYn(system ? "Y" : "N");
		return menu;
	}

	private int nextIndex() {
		int max = -1;
		for (NavMenu menu : navMenuRepository.findAll()) {
			if (menu.getMenuIndex() != null && menu.getMenuIndex() > max) {
				max = menu.getMenuIndex();
			}
		}
		return max + 1;
	}

	private void stamp(NavMenu row, String adminId) {
		row.setUpdatedAt(LocalDateTime.now());
		row.setUpdatedBy(adminId == null || adminId.length() <= 100
				? adminId
				: adminId.substring(0, 100));
	}

	private String blankTo(String value, String fallback) {
		return value == null || value.isBlank() ? fallback : value.trim();
	}

	private String emptyToNull(String value) {
		return value == null || value.isBlank() ? null : value.trim();
	}

	private void clearCacheAfterCommit() {
		if (!TransactionSynchronizationManager.isSynchronizationActive()) {
			cache.set(null);
			return;
		}
		TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
			@Override
			public void afterCommit() {
				cache.set(null);
			}
		});
	}
}
