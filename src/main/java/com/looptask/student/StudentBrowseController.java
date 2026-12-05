package com.looptask.student;

import com.looptask.common.ApiResponse;
import com.looptask.common.PageResponse;
import com.looptask.skill.SkillProficiency;
import com.looptask.student.dto.PublicStudentProfileResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Authenticated directory endpoint for discovering student freelancers across colleges.
 */
@RestController
@RequestMapping("/api/v1/students")
public class StudentBrowseController {

    private final StudentBrowseService studentBrowseService;

    public StudentBrowseController(StudentBrowseService studentBrowseService) {
        this.studentBrowseService = studentBrowseService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<PageResponse<PublicStudentProfileResponse>>> browseStudents(
            @RequestParam(name = "q", required = false) String query,
            @RequestParam(required = false) Long skillId,
            @RequestParam(required = false) SkillProficiency proficiency,
            @RequestParam(required = false) Long collegeId,
            @RequestParam(required = false) Boolean verifiedOnly,
            @RequestParam(defaultValue = "completion") String sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "12") int size
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Students fetched.",
                studentBrowseService.browsePublicStudents(
                        query, skillId, proficiency, collegeId, verifiedOnly, sort, page, size
                )
        ));
    }
}
