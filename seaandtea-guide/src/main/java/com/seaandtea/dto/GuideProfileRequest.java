package com.seaandtea.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GuideProfileRequest {
    
    @NotBlank(message = "Bio is required")
    @Size(min = 50, message = "Bio must be at least 50 characters long")
    private String bio;

    @Size(max = 500, message = "Address cannot exceed 500 characters")
    private String address;

    @Size(max = 32, message = "National ID cannot exceed 32 characters")
    private String nationalId;

    @Size(max = 64, message = "Licence number cannot exceed 64 characters")
    private String licenceNumber;
    
    @NotNull(message = "Hourly rate is required")
    @DecimalMin(value = "0.01", message = "Hourly rate must be greater than 0")
    @Digits(integer = 5, fraction = 2, message = "Hourly rate must have up to 5 digits and 2 decimal places")
    private BigDecimal hourlyRate;
    
    @DecimalMin(value = "0.01", message = "Daily rate must be greater than 0")
    @Digits(integer = 5, fraction = 2, message = "Daily rate must have up to 5 digits and 2 decimal places")
    private BigDecimal dailyRate;
    
    @NotNull(message = "Response time is required")
    @Min(value = 1, message = "Response time must be at least 1 hour")
    @Max(value = 168, message = "Response time cannot exceed 168 hours (1 week)")
    private Integer responseTimeHours;
    
    @NotNull(message = "Availability status is required")
    private Boolean isAvailable;
    
    @NotEmpty(message = "At least one specialty is required")
    @Size(max = 10, message = "Maximum 10 specialties allowed")
    private List<GuideSpecialtyRequest> specialties;
    
    @NotEmpty(message = "At least one language is required")
    @Size(max = 5, message = "Maximum 5 languages allowed")
    private List<GuideLanguageRequest> languages;
    
    @Size(max = 10, message = "Maximum 10 verification documents allowed")
    private List<String> verificationDocuments;

    @Min(value = 0, message = "Image position must be between 0 and 100")
    @Max(value = 100, message = "Image position must be between 0 and 100")
    private Integer imageFocusX;

    @Min(value = 0, message = "Image position must be between 0 and 100")
    @Max(value = 100, message = "Image position must be between 0 and 100")
    private Integer imageFocusY;

    @Min(value = 100, message = "Image zoom must be between 100 and 200")
    @Max(value = 200, message = "Image zoom must be between 100 and 200")
    private Integer imageFocusZoom;
    
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class GuideSpecialtyRequest {
        @NotBlank(message = "Specialty name is required")
        private String specialty;
        
        @Min(value = 0, message = "Years of experience cannot be negative")
        @Max(value = 50, message = "Years of experience cannot exceed 50")
        private Integer yearsExperience;
        
        private String certificationUrl;
    }
    
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class GuideLanguageRequest {
        @NotBlank(message = "Language is required")
        private String language;
        
        @NotNull(message = "Proficiency level is required")
        private String proficiencyLevel;
    }
}
