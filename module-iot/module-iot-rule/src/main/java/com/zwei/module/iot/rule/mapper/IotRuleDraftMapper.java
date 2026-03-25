package com.zwei.module.iot.rule.mapper;

import com.zwei.module.iot.rule.domain.IotRuleDraft;
import org.apache.ibatis.annotations.Param;

public interface IotRuleDraftMapper {

    IotRuleDraft selectDraftByRuleId(@Param("ruleId") Long ruleId);

    int insertDraft(IotRuleDraft draft);

    int updateDraftByRuleId(IotRuleDraft draft);

    int deleteDraftByRuleId(@Param("ruleId") Long ruleId);
}

