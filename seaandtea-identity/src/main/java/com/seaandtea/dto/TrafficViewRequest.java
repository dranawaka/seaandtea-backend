package com.seaandtea.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class TrafficViewRequest {

    @NotBlank
    private String visitorKey;

    @NotBlank
    private String pageType;

    @NotNull
    private Long pageId;
}
