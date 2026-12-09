package com.seaandtea.dto;

import lombok.Builder;
import lombok.Value;

import java.time.LocalDateTime;

@Value
@Builder
public class ContactMessageResponse {
    Long id;
    String name;
    String email;
    String subject;
    String message;
    LocalDateTime createdAt;
    boolean emailed;
}
