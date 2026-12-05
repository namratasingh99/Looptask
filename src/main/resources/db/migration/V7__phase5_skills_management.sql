CREATE TABLE skills (
    id BIGINT NOT NULL AUTO_INCREMENT,
    name VARCHAR(80) NOT NULL,
    slug VARCHAR(90) NOT NULL,
    category VARCHAR(60) NOT NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    CONSTRAINT uq_skills_slug UNIQUE (slug),
    CONSTRAINT uq_skills_name UNIQUE (name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE student_skills (
    id BIGINT NOT NULL AUTO_INCREMENT,
    student_user_id BIGINT NOT NULL,
    skill_id BIGINT NOT NULL,
    proficiency VARCHAR(20) NOT NULL,
    years_experience INT NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    CONSTRAINT fk_student_skills_user FOREIGN KEY (student_user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_student_skills_skill FOREIGN KEY (skill_id) REFERENCES skills (id) ON DELETE CASCADE,
    CONSTRAINT uq_student_skills_user_skill UNIQUE (student_user_id, skill_id),
    CONSTRAINT chk_student_skills_proficiency CHECK (proficiency IN ('BEGINNER', 'INTERMEDIATE', 'ADVANCED', 'EXPERT')),
    INDEX idx_student_skills_skill (skill_id),
    INDEX idx_student_skills_user (student_user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

INSERT INTO skills (name, slug, category) VALUES
    ('Java', 'java', 'Backend Development'),
    ('Spring Boot', 'spring-boot', 'Backend Development'),
    ('Python', 'python', 'Programming'),
    ('JavaScript', 'javascript', 'Web Development'),
    ('TypeScript', 'typescript', 'Web Development'),
    ('HTML & CSS', 'html-css', 'Web Development'),
    ('React', 'react', 'Web Development'),
    ('Node.js', 'node-js', 'Backend Development'),
    ('SQL & MySQL', 'sql-mysql', 'Databases'),
    ('REST APIs', 'rest-apis', 'Backend Development'),
    ('UI/UX Design', 'ui-ux-design', 'Design'),
    ('Figma', 'figma', 'Design'),
    ('Graphic Design', 'graphic-design', 'Design'),
    ('Canva Design', 'canva-design', 'Design'),
    ('Video Editing', 'video-editing', 'Media & Content'),
    ('Content Writing', 'content-writing', 'Writing'),
    ('Technical Writing', 'technical-writing', 'Writing'),
    ('Presentation Design', 'presentation-design', 'Design'),
    ('Data Analysis', 'data-analysis', 'Data & AI'),
    ('Excel & Spreadsheets', 'excel-spreadsheets', 'Data & AI'),
    ('Machine Learning', 'machine-learning', 'Data & AI'),
    ('Android Development', 'android-development', 'Mobile Development'),
    ('Flutter', 'flutter', 'Mobile Development'),
    ('Git & GitHub', 'git-github', 'Tools'),
    ('Testing & QA', 'testing-qa', 'Quality Assurance');
