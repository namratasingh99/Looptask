package com.looptask.student;

import com.looptask.college.College;
import com.looptask.college.CollegeRepository;
import com.looptask.college.CollegeStatus;
import com.looptask.common.PageResponse;
import com.looptask.review.ReviewRepository;
import com.looptask.skill.Skill;
import com.looptask.skill.SkillProficiency;
import com.looptask.skill.SkillService;
import com.looptask.skill.StudentSkill;
import com.looptask.skill.dto.StudentSkillResponse;
import com.looptask.student.dto.PublicStudentProfileResponse;
import com.looptask.user.AccountStatus;
import com.looptask.user.Role;
import com.looptask.user.User;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Provides search and filtering across publicly visible student freelancer profiles.
 */
@Service
public class StudentBrowseService {

    private final StudentProfileRepository studentProfileRepository;
    private final CollegeRepository collegeRepository;
    private final SkillService skillService;
    private final ReviewRepository reviewRepository;

    public StudentBrowseService(
            StudentProfileRepository studentProfileRepository,
            CollegeRepository collegeRepository,
            SkillService skillService,
            ReviewRepository reviewRepository
    ) {
        this.studentProfileRepository = studentProfileRepository;
        this.collegeRepository = collegeRepository;
        this.skillService = skillService;
        this.reviewRepository = reviewRepository;
    }

    @Transactional(readOnly = true)
    public PageResponse<PublicStudentProfileResponse> browsePublicStudents(
            String query,
            Long skillId,
            SkillProficiency proficiency,
            Long collegeId,
            Boolean verifiedOnly,
            String sortKey,
            int page,
            int size
    ) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 50);
        Pageable pageable = PageRequest.of(safePage, safeSize, resolveSort(sortKey));

        Specification<StudentProfile> spec = (root, criteriaQuery, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            Join<StudentProfile, User> userJoin = root.join("user", JoinType.INNER);

            predicates.add(cb.isTrue(root.get("isPublic")));
            predicates.add(cb.equal(userJoin.get("role"), Role.STUDENT));
            predicates.add(cb.equal(userJoin.get("accountStatus"), AccountStatus.ACTIVE));

            if (Boolean.TRUE.equals(verifiedOnly)) {
                predicates.add(cb.equal(root.get("collegeVerificationStatus"), CollegeVerificationStatus.VERIFIED));
                predicates.add(cb.isNotNull(userJoin.get("collegeId")));

                Subquery<Long> activeCollegeSubquery = criteriaQuery.subquery(Long.class);
                Root<College> cRoot = activeCollegeSubquery.from(College.class);
                activeCollegeSubquery.select(cRoot.get("id"));
                activeCollegeSubquery.where(
                        cb.equal(cRoot.get("id"), userJoin.get("collegeId")),
                        cb.equal(cRoot.get("status"), CollegeStatus.ACTIVE)
                );
                predicates.add(cb.exists(activeCollegeSubquery));
            }
            if (collegeId != null) {
                predicates.add(cb.equal(userJoin.get("collegeId"), collegeId));
            }
            if (skillId != null || proficiency != null) {
                Subquery<Long> skillSubquery = criteriaQuery.subquery(Long.class);
                Root<StudentSkill> ssRoot = skillSubquery.from(StudentSkill.class);
                skillSubquery.select(ssRoot.get("studentUserId"));
                List<Predicate> skillPredicates = new ArrayList<>();
                skillPredicates.add(cb.equal(ssRoot.get("studentUserId"), root.get("userId")));
                if (skillId != null) {
                    skillPredicates.add(cb.equal(ssRoot.get("skill").get("id"), skillId));
                }
                if (proficiency != null) {
                    skillPredicates.add(cb.equal(ssRoot.get("proficiency"), proficiency));
                }
                skillSubquery.where(skillPredicates.toArray(Predicate[]::new));
                predicates.add(cb.exists(skillSubquery));
            }
            if (StringUtils.hasText(query)) {
                String pattern = "%" + query.trim().toLowerCase(Locale.ROOT) + "%";

                Subquery<Long> qSkillSubquery = criteriaQuery.subquery(Long.class);
                Root<StudentSkill> ssRoot = qSkillSubquery.from(StudentSkill.class);
                Join<StudentSkill, Skill> skillJoin = ssRoot.join("skill", JoinType.INNER);
                qSkillSubquery.select(ssRoot.get("studentUserId"));
                qSkillSubquery.where(
                        cb.equal(ssRoot.get("studentUserId"), root.get("userId")),
                        cb.like(cb.lower(skillJoin.get("name")), pattern)
                );

                Subquery<Long> qCollegeSubquery = criteriaQuery.subquery(Long.class);
                Root<College> qcRoot = qCollegeSubquery.from(College.class);
                qCollegeSubquery.select(qcRoot.get("id"));
                qCollegeSubquery.where(
                        cb.equal(qcRoot.get("id"), userJoin.get("collegeId")),
                        cb.like(cb.lower(qcRoot.get("name")), pattern)
                );

                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("fullName")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("bio"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("course"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("branch"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("requestedCollegeName"), "")), pattern),
                        cb.exists(qCollegeSubquery),
                        cb.exists(qSkillSubquery)
                ));
            }

            return cb.and(predicates.toArray(Predicate[]::new));
        };

        Page<StudentProfile> resultPage = studentProfileRepository.findAll(spec, pageable);
        List<Long> userIds = resultPage.getContent().stream().map(StudentProfile::getUserId).toList();
        Map<Long, List<StudentSkillResponse>> skillsByUser = skillService.getStudentSkillsGroupedByUser(userIds);
        Map<Long, double[]> ratingStats = new java.util.HashMap<>();
        if (!userIds.isEmpty()) {
            for (Object[] row : reviewRepository.findRatingStatsByUserIds(userIds)) {
                Long uId = (Long) row[0];
                double avg = row[1] != null ? Math.round(((Number) row[1]).doubleValue() * 100.0) / 100.0 : 0.0;
                double cnt = row[2] != null ? ((Number) row[2]).doubleValue() : 0.0;
                ratingStats.put(uId, new double[]{avg, cnt});
            }
        }

        Set<Long> collegeIds = resultPage.getContent().stream()
                .map(p -> p.getUser().getCollegeId())
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, String> collegeNames = collegeIds.isEmpty()
                ? Map.of()
                : collegeRepository.findAllById(collegeIds).stream()
                        .collect(Collectors.toMap(College::getId, College::getName));

        Page<PublicStudentProfileResponse> dtoPage = resultPage.map(profile -> {
            Long cId = profile.getUser().getCollegeId();
            String collegeName = cId != null
                    ? collegeNames.getOrDefault(cId, profile.getRequestedCollegeName())
                    : profile.getRequestedCollegeName();
            double[] stats = ratingStats.getOrDefault(profile.getUserId(), new double[]{0.0, 0.0});
            return PublicStudentProfileResponse.from(
                    profile,
                    collegeName,
                    skillsByUser.getOrDefault(profile.getUserId(), List.of()),
                    stats[0],
                    (long) stats[1]
            );
        });
        return PageResponse.from(dtoPage);
    }

    private Sort resolveSort(String sortKey) {
        if ("name".equalsIgnoreCase(sortKey)) {
            return Sort.by(Sort.Direction.ASC, "fullName");
        }
        if ("recent".equalsIgnoreCase(sortKey)) {
            return Sort.by(Sort.Direction.DESC, "updatedAt");
        }
        return Sort.by(Sort.Direction.DESC, "completionPercentage")
                .and(Sort.by(Sort.Direction.DESC, "updatedAt"));
    }
}
