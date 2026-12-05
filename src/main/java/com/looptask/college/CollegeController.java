package com.looptask.college;

import com.looptask.college.dto.CollegeResponse;
import com.looptask.common.ApiResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Public college directory endpoint used during student registration.
 */
@RestController
@RequestMapping("/api/v1/colleges")
public class CollegeController {

    private final CollegeService collegeService;

    public CollegeController(CollegeService collegeService) {
        this.collegeService = collegeService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<CollegeResponse>>> listActiveColleges() {
        return ResponseEntity.ok(
                ApiResponse.ok("Active colleges fetched.", collegeService.listActiveColleges())
        );
    }
}

