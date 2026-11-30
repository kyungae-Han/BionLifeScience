package com.dev.BionLifeScienceWeb.repository.booking;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.dev.BionLifeScienceWeb.model.booking.AnalysisSetting;

/** 설정은 PK 1 한 행뿐이다. 찾는 메서드를 따로 두지 않는다 */
@Repository
public interface AnalysisSettingRepository extends JpaRepository<AnalysisSetting, Long> {
}
