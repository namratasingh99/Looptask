package com.looptask.payment;

import com.looptask.config.SecurityConfig;
import com.looptask.payment.dto.PaymentRecordResponse;
import com.looptask.security.CustomUserDetails;
import com.looptask.security.InMemoryRateLimiter;
import com.looptask.security.RestAccessDeniedHandler;
import com.looptask.security.RestAuthenticationEntryPoint;
import com.looptask.user.AccountStatus;
import com.looptask.user.Role;
import com.looptask.user.User;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(PaymentController.class)
@Import({
        SecurityConfig.class,
        RestAuthenticationEntryPoint.class,
        RestAccessDeniedHandler.class,
        InMemoryRateLimiter.class
})
class PaymentControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PaymentService paymentService;

    private Authentication auth(Long userId, Role role) {
        User user = new User("u" + userId + "@glbitm.ac.in", "hash", role, 1L);
        ReflectionTestUtils.setField(user, "id", userId);
        ReflectionTestUtils.setField(user, "accountStatus", AccountStatus.ACTIVE);
        ReflectionTestUtils.setField(user, "emailVerified", true);
        CustomUserDetails details = new CustomUserDetails(user);
        return new UsernamePasswordAuthenticationToken(details, null, details.getAuthorities());
    }

    @Test
    void payerConfirmEndpointEnforcesStudentRoleAndReturnsUpdatedStatus() throws Exception {
        PaymentRecordResponse response = new PaymentRecordResponse(
                1L, 5L, 10L, "Creator", 20L, "Freelancer",
                new BigDecimal("2000.00"), new BigDecimal("2000.00"), "INR",
                PaymentMethod.UPI, "UTR123", PaymentStatus.MARKED_PAID_BY_CREATOR,
                true, Instant.now(), false, null, List.of(), List.of(), Instant.now()
        );
        when(paymentService.payerMarkPaid(eq(5L), eq(10L), any(), any())).thenReturn(response);

        mockMvc.perform(post("/api/v1/projects/5/payment/payer-confirm")
                        .with(authentication(auth(10L, Role.STUDENT)))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "paidAmount": 2000.00,
                                  "paymentMethod": "UPI",
                                  "referenceNote": "UTR123"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("MARKED_PAID_BY_CREATOR"))
                .andExpect(jsonPath("$.data.payerConfirmed").value(true))
                .andExpect(jsonPath("$.data.payeeConfirmed").value(false));
    }

    @Test
    void paymentEndpointsEnforceValidationCsrfAndStudentRole() throws Exception {
        PaymentRecordResponse confirmed = new PaymentRecordResponse(
                1L, 5L, 10L, "Creator", 20L, "Freelancer",
                new BigDecimal("500.00"), new BigDecimal("500.00"), "INR",
                PaymentMethod.UPI, "UTR500", PaymentStatus.CONFIRMED_BY_BOTH,
                true, Instant.now(), true, Instant.now(), List.of(), List.of(), Instant.now()
        );
        when(paymentService.getOrInitializeProjectPayment(5L, 20L)).thenReturn(confirmed);
        when(paymentService.payeeConfirmReceipt(eq(5L), eq(20L), any(), any())).thenReturn(confirmed);

        mockMvc.perform(get("/api/v1/projects/5/payment")
                        .with(authentication(auth(20L, Role.STUDENT))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CONFIRMED_BY_BOTH"));

        mockMvc.perform(post("/api/v1/projects/5/payment/payer-confirm")
                        .with(authentication(auth(10L, Role.STUDENT)))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "paidAmount": 0,
                                  "paymentMethod": "UPI"
                                }
                                """))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/v1/projects/5/payment/payee-confirm")
                        .with(authentication(auth(20L, Role.STUDENT)))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.payeeConfirmed").value(true));

        mockMvc.perform(post("/api/v1/projects/5/payment/payee-confirm")
                        .with(authentication(auth(20L, Role.STUDENT)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/projects/5/payment")
                        .with(authentication(auth(99L, Role.COLLEGE_ADMIN))))
                .andExpect(status().isForbidden());
    }
}
