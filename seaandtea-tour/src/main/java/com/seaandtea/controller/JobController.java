package com.seaandtea.controller;

import com.seaandtea.enquiry.EnquiryPlatform;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/internal/jobs")
@RequiredArgsConstructor
public class JobController {

    private final EnquiryPlatform platform;

    @PostMapping("/sweep")
    public Map<String, Object> sweep() {
        return platform.sweep();
    }
}
