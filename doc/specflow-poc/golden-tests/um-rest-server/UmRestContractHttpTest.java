/*
 * Copyright (c) 2018-2025 adorsys GmbH and Co. KG
 * All rights are reserved.
 */

package de.adorsys.ledgers.um.rest;

import com.fasterxml.jackson.databind.ObjectMapper;
import de.adorsys.ledgers.um.api.domain.ScaMethodTypeBO;
import de.adorsys.ledgers.um.api.domain.ScaUserDataBO;
import de.adorsys.ledgers.um.api.domain.UserBO;
import de.adorsys.ledgers.um.api.service.UserService;
import de.adorsys.ledgers.util.exception.UserManagementModuleException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Collections;
import java.util.List;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * HTTP 契约级验收测试：不依赖控制器/方法的具体命名，仅校验对外 HTTP 行为。
 * 回放方式：拷贝到目标模块 src/test/java/de/adorsys/ledgers/um/rest/ 后运行 mvn test。
 */
@SpringBootTest(classes = UmRestContractHttpTest.TestApp.class)
@AutoConfigureMockMvc(addFilters = false)
class UmRestContractHttpTest {

    @SpringBootConfiguration
    @EnableAutoConfiguration
    @ComponentScan(basePackages = "de.adorsys.ledgers.um")
    static class TestApp {
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private UserService userService;

    private UserBO sampleUser() {
        UserBO user = new UserBO("vne", "vne@example.com", "12345");
        user.setId("SomeUniqueID");
        return user;
    }

    @Test
    void createUserReturns201AndLocation() throws Exception {
        UserBO user = sampleUser();
        when(userService.create(any(UserBO.class))).thenReturn(user);

        mockMvc.perform(post("/users/")
                       .contentType(MediaType.APPLICATION_JSON)
                       .content(objectMapper.writeValueAsString(user)))
               .andExpect(status().isCreated())
               .andExpect(header().string("Location", "/users/vne"));

        verify(userService, times(1)).create(any(UserBO.class));
    }

    @Test
    void getUserByLoginReturns200() throws Exception {
        UserBO user = sampleUser();
        when(userService.findByLogin("vne")).thenReturn(user);

        mockMvc.perform(get("/users/").param("login", "vne"))
               .andExpect(status().isOk())
               .andExpect(jsonPath("$.id").value("SomeUniqueID"))
               .andExpect(jsonPath("$.login").value("vne"));

        verify(userService, times(1)).findByLogin("vne");
    }

    @Test
    void getUserByIdReturns200() throws Exception {
        UserBO user = sampleUser();
        when(userService.findById("SomeUniqueID")).thenReturn(user);

        mockMvc.perform(get("/users/SomeUniqueID"))
               .andExpect(status().isOk())
               .andExpect(jsonPath("$.id").value("SomeUniqueID"))
               .andExpect(jsonPath("$.login").value("vne"));

        verify(userService, times(1)).findById("SomeUniqueID");
    }

    @Test
    void updateScaDataReturns201AndLocation() throws Exception {
        UserBO user = sampleUser();
        when(userService.findById("SomeUniqueID")).thenReturn(user);
        when(userService.updateScaData(anyList(), eq("vne"))).thenReturn(user);
        List<ScaUserDataBO> scaData = Collections.singletonList(
                new ScaUserDataBO(ScaMethodTypeBO.SMTP_OTP, "vne@example.com"));

        mockMvc.perform(put("/users/SomeUniqueID/sca-data")
                       .contentType(MediaType.APPLICATION_JSON)
                       .content(objectMapper.writeValueAsString(scaData)))
               .andExpect(status().isCreated())
               .andExpect(header().string("Location", "/users/SomeUniqueID"));

        verify(userService, times(1)).findById("SomeUniqueID");
        verify(userService, times(1)).updateScaData(anyList(), eq("vne"));
    }

    @Test
    void listUsersUsesFixedPagingAndAllRouteHasPriority() throws Exception {
        when(userService.listUsers(0, 10)).thenReturn(Collections.singletonList(sampleUser()));

        mockMvc.perform(get("/users/all"))
               .andExpect(status().isOk())
               .andExpect(jsonPath("$[0].login").value("vne"));

        verify(userService, times(1)).listUsers(0, 10);
        verify(userService, never()).findById(anyString());
    }

    @Test
    void domainExceptionMapsTo404OnGetById() throws Exception {
        when(userService.findById("missing"))
                .thenThrow(UserManagementModuleException.builder().devMsg("not found").build());

        mockMvc.perform(get("/users/missing"))
               .andExpect(status().isNotFound());

        verify(userService, times(1)).findById("missing");
    }

    @Test
    void domainExceptionMapsTo404OnGetByLogin() throws Exception {
        when(userService.findByLogin("missing"))
                .thenThrow(UserManagementModuleException.builder().devMsg("not found").build());

        mockMvc.perform(get("/users/").param("login", "missing"))
               .andExpect(status().isNotFound());

        verify(userService, times(1)).findByLogin("missing");
    }

    @Test
    void domainExceptionMapsTo404OnUpdateScaData() throws Exception {
        when(userService.findById("missing"))
                .thenThrow(UserManagementModuleException.builder().devMsg("not found").build());

        mockMvc.perform(put("/users/missing/sca-data")
                       .contentType(MediaType.APPLICATION_JSON)
                       .content("[]"))
               .andExpect(status().isNotFound());

        verify(userService, times(1)).findById("missing");
        verify(userService, never()).updateScaData(anyList(), anyString());
    }
}
