package com.dev.BionLifeScienceWeb.model;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;

import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "nav_menu")
@Getter
@Setter
public class NavMenu {

	public static final String TYPE_LINK = "LINK";
	public static final String TYPE_PRODUCT = "PRODUCT";
	public static final String TYPE_MODAL = "MODAL";

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "menu_id")
	private Long menuId;

	@Column(name = "menu_code", length = 40)
	private String menuCode;

	@Column(name = "menu_type", nullable = false, length = 20)
	private String menuType = TYPE_LINK;

	@Column(name = "name_ko", nullable = false, length = 100)
	private String nameKo;

	@Column(name = "name_en", length = 100)
	private String nameEn;

	@Column(name = "url", length = 255)
	private String url;

	@Column(name = "new_window_yn", nullable = false, length = 1)
	private String newWindowYn = "N";

	@Column(name = "menu_index", nullable = false)
	private Integer menuIndex = 0;

	@Column(name = "visible_yn", nullable = false, length = 1)
	private String visibleYn = "Y";

	@Column(name = "system_yn", nullable = false, length = 1)
	private String systemYn = "N";

	@Column(name = "updated_at")
	private LocalDateTime updatedAt;

	@Column(name = "updated_by", length = 100)
	private String updatedBy;

	@Transient
	public boolean isVisible() {
		return !"N".equals(visibleYn);
	}

	/** 관리자에서 지울 수 있는지. 제품·고객문의는 지우면 되돌릴 방법이 없다 */
	@Transient
	public boolean isSystem() {
		return "Y".equals(systemYn);
	}

	@Transient
	public boolean isNewWindow() {
		return "Y".equals(newWindowYn);
	}

	@Transient
	public boolean isProduct() {
		return TYPE_PRODUCT.equals(menuType);
	}

	@Transient
	public boolean isModal() {
		return TYPE_MODAL.equals(menuType);
	}

	@Transient
	public boolean isLink() {
		return !isProduct() && !isModal();
	}
}
