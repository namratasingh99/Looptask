package com.looptask.skill;

import com.looptask.common.ApiResponse;
import com.looptask.security.CustomUserDetails;
import com.looptask.skill.dto.AddStudentSkillRequest;
import com.looptask.skill.dto.SkillCatalogResponse;
import com.looptask.skill.dto.StudentSkillResponse;
import com.looptask.skill.dto.UpdateStudentSkillRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Endpoints for browsing the marketplace skill catalog and managing a student's own skills.
 */
@RestController
public class SkillController {

    private final SkillService skillService;

    public SkillController(SkillService skillService) {
        this.skillService = skillService;
    }

    @GetMapping("/api/v1/skills")
    public ResponseEntity<ApiResponse<List<SkillCatalogResponse>>> listCatalog(
            @RequestParam(name = "q", required = false) String query
    ) {
        return ResponseEntity.ok(ApiResponse.ok("Skills catalog fetched.", skillService.listCatalog(query)));
    }

    @GetMapping("/api/v1/student/skills")
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<ApiResponse<List<StudentSkillResponse>>> getOwnSkills(
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Student skills fetched.",
                skillService.getStudentSkills(principal.getUserId())
        ));
    }

    @PostMapping("/api/v1/student/skills")
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<ApiResponse<StudentSkillResponse>> addSkill(
            @Valid @RequestBody AddStudentSkillRequest request,
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        StudentSkillResponse created = skillService.addStudentSkill(principal.getUserId(), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Skill added to profile.", created));
    }

    @PutMapping("/api/v1/student/skills/{skillId}")
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<ApiResponse<StudentSkillResponse>> replaceSkill(
            @PathVariable Long skillId,
            @Valid @RequestBody UpdateStudentSkillRequest request,
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Skill proficiency updated.",
                skillService.updateStudentSkill(principal.getUserId(), skillId, request)
        ));
    }

    @PatchMapping("/api/v1/student/skills/{skillId}")
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<ApiResponse<StudentSkillResponse>> updateSkill(
            @PathVariable Long skillId,
            @Valid @RequestBody UpdateStudentSkillRequest request,
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Skill proficiency updated.",
                skillService.updateStudentSkill(principal.getUserId(), skillId, request)
        ));
    }

    @DeleteMapping("/api/v1/student/skills/{skillId}")
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<ApiResponse<Void>> removeSkill(
            @PathVariable Long skillId,
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        skillService.removeStudentSkill(principal.getUserId(), skillId);
        return ResponseEntity.ok(ApiResponse.ok("Skill removed from profile."));
    }
}
