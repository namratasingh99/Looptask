package com.looptask.skill;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * Junction entity linking a student account to a skill with proficiency and optional experience.
 */
@Entity
@Table(name = "student_skills")
public class StudentSkill {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "student_user_id", nullable = false)
    private Long studentUserId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "skill_id", nullable = false)
    private Skill skill;

    @Enumerated(EnumType.STRING)
    @Column(name = "proficiency", nullable = false, length = 20)
    private SkillProficiency proficiency;

    @Column(name = "years_experience")
    private Integer yearsExperience;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected StudentSkill() {
    }

    public StudentSkill(Long studentUserId, Skill skill, SkillProficiency proficiency, Integer yearsExperience) {
        this.studentUserId = studentUserId;
        this.skill = skill;
        this.proficiency = proficiency;
        this.yearsExperience = yearsExperience;
    }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public Long getStudentUserId() {
        return studentUserId;
    }

    public Skill getSkill() {
        return skill;
    }

    public SkillProficiency getProficiency() {
        return proficiency;
    }

    public Integer getYearsExperience() {
        return yearsExperience;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void update(SkillProficiency proficiency, Integer yearsExperience) {
        this.proficiency = proficiency;
        this.yearsExperience = yearsExperience;
    }
}
