package com.dev.BionLifeScienceWeb.dto;

import java.util.List;

import org.springframework.util.AutoPopulatingList;

import com.dev.BionLifeScienceWeb.model.NavMenu;

import lombok.Getter;
import lombok.Setter;

/**
 * 상단 메뉴 목록을 한 번에 받는 폼.
 *
 * 화면에서 menus[0].nameKo 처럼 넘어온다. 줄 수가 정해져 있지 않아
 * AutoPopulatingList 를 쓴다. 보통 ArrayList 면 범위를 넘었다고 깨진다.
 */
@Getter
@Setter
public class NavMenuForm {

	private List<NavMenu> menus = new AutoPopulatingList<>(NavMenu.class);
}
