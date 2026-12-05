package com.looptask.messaging;

import com.looptask.college.College;
import com.looptask.college.CollegeRepository;
import com.looptask.common.PageResponse;
import com.looptask.common.exception.BusinessException;
import com.looptask.common.exception.ResourceNotFoundException;
import com.looptask.messaging.dto.ConversationResponse;
import com.looptask.messaging.dto.MessageResponse;
import com.looptask.messaging.dto.SendMessageRequest;
import com.looptask.messaging.dto.StartConversationRequest;
import com.looptask.notification.NotificationService;
import com.looptask.notification.NotificationType;
import com.looptask.project.Project;
import com.looptask.project.ProjectRepository;
import com.looptask.student.CollegeVerificationGuard;
import com.looptask.student.StudentProfile;
import com.looptask.student.StudentProfileRepository;
import com.looptask.task.Task;
import com.looptask.task.TaskRepository;
import com.looptask.task.TaskVisibility;
import com.looptask.user.AccountStatus;
import com.looptask.user.Role;
import com.looptask.user.User;
import com.looptask.user.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Manages private two-student conversations and participant-restricted chat messages.
 */
@Service
public class MessagingService {

    private final ConversationRepository conversationRepository;
    private final MessageRepository messageRepository;
    private final UserRepository userRepository;
    private final StudentProfileRepository studentProfileRepository;
    private final CollegeRepository collegeRepository;
    private final TaskRepository taskRepository;
    private final ProjectRepository projectRepository;
    private final CollegeVerificationGuard collegeVerificationGuard;
    private final NotificationService notificationService;

    public MessagingService(
            ConversationRepository conversationRepository,
            MessageRepository messageRepository,
            UserRepository userRepository,
            StudentProfileRepository studentProfileRepository,
            CollegeRepository collegeRepository,
            TaskRepository taskRepository,
            ProjectRepository projectRepository,
            CollegeVerificationGuard collegeVerificationGuard,
            NotificationService notificationService
    ) {
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.userRepository = userRepository;
        this.studentProfileRepository = studentProfileRepository;
        this.collegeRepository = collegeRepository;
        this.taskRepository = taskRepository;
        this.projectRepository = projectRepository;
        this.collegeVerificationGuard = collegeVerificationGuard;
        this.notificationService = notificationService;
    }

    @Transactional
    public ConversationResponse startOrGetConversation(Long actorUserId, StartConversationRequest request) {
        StudentProfile actorProfile = collegeVerificationGuard.requireVerifiedStudent(actorUserId);
        Long recipientUserId = request.recipientUserId();
        if (Objects.equals(actorUserId, recipientUserId)) {
            throw new BusinessException("You cannot start a conversation with yourself.", HttpStatus.BAD_REQUEST);
        }

        User recipient = userRepository.findById(recipientUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Recipient student not found."));
        if (recipient.getRole() != Role.STUDENT || recipient.getAccountStatus() != AccountStatus.ACTIVE) {
            throw new BusinessException("Conversations can only be opened with active students.",
                    HttpStatus.BAD_REQUEST);
        }

        Long taskId = request.taskId();
        Long projectId = request.projectId();

        if (projectId != null) {
            Project project = projectRepository.findById(projectId)
                    .orElseThrow(() -> new ResourceNotFoundException("Project not found."));
            if (!project.isParticipant(actorUserId) || !project.isParticipant(recipientUserId)) {
                throw new BusinessException("Both participants must belong to the referenced project.",
                        HttpStatus.FORBIDDEN);
            }
            if (taskId == null) {
                taskId = project.getTaskId();
            }
        } else if (taskId != null) {
            Task task = taskRepository.findById(taskId)
                    .orElseThrow(() -> new ResourceNotFoundException("Task not found."));
            if (task.getVisibility() == TaskVisibility.MY_COLLEGE
                    && (!Objects.equals(task.getCollegeId(), actorProfile.getUser().getCollegeId())
                        || !Objects.equals(task.getCollegeId(), recipient.getCollegeId()))) {
                throw new BusinessException("College-only tasks cannot be discussed outside that college.",
                        HttpStatus.FORBIDDEN);
            }
        }

        final Long resolvedTaskId = taskId;
        final Long resolvedProjectId = projectId;
        if (resolvedProjectId == null && resolvedTaskId == null) {
            StudentProfile recipientProfile = studentProfileRepository.findById(recipientUserId)
                    .orElseThrow(() -> new ResourceNotFoundException("Recipient student profile not found."));
            if (!recipientProfile.isPublic()) {
                throw new BusinessException("This student profile is private and not accepting direct messages.",
                        HttpStatus.FORBIDDEN);
            }
        }
        long low = Math.min(actorUserId, recipientUserId);
        long high = Math.max(actorUserId, recipientUserId);
        String contextKey = resolvedProjectId != null
                ? "PROJECT_" + resolvedProjectId
                : (resolvedTaskId != null ? "TASK_" + resolvedTaskId : "DIRECT");

        Conversation conversation = conversationRepository
                .findByParticipantLowUserIdAndParticipantHighUserIdAndContextKey(low, high, contextKey)
                .orElseGet(() -> conversationRepository.save(
                        new Conversation(low, high, resolvedTaskId, resolvedProjectId, contextKey)
                ));

        if (StringUtils.hasText(request.initialMessage())) {
            persistMessageAndNotify(conversation, actorUserId, actorProfile.getFullName(), request.initialMessage().trim());
        }

        return toConversationResponses(List.of(conversation), actorUserId).getFirst();
    }

    @Transactional(readOnly = true)
    public List<ConversationResponse> listMyConversations(Long actorUserId) {
        List<Conversation> conversations = conversationRepository.findByParticipant(actorUserId);
        return toConversationResponses(conversations, actorUserId);
    }

    @Transactional
    public PageResponse<MessageResponse> getConversationMessages(
            Long conversationId,
            Long actorUserId,
            int page,
            int size
    ) {
        Conversation conversation = conversationRepository.findById(conversationId)
                .orElseThrow(() -> new ResourceNotFoundException("Conversation not found."));
        assertParticipant(conversation, actorUserId);

        messageRepository.markIncomingRead(conversationId, actorUserId, Instant.now());

        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100));
        Page<Message> msgPage = messageRepository.findByConversationIdOrderByCreatedAtDesc(conversationId, pageable);

        Set<Long> senderIds = msgPage.getContent().stream().map(Message::getSenderUserId).collect(Collectors.toSet());
        Map<Long, String> names = new HashMap<>();
        if (!senderIds.isEmpty()) {
            studentProfileRepository.findAllById(senderIds).forEach(p -> names.put(p.getUserId(), p.getFullName()));
        }

        return PageResponse.from(msgPage.map(m ->
                MessageResponse.from(m, names.getOrDefault(m.getSenderUserId(), "Student"), actorUserId)
        ));
    }

    @Transactional
    public MessageResponse sendMessage(Long conversationId, Long actorUserId, SendMessageRequest request) {
        StudentProfile sender = collegeVerificationGuard.requireVerifiedStudent(actorUserId);
        Conversation conversation = conversationRepository.findById(conversationId)
                .orElseThrow(() -> new ResourceNotFoundException("Conversation not found."));
        assertParticipant(conversation, actorUserId);

        Message saved = persistMessageAndNotify(
                conversation, actorUserId, sender.getFullName(), request.content().trim()
        );
        return MessageResponse.from(saved, sender.getFullName(), actorUserId);
    }

    @Transactional(readOnly = true)
    public long getUnreadMessagesCount(Long actorUserId) {
        return messageRepository.countTotalUnreadForUser(actorUserId);
    }

    private Message persistMessageAndNotify(
            Conversation conversation,
            Long senderUserId,
            String senderName,
            String content
    ) {
        Message saved = messageRepository.save(new Message(conversation.getId(), senderUserId, content));
        conversation.recordMessage(content, saved.getCreatedAt() != null ? saved.getCreatedAt() : Instant.now());
        conversationRepository.save(conversation);

        Long recipientId = conversation.getOtherParticipantId(senderUserId);
        notificationService.notify(
                recipientId,
                NotificationType.MESSAGE_RECEIVED,
                "New message from " + senderName,
                content.length() > 120 ? content.substring(0, 117) + "..." : content,
                "/pages/messages.html?conversationId=" + conversation.getId()
        );
        return saved;
    }

    private List<ConversationResponse> toConversationResponses(List<Conversation> conversations, Long viewerUserId) {
        if (conversations.isEmpty()) {
            return List.of();
        }
        Set<Long> otherIds = new HashSet<>();
        Set<Long> taskIds = new HashSet<>();
        Set<Long> projectIds = new HashSet<>();
        List<Long> conversationIds = conversations.stream().map(Conversation::getId).toList();

        for (Conversation c : conversations) {
            otherIds.add(c.getOtherParticipantId(viewerUserId));
            if (c.getTaskId() != null) taskIds.add(c.getTaskId());
            if (c.getProjectId() != null) projectIds.add(c.getProjectId());
        }

        Map<Long, StudentProfile> profiles = new HashMap<>();
        studentProfileRepository.findAllById(otherIds).forEach(p -> profiles.put(p.getUserId(), p));

        Set<Long> collegeIds = profiles.values().stream()
                .map(p -> p.getUser() != null ? p.getUser().getCollegeId() : null)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, String> colleges = collegeIds.isEmpty()
                ? Map.of()
                : collegeRepository.findAllById(collegeIds).stream()
                        .collect(Collectors.toMap(College::getId, College::getName));

        Map<Long, String> taskTitles = taskIds.isEmpty()
                ? Map.of()
                : taskRepository.findAllById(taskIds).stream()
                        .collect(Collectors.toMap(Task::getId, Task::getTitle));
        Map<Long, String> projectTitles = projectIds.isEmpty()
                ? Map.of()
                : projectRepository.findAllById(projectIds).stream()
                        .collect(Collectors.toMap(Project::getId, Project::getTitle));

        Map<Long, Long> unreadCounts = new HashMap<>();
        for (Object[] row : messageRepository.countUnreadPerConversation(conversationIds, viewerUserId)) {
            unreadCounts.put((Long) row[0], (Long) row[1]);
        }

        return conversations.stream().map(c -> {
            Long otherId = c.getOtherParticipantId(viewerUserId);
            StudentProfile other = profiles.get(otherId);
            String otherName = other != null ? other.getFullName() : "Student";
            String collegeName = "College";
            if (other != null) {
                Long cId = other.getUser() != null ? other.getUser().getCollegeId() : null;
                collegeName = cId != null ? colleges.getOrDefault(cId, other.getRequestedCollegeName()) : other.getRequestedCollegeName();
            }
            return new ConversationResponse(
                    c.getId(),
                    otherId,
                    otherName,
                    collegeName,
                    c.getTaskId(),
                    c.getTaskId() != null ? taskTitles.get(c.getTaskId()) : null,
                    c.getProjectId(),
                    c.getProjectId() != null ? projectTitles.get(c.getProjectId()) : null,
                    c.getLastMessagePreview(),
                    c.getLastMessageAt(),
                    unreadCounts.getOrDefault(c.getId(), 0L),
                    c.getCreatedAt()
            );
        }).toList();
    }

    private void assertParticipant(Conversation conversation, Long actorUserId) {
        if (!conversation.isParticipant(actorUserId)) {
            throw new BusinessException("You are not a participant in this conversation.", HttpStatus.FORBIDDEN);
        }
    }
}
