package com.looptask.student;

import com.looptask.college.College;
import com.looptask.college.CollegeRepository;
import com.looptask.college.CollegeStatus;
import com.looptask.common.exception.BusinessException;
import com.looptask.common.exception.ResourceNotFoundException;
import com.looptask.review.ReviewRepository;
import com.looptask.skill.SkillService;
import com.looptask.student.dto.PrivateStudentProfileResponse;
import com.looptask.student.dto.PublicStudentProfileResponse;
import com.looptask.student.dto.UpdateStudentProfileRequest;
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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StudentProfileServiceTest {

    @Mock
    private StudentProfileRepository studentProfileRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private CollegeRepository collegeRepository;

    @Mock
    private SkillService skillService;

    @Mock
    private ReviewRepository reviewRepository;

    private StudentProfileService studentProfileService;

    @BeforeEach
    void setUp() {
        studentProfileService = new StudentProfileService(
                studentProfileRepository,
                userRepository,
                collegeRepository,
                skillService,
                reviewRepository
        );
    }

    @Test
    void saveOwnProfileUpdatesFieldsAndCalculatesFullCompletion() {
        User student = new User("aarav@glbitm.ac.in", "hash", Role.STUDENT, 1L);
        ReflectionTestUtils.setField(student, "id", 10L);
        StudentProfile profile = new StudentProfile(student, "Aarav", "GLBITM");
        ReflectionTestUtils.setField(profile, "userId", 10L);

        College college = new College("G.L. Bajaj", "GLBITM", "glbitm.ac.in", "Greater Noida", "UP", CollegeStatus.ACTIVE);
        ReflectionTestUtils.setField(college, "id", 1L);

        when(userRepository.findById(10L)).thenReturn(Optional.of(student));
        when(studentProfileRepository.findWithUserByUserId(10L)).thenReturn(Optional.of(profile));
        when(studentProfileRepository.save(any(StudentProfile.class))).thenAnswer(inv -> inv.getArgument(0));
        when(collegeRepository.findById(1L)).thenReturn(Optional.of(college));

        UpdateStudentProfileRequest request = new UpdateStudentProfileRequest(
                "Aarav Sharma",
                "https://cdn.example.com/aarav.png",
                "Full-stack Java and Spring developer.",
                "B.Tech",
                "CSE",
                2026,
                "CGPA 8.9",
                "https://github.com/aarav",
                "https://linkedin.com/in/aarav",
                "https://aarav.dev",
                "Built campus marketplace",
                "SIH Finalist",
                true
        );

        PrivateStudentProfileResponse response = studentProfileService.saveOwnProfile(10L, request);

        assertEquals("Aarav Sharma", response.fullName());
        assertEquals("G.L. Bajaj", response.collegeName());
        assertEquals(100, response.completionPercentage());
        assertTrue(response.isPublic());
        assertEquals("aarav@glbitm.ac.in", response.email());
    }

    @Test
    void saveOwnProfileRejectsNonStudentUsers() {
        User admin = new User("admin@glbitm.ac.in", "hash", Role.COLLEGE_ADMIN, 1L);
        ReflectionTestUtils.setField(admin, "id", 20L);
        when(userRepository.findById(20L)).thenReturn(Optional.of(admin));

        UpdateStudentProfileRequest request = new UpdateStudentProfileRequest(
                "Admin Name", null, null, null, null, null, null, null, null, null, null, null, true
        );

        BusinessException ex = assertThrows(BusinessException.class,
                () -> studentProfileService.saveOwnProfile(20L, request));
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatus());
    }

    @Test
    void getPublicProfileHidesPrivateProfileFromOtherStudentsButAllowsOwner() {
        User owner = new User("private@glbitm.ac.in", "hash", Role.STUDENT, 1L);
        ReflectionTestUtils.setField(owner, "id", 15L);
        StudentProfile profile = new StudentProfile(owner, "Priya Verma", "GLBITM");
        ReflectionTestUtils.setField(profile, "userId", 15L);
        profile.markAutoVerifiedByOtp(Instant.now());
        profile.updateProfileDetails(
                "Priya Verma", null, "Backend dev", "B.Tech", "IT", 2027,
                null, "https://github.com/priya", null, null, null, null, false
        );

        when(studentProfileRepository.findWithUserByUserId(15L)).thenReturn(Optional.of(profile));
        when(collegeRepository.findById(1L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class,
                () -> studentProfileService.getPublicProfile(15L, 99L));

        PublicStudentProfileResponse ownerView = studentProfileService.getPublicProfile(15L, 15L);
        assertEquals("Priya Verma", ownerView.fullName());
        assertTrue(ownerView.collegeVerified());
        assertFalse(ownerView.completionPercentage() == 0);
    }
}
