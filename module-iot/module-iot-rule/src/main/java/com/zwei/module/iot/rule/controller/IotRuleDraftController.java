package com.zwei.module.iot.rule.controller;

import com.zwei.common.annotation.Log;
import com.zwei.common.core.controller.BaseController;
import com.zwei.common.core.domain.AjaxResult;
import com.zwei.common.enums.BusinessType;
import com.zwei.module.iot.rule.domain.IotRule;
import com.zwei.module.iot.rule.service.IIotRuleDraftService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@Slf4j
@RestController
@RequestMapping("/iot/rule/draft")
public class IotRuleDraftController extends BaseController {

    private final IIotRuleDraftService draftService;

    @Autowired
    public IotRuleDraftController(IIotRuleDraftService draftService) {
        this.draftService = draftService;
    }

    @GetMapping("/{ruleId}")
    @PreAuthorize("@ss.hasPermi('iot:rule:query')")
    public AjaxResult getDraft(@PathVariable("ruleId") Long ruleId) {
        IotRule draft = draftService.getDraft(ruleId);
        return AjaxResult.success(draft);
    }

    @PostMapping("/{ruleId}")
    @PreAuthorize("@ss.hasPermi('iot:rule:edit')")
    @Log(title = "规则草稿", businessType = BusinessType.UPDATE)
    public AjaxResult saveDraft(@PathVariable("ruleId") Long ruleId, @Validated @RequestBody IotRule payload) {
        Long draftId = draftService.saveDraft(ruleId, payload, getUsername());
        return AjaxResult.success(draftId);
    }

    @DeleteMapping("/{ruleId}")
    @PreAuthorize("@ss.hasPermi('iot:rule:remove')")
    @Log(title = "规则草稿", businessType = BusinessType.DELETE)
    public AjaxResult deleteDraft(@PathVariable("ruleId") Long ruleId) {
        return toAjax(draftService.deleteDraft(ruleId));
    }

    @PostMapping("/{ruleId}/publish")
    @PreAuthorize("@ss.hasPermi('iot:rule:edit')")
    @Log(title = "发布规则草稿", businessType = BusinessType.UPDATE)
    public AjaxResult publishDraft(@PathVariable("ruleId") Long ruleId) {
        return toAjax(draftService.publishDraft(ruleId, getUsername()));
    }
}

