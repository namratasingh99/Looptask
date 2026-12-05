package com.looptask.bootstrap;

import com.looptask.audit.AuditAction;
import com.looptask.audit.AuditService;
import com.looptask.user.AccountStatus;
import com.looptask.user.Role;
import com.looptask.user.User;
import com.looptask.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SuperAdminInitializerTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private AuditService auditService;
    @Mock
    private TransactionTemplate transactionTemplate;

    private final PasswordEncoder passwordEncoder = Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8();

    @BeforeEach
    void setUp() {
        when(transactionTemplate.execute(any())).thenAnswer(invocation -> {
            @SuppressWarnings("unchecked")
            TransactionCallback<Object> callback = invocation.getArgument(0);
            return callback.doInTransaction(mock(TransactionStatus.class));
        });
    }

    @Test
    void skipsWhenSuperAdminAlreadyExists() {
        when(userRepository.existsByRole(Role.SUPER_ADMIN)).thenReturn(true);

        SuperAdminInitializer initializer = new SuperAdminInitializer(
                userRepository, passwordEncoder, auditService, transactionTemplate,
                "owner@looptask.in", "StrongPass@123"
        );
        initializer.run(null);

        verify(userRepository, never()).save(any());
        verify(auditService, never()).record(any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void createsSuperAdminAndCommitsBeforeWritingAuditLog() {
        when(userRepository.existsByRole(Role.SUPER_ADMIN)).thenReturn(false);
        when(userRepository.existsByEmailIgnoreCase("owner@looptask.in")).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> {
            User u = invocation.getArgument(0);
            ReflectionTestUtils.setField(u, "id", 1L);
            return u;
        });

        SuperAdminInitializer initializer = new SuperAdminInitializer(
                userRepository, passwordEncoder, auditService, transactionTemplate,
                "Owner@LoopTask.in", "StrongPass@123"
        );
        initializer.run(null);

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        InOrder order = inOrder(transactionTemplate, userRepository, auditService);
        order.verify(transactionTemplate).execute(any());
        order.verify(userRepository).save(captor.capture());
        order.verify(auditService).record(
                eq(1L), eq("SUPER_ADMIN"), eq(AuditAction.SUPER_ADMIN_BOOTSTRAPPED),
                eq("USER"), eq(1L), eq(null), eq("127.0.0.1"), any()
        );

        User saved = captor.getValue();
        assertThat(saved.getRole()).isEqualTo(Role.SUPER_ADMIN);
        assertThat(saved.getCollegeId()).isNull();
        assertThat(saved.isEmailVerified()).isTrue();
        assertThat(saved.getAccountStatus()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(passwordEncoder.matches("StrongPass@123", saved.getPasswordHash())).isTrue();
    }

    @Test
    void rejectsWeakBootstrapPassword() {
        when(userRepository.existsByRole(Role.SUPER_ADMIN)).thenReturn(false);

        SuperAdminInitializer initializer = new SuperAdminInitializer(
                userRepository, passwordEncoder, auditService, transactionTemplate,
                "owner@looptask.in", "weak"
        );

        assertThatThrownBy(() -> initializer.run(null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("strong password");
    }
}
