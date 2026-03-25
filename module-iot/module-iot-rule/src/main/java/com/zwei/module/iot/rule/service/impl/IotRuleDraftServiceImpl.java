package com.zwei.module.iot.rule.service.impl;

import com.alibaba.fastjson2.JSON;
import com.zwei.common.exception.ServiceException;
import com.zwei.common.utils.DateUtils;
import com.zwei.module.iot.rule.domain.IotRule;
import com.zwei.module.iot.rule.domain.IotRuleDraft;
import com.zwei.module.iot.rule.mapper.IotRuleDraftMapper;
import com.zwei.module.iot.rule.service.IIotRuleDraftService;
import com.zwei.module.iot.rule.service.IIotRuleService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class IotRuleDraftServiceImpl implements IIotRuleDraftService {

    private final IotRuleDraftMapper draftMapper;
    private final IIotRuleService ruleService;

    @Autowired
    public IotRuleDraftServiceImpl(IotRuleDraftMapper draftMapper, IIotRuleService ruleService) {
        this.draftMapper = draftMapper;
        this.ruleService = ruleService;
    }

    @Override
    public IotRule getDraft(Long ruleId) {
        if (ruleId == null) {
            return null;
        }
        IotRuleDraft draft = draftMapper.selectDraftByRuleId(ruleId);
        if (draft == null || draft.getDraftJson() == null) {
            return null;
        }
        try {
            IotRule parsed = JSON.parseObject(draft.getDraftJson(), IotRule.class);
            if (parsed != null) {
                parsed.setRuleId(ruleId);
            }
            return parsed;
        } catch (Exception e) {
            throw new ServiceException("草稿解析失败: " + e.getMessage());
        }
    }

    @Override
    @Transactional
    public Long saveDraft(Long ruleId, IotRule payload, String username) {
        if (ruleId == null) {
            throw new ServiceException("ruleId 不能为空");
        }
        if (payload == null) {
            throw new ServiceException("草稿内容不能为空");
        }
        payload.setRuleId(ruleId);

        String json = JSON.toJSONString(payload);

        IotRuleDraft exists = draftMapper.selectDraftByRuleId(ruleId);
        if (exists == null) {
            IotRuleDraft draft = new IotRuleDraft();
            draft.setRuleId(ruleId);
            draft.setDraftJson(json);
            draft.setCreateBy(username);
            draft.setUpdateBy(username);
            draft.setCreateTime(DateUtils.getNowDate());
            draft.setUpdateTime(DateUtils.getNowDate());
            draftMapper.insertDraft(draft);
            return draft.getDraftId();
        }

        exists.setDraftJson(json);
        exists.setUpdateBy(username);
        exists.setUpdateTime(DateUtils.getNowDate());
        draftMapper.updateDraftByRuleId(exists);
        return exists.getDraftId();
    }

    @Override
    @Transactional
    public int deleteDraft(Long ruleId) {
        if (ruleId == null) {
            return 0;
        }
        return draftMapper.deleteDraftByRuleId(ruleId);
    }

    @Override
    @Transactional
    public int publishDraft(Long ruleId, String username) {
        if (ruleId == null) {
            throw new ServiceException("ruleId 不能为空");
        }
        IotRuleDraft draft = draftMapper.selectDraftByRuleId(ruleId);
        if (draft == null || draft.getDraftJson() == null) {
            throw new ServiceException("草稿不存在");
        }

        IotRule payload;
        try {
            payload = JSON.parseObject(draft.getDraftJson(), IotRule.class);
        } catch (Exception e) {
            throw new ServiceException("草稿解析失败: " + e.getMessage());
        }
        if (payload == null) {
            throw new ServiceException("草稿内容为空");
        }

        payload.setRuleId(ruleId);
        payload.setUpdateBy(username);

        int rows = ruleService.updateIotRule(payload);
        draftMapper.deleteDraftByRuleId(ruleId);
        return rows;
    }
}

