package com.dev.BionLifeScienceWeb.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.dev.BionLifeScienceWeb.model.NavMenu;

public interface NavMenuRepository extends JpaRepository<NavMenu, Long> {

	List<NavMenu> findAllByOrderByMenuIndexAscMenuIdAsc();
}
