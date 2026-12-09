package com.seaandtea.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class NewsPostCreateRequest {

    @NotBlank(message = "Title is required")
    @Size(max = 500, message = "Title cannot exceed 500 characters")
    private String title;

    @NotBlank(message = "Body is required")
    @Size(max = 200_000, message = "Body cannot exceed 200000 characters")
    private String body;

    @Size(max = 500, message = "Excerpt cannot exceed 500 characters")
    private String excerpt;

    @Size(max = 1000, message = "Cover image URL cannot exceed 1000 characters")
    private String coverImageUrl;

    @Size(max = 200, message = "Author name cannot exceed 200 characters")
    private String authorName;

    @Size(max = 1000, message = "Author image URL cannot exceed 1000 characters")
    private String authorImageUrl;

    private Boolean isPublished = true;
}
