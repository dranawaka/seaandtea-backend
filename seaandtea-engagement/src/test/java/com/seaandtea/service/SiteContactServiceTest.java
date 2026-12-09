package com.seaandtea.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.seaandtea.entity.AppSetting;
import com.seaandtea.exception.CodedException;
import com.seaandtea.repository.AppSettingRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SiteContactServiceTest {

    @Mock
    private AppSettingRepository settings;

    private SiteContactService service;

    @BeforeEach
    void setUp() {
        service = new SiteContactService(settings, new ObjectMapper());
    }

    @Test
    void missingRowPublishesTheStartingEmailAndNoAddress() {
        when(settings.findById(SiteContactService.KEY)).thenReturn(Optional.empty());

        Map<String, Object> published = service.publicDetails();

        assertEquals(List.of(SiteContactService.DEFAULT_EMAIL), published.get("emails"));
        assertEquals(List.of(), published.get("phones"));
        assertEquals("", published.get("address"));
    }

    @Test
    void hiddenAddressAndPhoneStaySavedButLeaveThePublicSite() {
        when(settings.findById(SiteContactService.KEY)).thenReturn(Optional.empty());
        when(settings.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        Map<String, Object> saved = service.save(Map.of(
                "emails", List.of(Map.of("value", "Desk@SeaAndTea.com", "visible", true)),
                "phones", List.of(
                        Map.of("value", "+94 11 200 0000", "visible", true),
                        Map.of("value", "+94 77 000 0000", "visible", false)
                ),
                "address", Map.of("value", "12 Galle Road\nColombo", "visible", false)
        ), 4L);

        ArgumentCaptor<AppSetting> captor = ArgumentCaptor.forClass(AppSetting.class);
        verify(settings).save(captor.capture());
        when(settings.findById(SiteContactService.KEY)).thenReturn(Optional.of(captor.getValue()));

        @SuppressWarnings("unchecked")
        Map<String, Object> address = (Map<String, Object>) saved.get("address");
        assertEquals("12 Galle Road\nColombo", address.get("value"));
        assertEquals(false, address.get("visible"));

        Map<String, Object> published = service.publicDetails();
        assertEquals(List.of("desk@seaandtea.com"), published.get("emails"));
        assertEquals(List.of("+94 11 200 0000"), published.get("phones"));
        assertEquals("", published.get("address"));
        assertFalse(published.values().stream().anyMatch(value -> String.valueOf(value).contains("Colombo")));
    }

    @Test
    void rejectsAnInvalidEmail() {
        CodedException error = assertThrows(CodedException.class, () -> service.save(Map.of(
                "emails", List.of(Map.of("value", "not-an-email", "visible", true)),
                "phones", List.of(),
                "address", Map.of("value", "", "visible", false)
        ), 4L));

        assertEquals(400, error.getStatus());
    }
}
