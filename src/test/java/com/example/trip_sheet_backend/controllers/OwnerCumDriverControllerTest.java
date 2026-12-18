package com.example.trip_sheet_backend.controllers;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.data.web.PageableHandlerMethodArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import com.example.trip_sheet_backend.services.OwnerCumDriverManagement;
import com.example.trip_sheet_backend.services.OwnerCumDriverService;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class OwnerCumDriverControllerTest {
  private final OwnerCumDriverManagement management = mock();
  private final MockMvc mvc = MockMvcBuilders.standaloneSetup(
      new OwnerCumDriverController(mock(OwnerCumDriverService.class), management))
      .setCustomArgumentResolvers(new PageableHandlerMethodArgumentResolver()).build();
  private final UUID id = UUID.randomUUID();
  private final String path = "/owner-cum-drivers/" + id;

  @Test
  void bindsAllManagementRoutes() throws Exception {
    mvc.perform(get("/owner-cum-drivers?active=true&search=Ram&page=0&size=5")).andExpect(status().isOk());
    verify(management).list(eq(true), eq("Ram"), argThat(p -> p.getPageSize() == 5), any());
    mvc.perform(get(path)).andExpect(status().isOk());
    mvc.perform(get(path + "/rate-cards")).andExpect(status().isOk());
    mvc.perform(put(path).contentType("application/json").content("""
        {"driverInfo":{"fullName":"Ram","phoneNumber":"9876543210","licenceNumber":"DL123",
        "licenceExpiry":"2099-01-01"},"vehicleInfo":{"registrationNumber":"KA01AB1234","model":"Etios",
        "vehicleTypeId":"%s","fuelType":"DIESEL"}}
        """.formatted(UUID.randomUUID()))).andExpect(status().isOk());
    mvc.perform(put(path + "/rate-cards").contentType("application/json").content("""
        {"rateCardItems":[{"dutyTypeId":"%s","baseFare":1000,"extraKmCharges":12,"extraHrCharges":100}]}
        """.formatted(UUID.randomUUID()))).andExpect(status().isOk());
    mvc.perform(patch(path + "/status").contentType("application/json").content("{\"active\":false}"))
        .andExpect(status().isOk());
    verify(management).status(eq(id), eq(false), any());
    mvc.perform(post(path + "/convert-to-vendor-partner").contentType("application/json").content("""
        {"partnerVendorId":"%s","city":"Chennai","validFrom":1796063400000,"validTo":4102444800000}
        """.formatted(UUID.randomUUID()))).andExpect(status().isOk());
    mvc.perform(delete(path)).andExpect(status().isOk());
    verify(management).delete(eq(id), any());
  }

  @Test
  void rejectsEmptyRatesAndMissingStatus() throws Exception {
    mvc.perform(put(path + "/rate-cards").contentType("application/json").content("{\"rateCardItems\":[]}"))
        .andExpect(status().isBadRequest());
    mvc.perform(patch(path + "/status").contentType("application/json").content("{}"))
        .andExpect(status().isBadRequest());
    verifyNoInteractions(management);
  }
}
