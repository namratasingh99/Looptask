# LoopTask — Student-Only Campus Freelancing Marketplace

LoopTask is a modular monolith web application built with **Java 21**, **Spring Boot 3.5.16**, **Spring Security**, **Spring Data JPA / Hibernate**, **MySQL**, **Flyway**, and a **Vanilla HTML5 / CSS3 / JavaScript** frontend.

Verified college students share a single unified `STUDENT` account role and can act as both **Task Creators** and **Student Freelancers** across college-scoped (`MY_COLLEGE`) or cross-campus (`ALL_COLLEGES`) freelance engagements.

## Technology Stack

- **Backend:** Java 21, Spring Boot 3.5.16, Spring Security (session cookies + CSRF), Spring Data JPA, Hibernate (`ddl-auto: validate`), BouncyCastle Argon2id password hashing
- **Database & Migrations:** MySQL 9.7 (`looptask_db`), Flyway (`V1` through `V12`)
- **Frontend:** Semantic HTML5, modular CSS3 (`tokens.css`, `base.css`, `components.css`, `marketplace.css`), Vanilla ES Modules (`assets/js/*.js`) with strict CSP and XSS-safe DOM rendering
- **Testing:** JUnit 5, Mockito, Spring MockMvc

## Roles & Verification Rules

| Role | Responsibilities & Permissions |
| --- | --- |
| `STUDENT` | Unified role for freelancers and task creators. Can manage profile/skills and browse public directories once active; posting tasks, applying, accepting, submitting work, messaging, reviewing, and confirming payments require `collegeVerificationStatus = VERIFIED`. |
| `COLLEGE_ADMIN` | Invited by Super Admin per college. Can view, manually verify, reject, revoke, and inspect verification history strictly for students associated with their own college. |
| `SUPER_ADMIN` | Platform bootstrap admin. Manages colleges, approved college email domains, College Admin invitations, unassigned students, platform statistics, and immutable audit logs. |

## Database Setup (Windows + MySQL Workbench)

1. Open MySQL Workbench (or MySQL CLI) and create the database and dedicated application user:
   ```sql
   CREATE DATABASE IF NOT EXISTS looptask_db CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
   CREATE USER IF NOT EXISTS 'looptask_user'@'localhost' IDENTIFIED BY 'YOUR_STRONG_PASSWORD';
   GRANT ALL PRIVILEGES ON looptask_db.* TO 'looptask_user'@'localhost';
   FLUSH PRIVILEGES;
   ```
2. Flyway automatically applies migrations `V1` through `V12` on startup:
   - `V1`–`V5`: Core users, colleges, profiles, audit logs, OTPs, verification history, single-college association constraint
   - `V6`: Student profiles (portfolio URLs, education, visibility, completion score)
   - `V7`: Shared skill catalog (`skills`, seeded with 25 skills) and `student_skills`
   - `V8`: `tasks` and `task_skills`
   - `V9`: `applications` (with generated `accepted_task_id` uniqueness guarantee) and `projects`
   - `V10`: Versioned work `submissions` and revision feedback
   - `V11`: `notifications`, `conversations`, and `messages`
   - `V12`: `reviews`, `payment_records`, `payment_milestones`, and `payment_history`

## Running Locally & Secure Secret Management (Windows)

Keep all database and SMTP secrets **outside** the project workspace so neither Git nor local AI tooling can read them from tracked files.

### Recommended Local Setup: Persistent Windows User Environment Variables

Set these variables once in your Windows User environment (via **Windows Settings -> Edit environment variables for your account**, or PowerShell `[Environment]::SetEnvironmentVariable(...)` in a local terminal outside chat):

- `LOOPTASK_DB_PASSWORD` (MySQL password for `looptask_user`)
- `LOOPTASK_SUPER_ADMIN_EMAIL` & `LOOPTASK_SUPER_ADMIN_PASSWORD` (only needed on initial Super Admin bootstrap)

Restart your terminal/IDE after saving User Environment Variables, then run:

```powershell
mvn spring-boot:run
```

Open `http://localhost:8080` in your browser.

### Production / Deployment Secret Configuration

Activate the `prod` profile (`SPRING_PROFILES_ACTIVE=prod`, which enforces HTTPS session cookies via `server.servlet.session.cookie.secure: true` and disables SQL logging) and inject all secrets via your platform's encrypted secret manager / environment variable settings (`LOOPTASK_DB_URL`, `LOOPTASK_DB_USER`, `LOOPTASK_DB_PASSWORD`, `LOOPTASK_BASE_URL`, `LOOPTASK_ALLOWED_ORIGINS`).

## Running Automated Tests

```powershell
mvn clean test
```

## Key Marketplace API Endpoints

- **Auth & Verification:** `/api/v1/auth/*`, `/api/v1/student/college-verification/*`
- **Profiles & Directory:** `GET/POST/PUT /api/v1/student/profile`, `GET /api/v1/students`, `GET /api/v1/students/{userId}`
- **Skills:** `GET /api/v1/skills`, `GET/POST/PATCH/DELETE /api/v1/student/skills`
- **Tasks:** `GET/POST /api/v1/tasks`, `GET/PUT/DELETE /api/v1/tasks/{taskId}`, `POST /api/v1/tasks/{taskId}/close|cancel`, `GET /api/v1/student/tasks`
- **Applications & Projects:** `POST/GET /api/v1/tasks/{taskId}/applications`, `POST /api/v1/applications/{id}/accept|reject|withdraw`, `GET /api/v1/student/applications`, `GET /api/v1/student/projects`, `GET/PATCH /api/v1/projects/{id}`
- **Submissions:** `GET/POST /api/v1/projects/{projectId}/submissions`, `POST /api/v1/submissions/{id}/request-revision|approve`
- **Notifications & Messaging:** `GET/POST /api/v1/notifications/*`, `GET/POST /api/v1/conversations/*`
- **Reviews & Offline/UPI Payment Tracking:** `GET/POST /api/v1/projects/{projectId}/reviews`, `GET /api/v1/students/{userId}/reviews`, `GET/POST /api/v1/projects/{projectId}/payment/*`
- **Dashboards:** `GET /api/v1/student/dashboard`, `GET /api/v1/college-admin/overview`, `GET /api/v1/admin/overview`
