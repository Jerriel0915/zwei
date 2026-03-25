package com.zwei.module.iot.rule.domain;

import com.zwei.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class IotRuleDraft extends BaseEntity {
    private static final long serialVersionUID = 5277926233520302936L;

    private Long draftId;

    private Long ruleId;

    private String draftJson;
}

