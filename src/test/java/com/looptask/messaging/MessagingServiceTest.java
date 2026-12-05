package com.looptask.messaging;

import com.looptask.college.CollegeRepository;
import com.looptask.common.exception.BusinessException;
import com.looptask.messaging.dto.ConversationResponse;
import com.looptask.messaging.dto.MessageResponse;
import com.looptask.messaging.dto.SendMessageRequest;
import com.looptask.messaging.dto.StartConversationRequest;
import com.looptask.notification.NotificationService;
import com.looptask.project.ProjectRepository;
import com.looptask.student.CollegeVerificationGuard;
import com.looptask.student.StudentProfile;
import com.looptask.student.StudentProfileRepository;
import com.looptask.task.TaskRepository;
import com.looptask.user.AccountStatus;
import com.looptask.user.Role;
import com.looptask.user.User;
import com.looptask.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MessagingServiceTest {

    @Mock
    private ConversationRepository conversationRepository;

    @Mock
    private MessageRepository messageRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private StudentProfileRepository studentProfileRepository;

    @Mock
    private CollegeRepository collegeRepository;

    @Mock
    private TaskRepository taskRepository;

    @Mock
    private ProjectRepository projectRepository;

    @Mock
    private NotificationService notificationService;

    private MessagingService messagingService;

    @BeforeEach
    void setUp() {
        messagingService = new MessagingService(
                conversationRepository,
                messageRepository,
                userRepository,
                studentProfileRepository,
                collegeRepository,
                taskRepository,
                projectRepository,
                new CollegeVerificationGuard(studentProfileRepository),
                notificationService
        );
    }

    private StudentProfile verified(Long userId, String name) {
        User u = new User("u" + userId + "@glbitm.ac.in", "hash", Role.STUDENT, 1L);
        ReflectionTestUtils.setField(u, "id", userId);
        ReflectionTestUtils.setField(u, "accountStatus", AccountStatus.ACTIVE);
        ReflectionTestUtils.setField(u, "emailVerified", true);
        StudentProfile p = new StudentProfile(u, name, "GLBITM");
        ReflectionTestUtils.setField(p, "userId", userId);
        p.markAutoVerifiedByOtp(Instant.now());
        return p;
    }

    @Test
    void nonParticipantBlockedFromReadingOrSendingConversationMessages() {
        Conversation conv = new Conversation(10L, 20L, null, null, "DIRECT");
        ReflectionTestUtils.setField(conv, "id", 1L);
        StudentProfile outsider = verified(99L, "Outsider");

        when(conversationRepository.findById(1L)).thenReturn(Optional.of(conv));
        when(studentProfileRepository.findWithUserByUserId(99L)).thenReturn(Optional.of(outsider));

        BusinessException readEx = assertThrows(BusinessException.class,
                () -> messagingService.getConversationMessages(1L, 99L, 0, 20));
        assertEquals(HttpStatus.FORBIDDEN, readEx.getStatus());

        BusinessException sendEx = assertThrows(BusinessException.class,
                () -> messagingService.sendMessage(1L, 99L, new SendMessageRequest("Hello!")));
        assertEquals(HttpStatus.FORBIDDEN, sendEx.getStatus());
    }

    @Test
    void participantCanSendMessage() {
        Conversation conv = new Conversation(10L, 20L, null, null, "DIRECT");
        ReflectionTestUtils.setField(conv, "id", 1L);
        StudentProfile sender = verified(10L, "Sender");

        when(studentProfileRepository.findWithUserByUserId(10L)).thenReturn(Optional.of(sender));
        when(conversationRepository.findById(1L)).thenReturn(Optional.of(conv));
        when(messageRepository.save(any(Message.class))).thenAnswer(inv -> {
            Message m = inv.getArgument(0);
            ReflectionTestUtils.setField(m, "id", 77L);
            return m;
        });

        MessageResponse sent = messagingService.sendMessage(1L, 10L, new SendMessageRequest("Checking project update"));
        assertEquals(77L, sent.id());
        assertEquals("Checking project update", sent.content());
    }

    @Test
    void crossCollegeStudentsReuseExistingDirectConversationAndBlockSelfOrPrivate() {
        StudentProfile actor = verified(10L, "Aarav");
        StudentProfile other = verified(20L, "Priya");
        ReflectionTestUtils.setField(other.getUser(), "collegeId", 2L);

        Conversation existing = new Conversation(10L, 20L, null, null, "DIRECT");
        ReflectionTestUtils.setField(existing, "id", 55L);

        when(studentProfileRepository.findWithUserByUserId(10L)).thenReturn(Optional.of(actor));
        when(userRepository.findById(20L)).thenReturn(Optional.of(other.getUser()));
        when(studentProfileRepository.findById(20L)).thenReturn(Optional.of(other));
        when(conversationRepository.findByParticipantLowUserIdAndParticipantHighUserIdAndContextKey(10L, 20L, "DIRECT"))
                .thenReturn(Optional.of(existing));
        when(studentProfileRepository.findAllById(any())).thenReturn(java.util.List.of(other));

        ConversationResponse res = messagingService.startOrGetConversation(
                10L, new StartConversationRequest(20L, null, null, null)
        );
        assertEquals(55L, res.id());
        assertEquals(20L, res.otherParticipantUserId());
        verify(conversationRepository, never()).save(any(Conversation.class));

        BusinessException selfEx = assertThrows(BusinessException.class,
                () -> messagingService.startOrGetConversation(10L, new StartConversationRequest(10L, null, null, null)));
        assertEquals(HttpStatus.BAD_REQUEST, selfEx.getStatus());

        ReflectionTestUtils.setField(other, "isPublic", false);
        BusinessException privEx = assertThrows(BusinessException.class,
                () -> messagingService.startOrGetConversation(10L, new StartConversationRequest(20L, null, null, null)));
        assertEquals(HttpStatus.FORBIDDEN, privEx.getStatus());
    }
}
