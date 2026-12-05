package com.looptask.audit;

import com.looptask.common.PageResponse;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

/**
 * Writes immutable audit entries and serves read-only audit queries for Super Admins.
 */
@Service
public class AuditService {

    private final AuditLogRepository auditLogRepository;

    public AuditService(AuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    /**
     * Persists an audit record in its own transaction so security events (such as denied
     * cross-college access) are still recorded even if the caller's transaction rolls back.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(
            Long actorId,
            String actorRole,
            AuditAction action,
            String targetType,
            Long targetId,
            Long collegeId,
            String ipAddress,
            Map<String, Object> details
    ) {
        auditLogRepository.save(new AuditLog(
                actorId, actorRole, action, targetType, targetId, collegeId, ipAddress, details
        ));
    }

    @Transactional(readOnly = true)
    public PageResponse<AuditLogResponse> listRecent(Pageable pageable) {
        return PageResponse.from(
                auditLogRepository.findAllByOrderByCreatedAtDesc(pageable).map(AuditLogResponse::from)
        );
    }

    public record AuditLogResponse(
            Long id,
            Long actorId,
            String actorRole,
            AuditAction action,
            String targetType,
            Long targetId,
            Long collegeId,
            String ipAddress,
            Map<String, Object> details,
            java.time.Instant createdAt
    ) {
        public static AuditLogResponse from(AuditLog log) {
            return new AuditLogResponse(
                    log.getId(),
                    log.getActorId(),
                    log.getActorRole(),
                    log.getAction(),
                    log.getTargetType(),
                    log.getTargetId(),
                    log.getCollegeId(),
                    log.getIpAddress(),
                    log.getDetails(),
                    log.getCreatedAt()
            );
        }
    }
}

