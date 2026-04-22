-- =====================================================
-- DROP EXISTING DATABASE IF EXISTS
-- =====================================================
USE master;
GO

IF EXISTS (SELECT name FROM sys.databases WHERE name = 'Planora')
    DROP DATABASE Planora;
GO

-- =====================================================
-- CREATE FRESH DATABASE
-- =====================================================
CREATE DATABASE Planora;
GO

USE Planora;
GO

-- =====================================================
-- USERS TABLE
-- =====================================================
CREATE TABLE users (
    user_id INT IDENTITY(1,1) PRIMARY KEY,
    full_name NVARCHAR(100) NOT NULL,
    email NVARCHAR(100) UNIQUE NOT NULL,
    phone_number NVARCHAR(20) NULL,
    password NVARCHAR(255) NOT NULL,
    role NVARCHAR(20) CHECK (role IN ('ADMIN', 'PRESIDENT', 'MENTOR')),
    is_active BIT DEFAULT 1,
    created_date DATETIME DEFAULT GETDATE(),
    last_login_date DATETIME NULL
);
GO

-- =====================================================
-- APPROVAL RULES TABLE (UC-01)
-- =====================================================
CREATE TABLE approval_rules (
    rule_id INT IDENTITY(1,1) PRIMARY KEY,
    rule_category NVARCHAR(50) CHECK (rule_category IN ('BUDGET_THRESHOLD', 'DEADLINE_WINDOW', 'FLAG_CONDITION')),
    rule_name NVARCHAR(100) NOT NULL,
    threshold_value DECIMAL(10,2) NULL,
    deadline_days INT NULL,
    flag_condition_type NVARCHAR(50) NULL,
    flag_threshold INT NULL,
    is_active BIT DEFAULT 1,
    version INT DEFAULT 1,
    created_by INT NULL,
    created_at DATETIME DEFAULT GETDATE(),
    FOREIGN KEY (created_by) REFERENCES users(user_id)
);
GO

-- =====================================================
-- SOCIETIES TABLE (UC-02)
-- =====================================================
CREATE TABLE societies (
    society_id INT IDENTITY(1,1) PRIMARY KEY,
    society_name NVARCHAR(100) NOT NULL,
    description NVARCHAR(MAX) NULL,
    president_id INT NULL,
    mentor_id INT NULL,
    status NVARCHAR(20) DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'ACTIVE', 'INACTIVE', 'FROZEN')),
    allocated_budget DECIMAL(10,2) DEFAULT 0,
    freeze_count INT DEFAULT 0,
    overrun_count INT DEFAULT 0,
    created_at DATETIME DEFAULT GETDATE(),
    updated_at DATETIME NULL,
    FOREIGN KEY (president_id) REFERENCES users(user_id),
    FOREIGN KEY (mentor_id) REFERENCES users(user_id)
);
GO

-- =====================================================
-- EVENT PROPOSALS TABLE (UC-03, UC-04, UC-05, UC-06, UC-07)
-- =====================================================
CREATE TABLE event_proposals (
    proposal_id INT IDENTITY(1,1) PRIMARY KEY,
    society_id INT NOT NULL,
    event_name NVARCHAR(100) NOT NULL,
    objectives NVARCHAR(MAX) NULL,
    proposed_date DATE NULL,
    proposed_start_time TIME NULL,
    proposed_end_time TIME NULL,
    venue NVARCHAR(100) NULL,
    estimated_budget DECIMAL(10,2) NULL,
    status NVARCHAR(30) DEFAULT 'DRAFT' CHECK (status IN (
        'DRAFT', 'PENDING_MENTOR_REVIEW', 'MODIFICATION_REQUESTED',
        'RECOMMENDED', 'BUDGET_REVISION_REQUESTED', 'APPROVED', 
        'REJECTED', 'CANCELLED', 'COMPLETED', 'FLAGGED', 'FROZEN'
    )),
    mentor_feedback NVARCHAR(MAX) NULL,
    admin_decision NVARCHAR(MAX) NULL,
    rejection_reason NVARCHAR(MAX) NULL,
    cancellation_reason NVARCHAR(MAX) NULL,
    version_number INT DEFAULT 1,
    original_proposal_id INT NULL,
    submitted_by INT NULL,
    submitted_at DATETIME DEFAULT GETDATE(),
    updated_at DATETIME NULL,
    FOREIGN KEY (society_id) REFERENCES societies(society_id),
    FOREIGN KEY (submitted_by) REFERENCES users(user_id),
    FOREIGN KEY (original_proposal_id) REFERENCES event_proposals(proposal_id)
);
GO

-- =====================================================
-- BUDGET REVISIONS TABLE (UC-08)
-- =====================================================
CREATE TABLE budget_revisions (
    revision_id INT IDENTITY(1,1) PRIMARY KEY,
    proposal_id INT NOT NULL,
    original_budget DECIMAL(10,2) NULL,
    revised_budget DECIMAL(10,2) NOT NULL,
    justification NVARCHAR(MAX) NULL,
    status NVARCHAR(20) DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED')),
    requested_by INT NULL,
    requested_at DATETIME DEFAULT GETDATE(),
    reviewed_by INT NULL,
    reviewed_at DATETIME NULL,
    FOREIGN KEY (proposal_id) REFERENCES event_proposals(proposal_id),
    FOREIGN KEY (requested_by) REFERENCES users(user_id),
    FOREIGN KEY (reviewed_by) REFERENCES users(user_id)
);
GO

-- =====================================================
-- BUDGET ALLOCATIONS TABLE (UC-09)
-- =====================================================
CREATE TABLE budget_allocations (
    allocation_id INT IDENTITY(1,1) PRIMARY KEY,
    proposal_id INT NOT NULL,
    society_id INT NOT NULL,
    allocated_amount DECIMAL(10,2) NOT NULL,
    approved_by INT NULL,
    approved_at DATETIME DEFAULT GETDATE(),
    notes NVARCHAR(MAX) NULL,
    FOREIGN KEY (proposal_id) REFERENCES event_proposals(proposal_id),
    FOREIGN KEY (society_id) REFERENCES societies(society_id),
    FOREIGN KEY (approved_by) REFERENCES users(user_id)
);
GO

-- =====================================================
-- RESOURCES TABLE (UC-10, UC-11)
-- =====================================================
CREATE TABLE resources (
    resource_id INT IDENTITY(1,1) PRIMARY KEY,
    resource_name NVARCHAR(100) NOT NULL,
    resource_type NVARCHAR(30) CHECK (resource_type IN ('VENUE', 'EQUIPMENT', 'FURNITURE', 'STATIONARY')),
    quantity INT DEFAULT 1,
    location NVARCHAR(100) NULL,
    status NVARCHAR(20) DEFAULT 'AVAILABLE' CHECK (status IN ('AVAILABLE', 'ALLOCATED', 'MAINTENANCE')),
    created_by INT NULL,
    created_at DATETIME DEFAULT GETDATE(),
    updated_at DATETIME NULL,
    FOREIGN KEY (created_by) REFERENCES users(user_id)
);
GO

-- =====================================================
-- RESOURCE ALLOCATIONS TABLE (UC-10)
-- =====================================================
CREATE TABLE resource_allocations (
    allocation_id INT IDENTITY(1,1) PRIMARY KEY,
    proposal_id INT NOT NULL,
    resource_id INT NOT NULL,
    quantity_allocated INT DEFAULT 1,
    start_datetime DATETIME NULL,
    end_datetime DATETIME NULL,
    status NVARCHAR(20) DEFAULT 'TENTATIVE' CHECK (status IN ('TENTATIVE', 'CONFIRMED', 'RELEASED')),
    allocated_by INT NULL,
    allocated_at DATETIME DEFAULT GETDATE(),
    released_at DATETIME NULL,
    FOREIGN KEY (proposal_id) REFERENCES event_proposals(proposal_id),
    FOREIGN KEY (resource_id) REFERENCES resources(resource_id),
    FOREIGN KEY (allocated_by) REFERENCES users(user_id)
);
GO

-- =====================================================
-- EXPENSES TABLE (UC-12, UC-15)
-- =====================================================
CREATE TABLE expenses (
    expense_id INT IDENTITY(1,1) PRIMARY KEY,
    proposal_id INT NOT NULL,
    society_id INT NOT NULL,
    total_actual_amount DECIMAL(10,2) NULL,
    expense_breakdown NVARCHAR(MAX) NULL,
    receipt_path NVARCHAR(500) NULL,
    approved_budget DECIMAL(10,2) NULL,
    overrun_amount DECIMAL(10,2) NULL,
    overrun_percentage DECIMAL(5,2) NULL,
    is_overrun BIT DEFAULT 0,
    is_flagged BIT DEFAULT 0,
    submitted_by INT NULL,
    submitted_at DATETIME DEFAULT GETDATE(),
    verified_by INT NULL,
    verified_at DATETIME NULL,
    FOREIGN KEY (proposal_id) REFERENCES event_proposals(proposal_id),
    FOREIGN KEY (society_id) REFERENCES societies(society_id),
    FOREIGN KEY (submitted_by) REFERENCES users(user_id),
    FOREIGN KEY (verified_by) REFERENCES users(user_id)
);
GO

-- =====================================================
-- NOTIFICATIONS TABLE
-- =====================================================
CREATE TABLE notifications (
    notification_id INT IDENTITY(1,1) PRIMARY KEY,
    recipient_id INT NOT NULL,
    recipient_role NVARCHAR(20) NULL,
    event_type NVARCHAR(50) NULL,
    message NVARCHAR(MAX) NULL,
    is_read BIT DEFAULT 0,
    sent_at DATETIME DEFAULT GETDATE(),
    read_at DATETIME NULL,
    FOREIGN KEY (recipient_id) REFERENCES users(user_id)
);
GO

-- =====================================================
-- AUDIT LOGS TABLE
-- =====================================================
CREATE TABLE audit_logs (
    log_id INT IDENTITY(1,1) PRIMARY KEY,
    user_id INT NULL,
    user_role NVARCHAR(20) NULL,
    action_type NVARCHAR(50) NULL,
    affected_entity NVARCHAR(50) NULL,
    affected_entity_id INT NULL,
    old_value NVARCHAR(MAX) NULL,
    new_value NVARCHAR(MAX) NULL,
    ip_address NVARCHAR(50) NULL,
    timestamp DATETIME DEFAULT GETDATE(),
    FOREIGN KEY (user_id) REFERENCES users(user_id)
);
GO

-- =====================================================
-- REPORTS TABLE (UC-14)
-- =====================================================
CREATE TABLE reports (
    report_id INT IDENTITY(1,1) PRIMARY KEY,
    report_type NVARCHAR(50) NULL,
    filters NVARCHAR(MAX) NULL,
    generated_by INT NULL,
    generated_at DATETIME DEFAULT GETDATE(),
    export_format NVARCHAR(10) NULL,
    FOREIGN KEY (generated_by) REFERENCES users(user_id)
);
GO

-- =====================================================
-- FREEZE RECORDS TABLE (UC-13)
-- =====================================================
CREATE TABLE freeze_records (
    freeze_id INT IDENTITY(1,1) PRIMARY KEY,
    entity_type NVARCHAR(20) CHECK (entity_type IN ('SOCIETY', 'EVENT')),
    entity_id INT NOT NULL,
    freeze_reason NVARCHAR(MAX) NULL,
    frozen_by INT NULL,
    frozen_at DATETIME DEFAULT GETDATE(),
    unfrozen_by INT NULL,
    unfrozen_at DATETIME NULL,
    FOREIGN KEY (frozen_by) REFERENCES users(user_id),
    FOREIGN KEY (unfrozen_by) REFERENCES users(user_id)
);
GO

-- =====================================================
-- INSERT YOUR THREE USERS
-- =====================================================
INSERT INTO users (full_name, email, password, role)
VALUES 
('Dr. Ahmed Raza', 'admin@planora.edu', 'admin123', 'ADMIN'),
('Hanzala Ahsan', 'hanzala@nu.edu.pk', 'temp123', 'PRESIDENT'),
('Sawaira Fareed', 'sawaira@nu.edu.pk', 'temp123', 'MENTOR');
GO

-- =====================================================
-- INSERT SOFTWARE ENGINEERING SOCIETY
-- =====================================================
INSERT INTO societies (society_name, description, status)
VALUES ('Software Engineering Society', 'Society for software engineering students', 'PENDING');
GO

-- =====================================================
-- INSERT DEFAULT APPROVAL RULES
-- =====================================================
INSERT INTO approval_rules (rule_category, rule_name, threshold_value, deadline_days, flag_threshold, created_by)
VALUES 
('BUDGET_THRESHOLD', 'Maximum budget per event', 100000, NULL, NULL, 1),
('DEADLINE_WINDOW', 'Mentor review deadline', NULL, 5, NULL, 1),
('DEADLINE_WINDOW', 'SAO approval deadline', NULL, 7, NULL, 1),
('FLAG_CONDITION', 'Budget overrun threshold', NULL, NULL, 3, 1);
GO

-- =====================================================
-- INSERT SAMPLE RESOURCES
-- =====================================================
INSERT INTO resources (resource_name, resource_type, quantity, location, status, created_by)
VALUES 
('Main Auditorium', 'VENUE', 1, 'Main Building, Floor 2', 'AVAILABLE', 1),
('Seminar Hall A', 'VENUE', 1, 'Academic Block, Floor 1', 'AVAILABLE', 1),
('Projector', 'EQUIPMENT', 5, 'IT Office', 'AVAILABLE', 1),
('Sound System', 'EQUIPMENT', 3, 'IT Office', 'AVAILABLE', 1),
('Chairs', 'FURNITURE', 200, 'Storage Room', 'AVAILABLE', 1),
('Tables', 'FURNITURE', 50, 'Storage Room', 'AVAILABLE', 1);
GO

-- =====================================================
-- VERIFICATION
-- =====================================================
PRINT '========================================';
PRINT 'Planora Database Setup Complete!';
PRINT '========================================';
PRINT 'Users Created:';
PRINT '  ADMIN    : admin@planora.edu / admin123';
PRINT '  PRESIDENT: hanzala@nu.edu.pk / temp123';
PRINT '  MENTOR   : sawaira@nu.edu.pk / temp123';
PRINT '========================================';

SELECT 'Users' AS Table_Name, COUNT(*) AS Record_Count FROM users
UNION ALL
SELECT 'Societies', COUNT(*) FROM societies
UNION ALL
SELECT 'Approval Rules', COUNT(*) FROM approval_rules
UNION ALL
SELECT 'Resources', COUNT(*) FROM resources;
GO