package com.looptask;

import com.looptask.account.AdminDeletionRequestRepository;
import com.looptask.application.ApplicationRepository;
import com.looptask.audit.AuditLogRepository;
import com.looptask.auth.VerificationTokenRepository;
import com.looptask.college.CollegeEmailOtpRepository;
import com.looptask.college.CollegeRepository;
import com.looptask.college.CollegeVerificationHistoryRepository;
import com.looptask.messaging.ConversationRepository;
import com.looptask.messaging.MessageRepository;
import com.looptask.notification.NotificationRepository;
import com.looptask.payment.PaymentHistoryRepository;
import com.looptask.payment.PaymentMilestoneRepository;
import com.looptask.payment.PaymentRecordRepository;
import com.looptask.project.ProjectProgressHistoryRepository;
import com.looptask.project.ProjectRepository;
import com.looptask.review.ReviewRepository;
import com.looptask.skill.SkillRepository;
import com.looptask.skill.StudentSkillRepository;
import com.looptask.student.StudentProfileRepository;
import com.looptask.submission.SubmissionFileRepository;
import com.looptask.submission.SubmissionRepository;
import com.looptask.task.TaskRepository;
import com.looptask.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Verifies that the Spring Boot application context and SecurityConfig initialize cleanly.
 */
@SpringBootTest
@ActiveProfiles("test")
class LoopTaskApplicationTests {

    @MockitoBean
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private TransactionTemplate transactionTemplate;

    @MockitoBean
    private UserRepository userRepository;

    @MockitoBean
    private AdminDeletionRequestRepository adminDeletionRequestRepository;

    @MockitoBean
    private StudentProfileRepository studentProfileRepository;

    @MockitoBean
    private VerificationTokenRepository verificationTokenRepository;

    @MockitoBean
    private CollegeRepository collegeRepository;

    @MockitoBean
    private CollegeEmailOtpRepository collegeEmailOtpRepository;

    @MockitoBean
    private CollegeVerificationHistoryRepository collegeVerificationHistoryRepository;

    @MockitoBean
    private AuditLogRepository auditLogRepository;

    @MockitoBean
    private SkillRepository skillRepository;

    @MockitoBean
    private StudentSkillRepository studentSkillRepository;

    @MockitoBean
    private TaskRepository taskRepository;

    @MockitoBean
    private ApplicationRepository applicationRepository;

    @MockitoBean
    private ProjectRepository projectRepository;

    @MockitoBean
    private ProjectProgressHistoryRepository projectProgressHistoryRepository;

    @MockitoBean
    private SubmissionRepository submissionRepository;

    @MockitoBean
    private SubmissionFileRepository submissionFileRepository;

    @MockitoBean
    private NotificationRepository notificationRepository;

    @MockitoBean
    private ConversationRepository conversationRepository;

    @MockitoBean
    private MessageRepository messageRepository;

    @MockitoBean
    private ReviewRepository reviewRepository;

    @MockitoBean
    private PaymentRecordRepository paymentRecordRepository;

    @MockitoBean
    private PaymentMilestoneRepository paymentMilestoneRepository;

    @MockitoBean
    private PaymentHistoryRepository paymentHistoryRepository;

    @Test
    void contextLoads() {
    }
}
