package com.seaandtea.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class TrafficPresenceRequest {

    @NotBlank
    private String visitorKey;

    @NotBlank
    @Size(max = 300)
    private String path;

    private String pageType;

    private Long pageId;
}
