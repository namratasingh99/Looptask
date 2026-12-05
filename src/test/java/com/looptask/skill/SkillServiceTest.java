package com.looptask.skill;

import com.looptask.common.exception.BusinessException;
import com.looptask.skill.dto.AddStudentSkillRequest;
import com.looptask.skill.dto.StudentSkillResponse;
import com.looptask.skill.dto.UpdateStudentSkillRequest;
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

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SkillServiceTest {

    @Mock
    private SkillRepository skillRepository;

    @Mock
    private StudentSkillRepository studentSkillRepository;

    @Mock
    private UserRepository userRepository;

    private SkillService skillService;

    @BeforeEach
    void setUp() {
        skillService = new SkillService(skillRepository, studentSkillRepository, userRepository);
    }

    @Test
    void addStudentSkillCreatesCustomSkillWhenNotInCatalog() {
        User student = new User("student@glbitm.ac.in", "hash", Role.STUDENT, 1L);
        ReflectionTestUtils.setField(student, "id", 10L);
        Skill customSkill = new Skill("Spring Security", "spring-security", "Backend");
        ReflectionTestUtils.setField(customSkill, "id", 42L);

        when(userRepository.findById(10L)).thenReturn(Optional.of(student));
        when(skillRepository.findByNameIgnoreCase("Spring Security")).thenReturn(Optional.empty());
        when(skillRepository.findBySlugIgnoreCase("spring-security")).thenReturn(Optional.empty());
        when(skillRepository.save(any(Skill.class))).thenReturn(customSkill);
        when(studentSkillRepository.existsByStudentUserIdAndSkillId(10L, 42L)).thenReturn(false);
        when(studentSkillRepository.save(any(StudentSkill.class))).thenAnswer(inv -> {
            StudentSkill ss = inv.getArgument(0);
            ReflectionTestUtils.setField(ss, "id", 100L);
            return ss;
        });

        StudentSkillResponse response = skillService.addStudentSkill(
                10L,
                new AddStudentSkillRequest(null, "Spring Security", "Backend", SkillProficiency.ADVANCED, 2)
        );

        assertEquals(42L, response.skillId());
        assertEquals("Spring Security", response.name());
        assertEquals(SkillProficiency.ADVANCED, response.proficiency());
    }

    @Test
    void addStudentSkillRejectsDuplicateSkillWithConflict() {
        User student = new User("student@glbitm.ac.in", "hash", Role.STUDENT, 1L);
        ReflectionTestUtils.setField(student, "id", 10L);
        Skill java = new Skill("Java", "java", "Backend Development");
        ReflectionTestUtils.setField(java, "id", 1L);

        when(userRepository.findById(10L)).thenReturn(Optional.of(student));
        when(skillRepository.findById(1L)).thenReturn(Optional.of(java));
        when(studentSkillRepository.existsByStudentUserIdAndSkillId(10L, 1L)).thenReturn(true);

        BusinessException ex = assertThrows(BusinessException.class, () ->
                skillService.addStudentSkill(
                        10L,
                        new AddStudentSkillRequest(1L, null, null, SkillProficiency.EXPERT, 3)
                )
        );
        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
    }

    @Test
    void updateAndRemoveSkillMutatesOnlyOwnedSkill() {
        Skill java = new Skill("Java", "java", "Backend Development");
        ReflectionTestUtils.setField(java, "id", 1L);
        StudentSkill owned = new StudentSkill(10L, java, SkillProficiency.INTERMEDIATE, 1);
        ReflectionTestUtils.setField(owned, "id", 55L);

        when(studentSkillRepository.findByStudentUserIdAndSkillId(10L, 1L)).thenReturn(Optional.of(owned));
        when(studentSkillRepository.save(any(StudentSkill.class))).thenAnswer(inv -> inv.getArgument(0));

        StudentSkillResponse updated = skillService.updateStudentSkill(
                10L, 1L, new UpdateStudentSkillRequest(SkillProficiency.EXPERT, 3)
        );
        assertEquals(SkillProficiency.EXPERT, updated.proficiency());
        assertEquals(3, updated.yearsExperience());

        skillService.removeStudentSkill(10L, 1L);
        verify(studentSkillRepository).delete(owned);
    }
}
