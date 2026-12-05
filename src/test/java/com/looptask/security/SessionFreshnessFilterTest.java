package com.looptask.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.looptask.user.AccountStatus;
import com.looptask.user.Role;
import com.looptask.user.User;
import com.looptask.user.UserRepository;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SessionFreshnessFilterTest {

    @AfterEach
    void cleanup() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void suspendedUserImmediatelyBlockedAndSessionCleared() throws Exception {
        User cachedUser = new User("s@glbitm.ac.in", "hash", Role.STUDENT, 1L);
        ReflectionTestUtils.setField(cachedUser, "id", 10L);
        ReflectionTestUtils.setField(cachedUser, "accountStatus", AccountStatus.ACTIVE);
        ReflectionTestUtils.setField(cachedUser, "emailVerified", true);
        CustomUserDetails cached = new CustomUserDetails(cachedUser);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(cached, null, cached.getAuthorities())
        );

        User suspendedDbUser = new User("s@glbitm.ac.in", "hash", Role.STUDENT, 1L);
        ReflectionTestUtils.setField(suspendedDbUser, "id", 10L);
        ReflectionTestUtils.setField(suspendedDbUser, "accountStatus", AccountStatus.SUSPENDED);
        ReflectionTestUtils.setField(suspendedDbUser, "emailVerified", true);

        UserRepository repo = mock(UserRepository.class);
        when(repo.findById(10L)).thenReturn(Optional.of(suspendedDbUser));
        @SuppressWarnings("unchecked")
        ObjectProvider<UserRepository> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(repo);

        SessionFreshnessFilter filter = new SessionFreshnessFilter(
                provider, new HttpSessionSecurityContextRepository(), new ObjectMapper().findAndRegisterModules()
        );
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/v1/student/dashboard");
        MockHttpServletResponse res = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(req, res, chain);

        assertEquals(403, res.getStatus());
        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verify(chain, never()).doFilter(req, res);
    }

    @Test
    void driftedCollegeIdRefreshesPrincipalInSecurityContext() throws Exception {
        User oldUser = new User("s@glbitm.ac.in", "hash", Role.STUDENT, null);
        ReflectionTestUtils.setField(oldUser, "id", 10L);
        ReflectionTestUtils.setField(oldUser, "accountStatus", AccountStatus.ACTIVE);
        ReflectionTestUtils.setField(oldUser, "emailVerified", true);
        CustomUserDetails oldPrincipal = new CustomUserDetails(oldUser);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(oldPrincipal, null, oldPrincipal.getAuthorities())
        );

        User freshDbUser = new User("s@glbitm.ac.in", "hash", Role.STUDENT, 2L);
        ReflectionTestUtils.setField(freshDbUser, "id", 10L);
        ReflectionTestUtils.setField(freshDbUser, "accountStatus", AccountStatus.ACTIVE);
        ReflectionTestUtils.setField(freshDbUser, "emailVerified", true);

        UserRepository repo = mock(UserRepository.class);
        when(repo.findById(10L)).thenReturn(Optional.of(freshDbUser));
        @SuppressWarnings("unchecked")
        ObjectProvider<UserRepository> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(repo);

        SessionFreshnessFilter filter = new SessionFreshnessFilter(
                provider, new HttpSessionSecurityContextRepository(), new ObjectMapper().findAndRegisterModules()
        );
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/v1/tasks");
        MockHttpServletResponse res = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(req, res, chain);

        verify(chain).doFilter(req, res);
        CustomUserDetails refreshed = (CustomUserDetails) SecurityContextHolder.getContext()
                .getAuthentication().getPrincipal();
        assertEquals(2L, refreshed.getCollegeId());
    }

    @Test
    void deletedUserImmediatelyBlockedAndSessionCleared() throws Exception {
        User cachedUser = new User("s@glbitm.ac.in", "hash", Role.STUDENT, 1L);
        ReflectionTestUtils.setField(cachedUser, "id", 10L);
        ReflectionTestUtils.setField(cachedUser, "accountStatus", AccountStatus.ACTIVE);
        ReflectionTestUtils.setField(cachedUser, "emailVerified", true);
        CustomUserDetails cached = new CustomUserDetails(cachedUser);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(cached, null, cached.getAuthorities())
        );

        User deletedDbUser = new User("deleted-user-10@deleted.looptask.local", "hash", Role.STUDENT, 1L);
        ReflectionTestUtils.setField(deletedDbUser, "id", 10L);
        ReflectionTestUtils.setField(deletedDbUser, "accountStatus", AccountStatus.DELETED);
        ReflectionTestUtils.setField(deletedDbUser, "emailVerified", false);

        UserRepository repo = mock(UserRepository.class);
        when(repo.findById(10L)).thenReturn(Optional.of(deletedDbUser));
        @SuppressWarnings("unchecked")
        ObjectProvider<UserRepository> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(repo);

        SessionFreshnessFilter filter = new SessionFreshnessFilter(
                provider, new HttpSessionSecurityContextRepository(), new ObjectMapper().findAndRegisterModules()
        );
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/v1/student/dashboard");
        MockHttpServletResponse res = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(req, res, chain);

        assertEquals(403, res.getStatus());
        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verify(chain, never()).doFilter(req, res);
    }
}
