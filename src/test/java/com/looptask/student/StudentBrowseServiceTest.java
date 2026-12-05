package com.looptask.student;

import com.looptask.college.College;
import com.looptask.college.CollegeRepository;
import com.looptask.college.CollegeStatus;
import com.looptask.common.PageResponse;
import com.looptask.review.ReviewRepository;
import com.looptask.skill.SkillProficiency;
import com.looptask.skill.SkillService;
import com.looptask.skill.dto.StudentSkillResponse;
import com.looptask.student.dto.PublicStudentProfileResponse;
import com.looptask.user.Role;
import com.looptask.user.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StudentBrowseServiceTest {

    @Mock
    private StudentProfileRepository studentProfileRepository;

    @Mock
    private CollegeRepository collegeRepository;

    @Mock
    private SkillService skillService;

    @Mock
    private ReviewRepository reviewRepository;

    private StudentBrowseService studentBrowseService;

    @BeforeEach
    void setUp() {
        studentBrowseService = new StudentBrowseService(
                studentProfileRepository,
                collegeRepository,
                skillService,
                reviewRepository
        );
    }

    @Test
    @SuppressWarnings("unchecked")
    void browsePublicStudentsHydratesCollegesAndSkillsInBatch() {
        User user = new User("ananya@glbitm.ac.in", "hash", Role.STUDENT, 1L);
        ReflectionTestUtils.setField(user, "id", 11L);
        StudentProfile profile = new StudentProfile(user, "Ananya Verma", "GLBITM");
        ReflectionTestUtils.setField(profile, "userId", 11L);
        profile.markAutoVerifiedByOtp(Instant.now());

        College college = new College("G.L. Bajaj", "GLBITM", "glbitm.ac.in", "Greater Noida", "UP", CollegeStatus.ACTIVE);
        ReflectionTestUtils.setField(college, "id", 1L);

        Page<StudentProfile> page = new PageImpl<>(List.of(profile));
        when(studentProfileRepository.findAll(any(Specification.class), any(Pageable.class))).thenReturn(page);
        when(skillService.getStudentSkillsGroupedByUser(anyCollection())).thenReturn(Map.of(
                11L,
                List.of(new StudentSkillResponse(1L, 1L, "Java", "java", "Backend Development", SkillProficiency.EXPERT, 3))
        ));
        when(collegeRepository.findAllById(anyCollection())).thenReturn(List.of(college));

        PageResponse<PublicStudentProfileResponse> result = studentBrowseService.browsePublicStudents(
                "Ananya", 1L, SkillProficiency.EXPERT, 1L, true, "completion", 0, 12
        );

        assertEquals(1, result.items().size());
        PublicStudentProfileResponse item = result.items().getFirst();
        assertEquals("Ananya Verma", item.fullName());
        assertEquals("G.L. Bajaj", item.collegeName());
        assertTrue(item.collegeVerified());
        assertEquals(1, item.skills().size());
        assertEquals("Java", item.skills().getFirst().name());
    }
}
