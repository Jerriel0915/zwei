package com.zwei.module.iot.rule.service;

import com.zwei.module.iot.rule.domain.IotRule;

public interface IIotRuleDraftService {

    IotRule getDraft(Long ruleId);

    Long saveDraft(Long ruleId, IotRule payload, String username);

    int deleteDraft(Long ruleId);

    int publishDraft(Long ruleId, String username);
}

