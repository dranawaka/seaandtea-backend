package com.seaandtea.controller;

import com.seaandtea.dto.TrafficLiveResponse;
import com.seaandtea.dto.TrafficPagesResponse;
import com.seaandtea.service.TrafficService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/traffic")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin Traffic", description = "Live visitors and tour and guide page views")
public class AdminTrafficController {

    private final TrafficService trafficService;

    @GetMapping("/live")
    @Operation(summary = "Visitors active in the last two minutes")
    public TrafficLiveResponse live() {
        return trafficService.live();
    }

    @GetMapping("/pages")
    @Operation(summary = "Tour and guide view totals", description = "range is 7d, 30d, or all")
    public TrafficPagesResponse pages(@RequestParam(defaultValue = "7d") String range) {
        return trafficService.pages(range);
    }
}
