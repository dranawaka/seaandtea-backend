package com.seaandtea.dto;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class AdminAccessRequest {

    @NotNull(message = "Say whether this account should be an admin")
    private Boolean admin;
}
