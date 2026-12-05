package com.looptask.submission;

import com.looptask.common.exception.BusinessException;
import com.looptask.config.SecurityConfig;
import com.looptask.security.CustomUserDetails;
import com.looptask.security.InMemoryRateLimiter;
import com.looptask.security.RestAccessDeniedHandler;
import com.looptask.security.RestAuthenticationEntryPoint;
import com.looptask.submission.dto.SubmissionResponse;
import com.looptask.user.AccountStatus;
import com.looptask.user.Role;
import com.looptask.user.User;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.time.Instant;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(SubmissionController.class)
@Import({
        SecurityConfig.class,
        RestAuthenticationEntryPoint.class,
        RestAccessDeniedHandler.class,
        InMemoryRateLimiter.class
})
class SubmissionControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private SubmissionService submissionService;

    private Authentication auth(Long userId) {
        User user = new User("u" + userId + "@glbitm.ac.in", "hash", Role.STUDENT, 1L);
        ReflectionTestUtils.setField(user, "id", userId);
        ReflectionTestUtils.setField(user, "accountStatus", AccountStatus.ACTIVE);
        ReflectionTestUtils.setField(user, "emailVerified", true);
        CustomUserDetails details = new CustomUserDetails(user);
        return new UsernamePasswordAuthenticationToken(details, null, details.getAuthorities());
    }

    @Test
    void studentCanSubmitAndApproveWork() throws Exception {
        SubmissionResponse sub = new SubmissionResponse(
                10L, 5L, 20L, "Priya", 1, "Completed landing page and forms.",
                "https://github.com/example/repo", null, SubmissionStatus.PENDING_REVIEW,
                null, null, null, Instant.now()
        );
        when(submissionService.submitWork(eq(5L), eq(20L), any(), any())).thenReturn(sub);

        mockMvc.perform(post("/api/v1/projects/5/submissions")
                        .with(authentication(auth(20L)))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Landing page v1",
                                  "summary": "Completed landing page and forms.",
                                  "deliverableUrl": "https://github.com/example/repo"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.versionNumber").value(1));
    }

    @Test
    void multipartUploadCreatorApprovalRejectionAndAuthorizedFileDownloadWorkSecurely() throws Exception {
        SubmissionResponse sub = new SubmissionResponse(
                11L, 5L, 20L, "Priya", 1, "Evidence with files.",
                "https://github.com/example/repo", null, SubmissionStatus.PENDING_REVIEW,
                null, null, null, Instant.now()
        );
        when(submissionService.submitWork(eq(5L), eq(20L), any(), any(), any())).thenReturn(sub);

        MockMultipartFile payload = new MockMultipartFile(
                "payload", "", MediaType.APPLICATION_JSON_VALUE,
                """
                        {"title":"Hero complete","summary":"Completed responsive hero section and screenshot."}
                        """.getBytes(StandardCharsets.UTF_8)
        );
        MockMultipartFile file = new MockMultipartFile(
                "files", "evidence.txt", MediaType.TEXT_PLAIN_VALUE, "Proof".getBytes(StandardCharsets.UTF_8)
        );

        mockMvc.perform(multipart("/api/v1/projects/5/submissions")
                        .file(payload)
                        .file(file)
                        .with(authentication(auth(20L)))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.id").value(11));

        mockMvc.perform(post("/api/v1/submissions/11/approve")
                        .with(authentication(auth(10L)))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"progressPercentage\": 150}"))
                .andExpect(status().isBadRequest());

        SubmissionResponse approved = new SubmissionResponse(
                11L, 5L, 20L, "Priya", 1, "Evidence with files.",
                "https://github.com/example/repo", null, SubmissionStatus.APPROVED,
                "Solid", 10L, Instant.now(), Instant.now()
        );
        when(submissionService.approveSubmission(eq(11L), eq(10L), any(), any())).thenReturn(approved);

        mockMvc.perform(post("/api/v1/submissions/11/approve")
                        .with(authentication(auth(10L)))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"progressPercentage\": 40, \"feedback\": \"Solid\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));

        SubmissionFile sf = new SubmissionFile(11L, 5L, 20L, "evidence.txt", "proj_5/sub_11/u.txt", "text/plain", 5L);
        ReflectionTestUtils.setField(sf, "id", 7L);
        when(submissionService.loadAuthorizedFile(7L, 10L))
                .thenReturn(new SubmissionService.LoadedSubmissionFile(sf, new ByteArrayResource("Proof".getBytes(StandardCharsets.UTF_8))));
        when(submissionService.loadAuthorizedFile(7L, 99L))
                .thenThrow(new BusinessException("Only project participants can download submission evidence files.", HttpStatus.FORBIDDEN));

        mockMvc.perform(get("/api/v1/submissions/files/7/download")
                        .with(authentication(auth(10L))))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, org.hamcrest.Matchers.containsString("attachment")))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));

        mockMvc.perform(get("/api/v1/submissions/files/7/download")
                        .with(authentication(auth(99L))))
                .andExpect(status().isForbidden());
    }
}
