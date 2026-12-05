package com.looptask.skill;

import com.looptask.common.exception.BusinessException;
import com.looptask.common.exception.ResourceNotFoundException;
import com.looptask.skill.dto.AddStudentSkillRequest;
import com.looptask.skill.dto.SkillCatalogResponse;
import com.looptask.skill.dto.StudentSkillResponse;
import com.looptask.skill.dto.UpdateStudentSkillRequest;
import com.looptask.user.Role;
import com.looptask.user.User;
import com.looptask.user.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Manages the shared skill catalog and student-owned skill proficiencies.
 */
@Service
public class SkillService {

    private final SkillRepository skillRepository;
    private final StudentSkillRepository studentSkillRepository;
    private final UserRepository userRepository;

    public SkillService(
            SkillRepository skillRepository,
            StudentSkillRepository studentSkillRepository,
            UserRepository userRepository
    ) {
        this.skillRepository = skillRepository;
        this.studentSkillRepository = studentSkillRepository;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public List<SkillCatalogResponse> listCatalog(String query) {
        String normalized = StringUtils.hasText(query) ? query.trim() : null;
        List<Skill> skills = normalized == null
                ? skillRepository.findAllByOrderByNameAsc()
                : skillRepository.searchCatalog(normalized);
        return skills.stream().map(SkillCatalogResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public List<StudentSkillResponse> getStudentSkills(Long studentUserId) {
        return studentSkillRepository.findByStudentUserIdOrderBySkillNameAsc(studentUserId)
                .stream()
                .map(StudentSkillResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public Map<Long, List<StudentSkillResponse>> getStudentSkillsGroupedByUser(Collection<Long> studentUserIds) {
        if (studentUserIds == null || studentUserIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return studentSkillRepository.findByStudentUserIdInOrderBySkillNameAsc(studentUserIds)
                .stream()
                .collect(Collectors.groupingBy(
                        StudentSkill::getStudentUserId,
                        LinkedHashMap::new,
                        Collectors.mapping(StudentSkillResponse::from, Collectors.toList())
                ));
    }

    @Transactional
    public StudentSkillResponse addStudentSkill(Long studentUserId, AddStudentSkillRequest request) {
        User user = userRepository.findById(studentUserId)
                .orElseThrow(() -> new ResourceNotFoundException("User account not found."));
        if (user.getRole() != Role.STUDENT) {
            throw new BusinessException("Only student accounts can manage student skills.", HttpStatus.FORBIDDEN);
        }

        Skill skill = resolveOrCreateSkill(request);
        if (studentSkillRepository.existsByStudentUserIdAndSkillId(studentUserId, skill.getId())) {
            throw new BusinessException("This skill is already added to your profile.", HttpStatus.CONFLICT);
        }

        StudentSkill saved = studentSkillRepository.save(new StudentSkill(
                studentUserId,
                skill,
                request.proficiency(),
                request.yearsExperience()
        ));
        return StudentSkillResponse.from(saved);
    }

    @Transactional
    public StudentSkillResponse updateStudentSkill(
            Long studentUserId,
            Long skillId,
            UpdateStudentSkillRequest request
    ) {
        StudentSkill studentSkill = studentSkillRepository.findByStudentUserIdAndSkillId(studentUserId, skillId)
                .orElseThrow(() -> new ResourceNotFoundException("Skill not found on your profile."));
        studentSkill.update(request.proficiency(), request.yearsExperience());
        return StudentSkillResponse.from(studentSkillRepository.save(studentSkill));
    }

    @Transactional
    public void removeStudentSkill(Long studentUserId, Long skillId) {
        StudentSkill studentSkill = studentSkillRepository.findByStudentUserIdAndSkillId(studentUserId, skillId)
                .orElseThrow(() -> new ResourceNotFoundException("Skill not found on your profile."));
        studentSkillRepository.delete(studentSkill);
    }

    private Skill resolveOrCreateSkill(AddStudentSkillRequest request) {
        if (request.skillId() != null) {
            return skillRepository.findById(request.skillId())
                    .orElseThrow(() -> new ResourceNotFoundException("Selected skill was not found."));
        }
        if (!StringUtils.hasText(request.customSkillName())) {
            throw new BusinessException("Either skillId or customSkillName must be provided.", HttpStatus.BAD_REQUEST);
        }

        String normalizedName = request.customSkillName().trim().replaceAll("\\s+", " ");
        String slug = toSlug(normalizedName);
        if (slug.isEmpty()) {
            throw new BusinessException("Custom skill name must include alphanumeric characters.", HttpStatus.BAD_REQUEST);
        }

        return skillRepository.findByNameIgnoreCase(normalizedName)
                .or(() -> skillRepository.findBySlugIgnoreCase(slug))
                .orElseGet(() -> {
                    String category = StringUtils.hasText(request.category())
                            ? request.category().trim()
                            : "Custom";
                    return skillRepository.save(new Skill(normalizedName, slug, category));
                });
    }

    private String toSlug(String value) {
        String slug = value.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-+|-+$", "");
        return slug.length() > 90 ? slug.substring(0, 90) : slug;
    }
}
