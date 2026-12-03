package com.meis.saas.system.controller;

import com.meis.saas.common.feature.FeatureCapabilityService;
import com.meis.saas.common.result.Result;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** PLT-HW-OPT-01：租户硬件能力开关快照。 */
@RestController
@RequestMapping("/api/system")
@RequiredArgsConstructor
public class FeatureController {
    private final FeatureCapabilityService features;

    @GetMapping("/features")
    public Result<Map<String, Boolean>> features() {
        return Result.ok(features.snapshot());
    }
}
