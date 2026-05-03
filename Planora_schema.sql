-- =====================================================
-- PLANORA DATABASE - COMPLETE FRESH SETUP
-- =====================================================

USE master;
GO

-- Step 1: Close all connections and drop existing database
IF EXISTS (SELECT name FROM sys.databases WHERE name = 'Planora1')
BEGIN
    ALTER DATABASE Planora1 SET SINGLE_USER WITH ROLLBACK IMMEDIATE;
    DROP DATABASE Planora1;
END
GO

-- Step 2: Create fresh database
CREATE DATABASE Planora1;
GO

USE Planora1;
GO

-- =====================================================
-- CREATE LOGIN AND USER
-- =====================================================
IF NOT EXISTS (SELECT name FROM sys.server_principals WHERE name = 'planora_user')
    CREATE LOGIN planora_user WITH PASSWORD = 'Planora@1234';
GO

CREATE USER planora_user FOR LOGIN planora_user WITH DEFAULT_SCHEMA = dbo;
GO

ALTER ROLE db_owner ADD MEMBER planora_user;
GO

-- =====================================================
-- TABLES
-- =====================================================

-- Users
CREATE TABLE users (
    user_id INT IDENTITY(1,1) PRIMARY KEY,
    full_name NVARCHAR(100) NOT NULL,
    email NVARCHAR(100) UNIQUE NOT NULL,
    phone_number NVARCHAR(20) NULL,
    password NVARCHAR(255) NOT NULL,
    role NVARCHAR(20) CHECK (role IN ('ADMIN','PRESIDENT','MENTOR')),
    is_active BIT DEFAULT 1,
    created_date DATETIME DEFAULT GETDATE(),
    last_login_date DATETIME NULL
);
GO

-- Societies
CREATE TABLE societies (
    society_id INT IDENTITY(1,1) PRIMARY KEY,
    society_name NVARCHAR(100) NOT NULL,
    description NVARCHAR(MAX) NULL,
    president_id INT NULL,
    mentor_id INT NULL,
    status NVARCHAR(20) DEFAULT 'PENDING' CHECK (status IN ('PENDING','ACTIVE','INACTIVE','FROZEN')),
    allocated_budget DECIMAL(10,2) DEFAULT 0,
    freeze_count INT DEFAULT 0,
    overrun_count INT DEFAULT 0,
    created_at DATETIME DEFAULT GETDATE(),
    updated_at DATETIME NULL,
    FOREIGN KEY (president_id) REFERENCES users(user_id),
    FOREIGN KEY (mentor_id) REFERENCES users(user_id)
);
GO

-- Event Proposals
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
    status NVARCHAR(30) DEFAULT 'DRAFT' CHECK (status IN ('DRAFT','PENDING_MENTOR_REVIEW','MODIFICATION_REQUESTED','RECOMMENDED','BUDGET_REVISION_REQUESTED','APPROVED','REJECTED','CANCELLED','COMPLETED','FLAGGED','FROZEN')),
    mentor_feedback NVARCHAR(MAX) NULL,
    admin_decision NVARCHAR(MAX) NULL,
    rejection_reason NVARCHAR(MAX) NULL,
    cancellation_reason NVARCHAR(MAX) NULL,
    version_number INT DEFAULT 1,
    original_proposal_id INT NULL,
    submitted_by INT NULL,
    submitted_at DATETIME DEFAULT GETDATE(),
    updated_at DATETIME NULL,
    end_date DATE NULL,
    FOREIGN KEY (society_id) REFERENCES societies(society_id),
    FOREIGN KEY (submitted_by) REFERENCES users(user_id)
);
GO

-- Approval Rules
CREATE TABLE approval_rules (
    rule_id INT IDENTITY(1,1) PRIMARY KEY,
    rule_category NVARCHAR(50) CHECK (rule_category IN ('BUDGET_THRESHOLD','DEADLINE_WINDOW','FLAG_CONDITION')),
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

-- Resources
CREATE TABLE resources (
    resource_id INT IDENTITY(1,1) PRIMARY KEY,
    resource_name NVARCHAR(100) NOT NULL,
    resource_type NVARCHAR(30) CHECK (resource_type IN ('VENUE','EQUIPMENT','FURNITURE','STATIONARY','LAB','CLASSROOM')),
    quantity INT DEFAULT 1,
    location NVARCHAR(100) NULL,
    status NVARCHAR(20) DEFAULT 'AVAILABLE' CHECK (status IN ('AVAILABLE','ALLOCATED','MAINTENANCE')),
    created_by INT NULL,
    created_at DATETIME DEFAULT GETDATE(),
    updated_at DATETIME NULL,
    FOREIGN KEY (created_by) REFERENCES users(user_id)
);
GO

-- Resource Bookings
CREATE TABLE resource_bookings (
    booking_id INT IDENTITY(1,1) PRIMARY KEY,
    resource_id INT NOT NULL,
    proposal_id INT NULL,
    booking_date DATE NOT NULL,
    start_time TIME NOT NULL,
    end_time TIME NOT NULL,
    status VARCHAR(20) DEFAULT 'CONFIRMED',
    submitted_by INT NULL,
    FOREIGN KEY (resource_id) REFERENCES resources(resource_id),
    FOREIGN KEY (proposal_id) REFERENCES event_proposals(proposal_id),
    FOREIGN KEY (submitted_by) REFERENCES users(user_id)
);
GO

-- Resource Allocations
CREATE TABLE resource_allocations (
    allocation_id INT IDENTITY(1,1) PRIMARY KEY,
    proposal_id INT NOT NULL,
    resource_id INT NOT NULL,
    quantity_allocated INT DEFAULT 1,
    start_datetime DATETIME NULL,
    end_datetime DATETIME NULL,
    status NVARCHAR(20) DEFAULT 'TENTATIVE' CHECK (status IN ('TENTATIVE','CONFIRMED','RELEASED')),
    allocated_by INT NULL,
    allocated_at DATETIME DEFAULT GETDATE(),
    released_at DATETIME NULL,
    FOREIGN KEY (proposal_id) REFERENCES event_proposals(proposal_id),
    FOREIGN KEY (resource_id) REFERENCES resources(resource_id),
    FOREIGN KEY (allocated_by) REFERENCES users(user_id)
);
GO

-- Budget Allocations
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

-- Budget Revisions
CREATE TABLE budget_revisions (
    revision_id INT IDENTITY(1,1) PRIMARY KEY,
    proposal_id INT NOT NULL,
    original_budget DECIMAL(10,2) NULL,
    revised_budget DECIMAL(10,2) NOT NULL,
    justification NVARCHAR(MAX) NULL,
    status NVARCHAR(20) DEFAULT 'PENDING' CHECK (status IN ('PENDING','APPROVED','REJECTED')),
    requested_by INT NULL,
    requested_at DATETIME DEFAULT GETDATE(),
    reviewed_by INT NULL,
    reviewed_at DATETIME NULL,
    FOREIGN KEY (proposal_id) REFERENCES event_proposals(proposal_id),
    FOREIGN KEY (requested_by) REFERENCES users(user_id),
    FOREIGN KEY (reviewed_by) REFERENCES users(user_id)
);
GO

-- Expenses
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

-- Notifications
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

-- Freeze Records
CREATE TABLE freeze_records (
    freeze_id INT IDENTITY(1,1) PRIMARY KEY,
    entity_type NVARCHAR(20) CHECK (entity_type IN ('SOCIETY','EVENT')),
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

-- Audit Logs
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

-- Reports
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
-- FUNCTIONS
-- =====================================================

CREATE FUNCTION fn_GetAvailableQuantity(
    @resource_id INT,
    @booking_date DATE,
    @start_time TIME,
    @end_time TIME,
    @exclude_booking_id INT = NULL
)
RETURNS INT
AS
BEGIN
    DECLARE @total_qty INT;
    DECLARE @booked_qty INT;
    SELECT @total_qty = quantity FROM resources WHERE resource_id = @resource_id;
    SELECT @booked_qty = COUNT(*)
    FROM resource_bookings
    WHERE resource_id = @resource_id
      AND booking_date = @booking_date
      AND status IN ('CONFIRMED','TENTATIVE')
      AND (@exclude_booking_id IS NULL OR booking_id <> @exclude_booking_id)
      AND start_time < @end_time
      AND end_time > @start_time;
    RETURN @total_qty - @booked_qty;
END;
GO

CREATE FUNCTION fn_GetTotalBookedHoursForProposal(
    @proposal_id INT,
    @resource_id INT,
    @booking_date DATE
)
RETURNS DECIMAL(10,2)
AS
BEGIN
    DECLARE @total_minutes INT;
    SELECT @total_minutes = SUM(DATEDIFF(MINUTE, start_time, end_time))
    FROM resource_bookings
    WHERE proposal_id = @proposal_id
      AND resource_id = @resource_id
      AND booking_date = @booking_date
      AND status IN ('CONFIRMED','TENTATIVE');
    RETURN ISNULL(@total_minutes, 0) / 60.0;
END;
GO

CREATE FUNCTION fn_CanBookResource(
    @resource_id INT,
    @proposal_id INT,
    @booking_date DATE,
    @start_time TIME,
    @end_time TIME,
    @max_hours DECIMAL(10,2)
)
RETURNS INT
AS
BEGIN
    DECLARE @available INT;
    SELECT @available = dbo.fn_GetAvailableQuantity(@resource_id, @booking_date, @start_time, @end_time, NULL);
    IF @available <= 0 RETURN 0;
    IF @max_hours IS NOT NULL
    BEGIN
        DECLARE @already_booked_hours DECIMAL(10,2);
        SELECT @already_booked_hours = dbo.fn_GetTotalBookedHoursForProposal(@proposal_id, @resource_id, @booking_date);
        DECLARE @new_booking_hours DECIMAL(10,2);
        SET @new_booking_hours = DATEDIFF(MINUTE, @start_time, @end_time) / 60.0;
        IF (@already_booked_hours + @new_booking_hours) > @max_hours RETURN 0;
    END
    RETURN 1;
END;
GO

CREATE FUNCTION fn_GetBookedSlots(
    @resource_id INT,
    @booking_date DATE
)
RETURNS TABLE
AS
RETURN (
    SELECT rb.booking_id, rb.start_time, rb.end_time, rb.status,
           ep.event_name, s.society_name
    FROM resource_bookings rb
    LEFT JOIN event_proposals ep ON rb.proposal_id = ep.proposal_id
    LEFT JOIN societies s ON ep.society_id = s.society_id
    WHERE rb.resource_id = @resource_id
      AND rb.booking_date = @booking_date
      AND rb.status IN ('CONFIRMED','TENTATIVE')
);
GO

-- =====================================================
-- STORED PROCEDURES
-- =====================================================

CREATE PROCEDURE sp_CheckAndInsertBooking
    @resource_id INT,
    @proposal_id INT,
    @booking_date DATE,
    @start_time TIME,
    @end_time TIME,
    @status VARCHAR(20) = 'CONFIRMED',
    @submitted_by INT = NULL,
    @result_code INT OUTPUT,
    @conflict_msg NVARCHAR(500) OUTPUT,
    @new_booking_id INT OUTPUT
AS
BEGIN
    SET NOCOUNT ON;
    BEGIN TRANSACTION;
    DECLARE @res_status NVARCHAR(20);
    SELECT @res_status = status FROM resources WHERE resource_id = @resource_id;
    IF @res_status = 'MAINTENANCE'
    BEGIN
        SET @result_code = 2;
        SET @conflict_msg = N'Resource is under maintenance.';
        SET @new_booking_id = -1;
        ROLLBACK;
        RETURN;
    END;
    DECLARE @available INT;
    SELECT @available = dbo.fn_GetAvailableQuantity(@resource_id, @booking_date, @start_time, @end_time, NULL);
    IF @available <= 0
    BEGIN
        DECLARE @conflict_info NVARCHAR(400) = N'';
        SELECT TOP 1 @conflict_info = ISNULL(s.society_name, N'another society') +
                     N' (' + CONVERT(NVARCHAR(5), rb.start_time, 108) +
                     N'–' + CONVERT(NVARCHAR(5), rb.end_time, 108) + N')'
        FROM resource_bookings rb
        LEFT JOIN event_proposals ep ON rb.proposal_id = ep.proposal_id
        LEFT JOIN societies s ON ep.society_id = s.society_id
        WHERE rb.resource_id = @resource_id
          AND rb.booking_date = @booking_date
          AND rb.status IN ('CONFIRMED','TENTATIVE')
          AND rb.start_time < @end_time
          AND rb.end_time > @start_time;
        SET @result_code = 1;
        SET @conflict_msg = N'Resource fully booked by ' + @conflict_info;
        SET @new_booking_id = -1;
        ROLLBACK;
        RETURN;
    END;
    INSERT INTO resource_bookings (resource_id, proposal_id, booking_date, start_time, end_time, status, submitted_by)
    VALUES (@resource_id, @proposal_id, @booking_date, @start_time, @end_time, @status, @submitted_by);
    SET @new_booking_id = SCOPE_IDENTITY();
    SET @result_code = 0;
    SET @conflict_msg = N'';
    COMMIT;
END;
GO

CREATE PROCEDURE sp_ReleaseProposalBookings
    @proposal_id INT,
    @rows_released INT OUTPUT
AS
BEGIN
    SET NOCOUNT ON;
    UPDATE resource_bookings SET status = 'RELEASED'
    WHERE proposal_id = @proposal_id AND status IN ('CONFIRMED','TENTATIVE');
    SET @rows_released = @@ROWCOUNT;
END;
GO

-- =====================================================
-- DUMMY DATA
-- =====================================================

-- =====================================================
-- CLEAR ALL DATA
-- =====================================================
DELETE FROM notifications;
DELETE FROM resource_bookings;
DELETE FROM resource_allocations;
DELETE FROM budget_allocations;
DELETE FROM expenses;
DELETE FROM freeze_records;
DELETE FROM event_proposals;
DELETE FROM approval_rules;
DELETE FROM societies;
DELETE FROM resources;
DELETE FROM users;

-- =====================================================
-- RESET IDENTITY COUNTERS
-- =====================================================
DBCC CHECKIDENT ('users', RESEED, 0);
DBCC CHECKIDENT ('societies', RESEED, 0);
DBCC CHECKIDENT ('event_proposals', RESEED, 0);
DBCC CHECKIDENT ('resources', RESEED, 0);
DBCC CHECKIDENT ('resource_bookings', RESEED, 0);
DBCC CHECKIDENT ('budget_allocations', RESEED, 0);
DBCC CHECKIDENT ('expenses', RESEED, 0);
DBCC CHECKIDENT ('notifications', RESEED, 0);
DBCC CHECKIDENT ('approval_rules', RESEED, 0);
DBCC CHECKIDENT ('freeze_records', RESEED, 0);

-- =====================================================
-- INSERT USERS
-- =====================================================
INSERT INTO users (full_name, email, password, role)
VALUES 
-- Presidents
('Hanzala Ahsan', 'hanzala@nu.edu.pk', 'president123', 'PRESIDENT'),
('Ali Hassan', 'ali@nu.edu.pk', 'president123', 'PRESIDENT'),
('Sara Ahmed', 'sara@nu.edu.pk', 'president123', 'PRESIDENT'),
-- Mentors
('Sawaira Fareed', 'sawaira@nu.edu.pk', 'mentor123', 'MENTOR'),
('Dr. Omer Shah', 'omer@nu.edu.pk', 'mentor123', 'MENTOR'),
('Dr. Sana Khan', 'sana@nu.edu.pk', 'mentor123', 'MENTOR'),
-- Admin
('Ermish Tabassum', 'admin@planora.edu', 'admin123', 'ADMIN');

-- =====================================================
-- INSERT 3 SOCIETIES
-- =====================================================
INSERT INTO societies (society_name, description, president_id, mentor_id, status)
VALUES 
('Software Engineering Society', 'Society for SE students', 1, 4, 'PENDING'),
('CS Society', 'Computer Science student society', 2, 5, 'PENDING'),
('Literary Club', 'Literature and poetry enthusiasts', 3, 6, 'PENDING');

-- =====================================================
-- INSERT 10 RESOURCES
-- =====================================================
INSERT INTO resources (resource_name, resource_type, quantity, location, status)
VALUES 
('Auditorium A', 'VENUE', 1, 'Main Building', 'AVAILABLE'),
('Auditorium D', 'VENUE', 1, 'Annex Building', 'AVAILABLE'),
('CS Lawn', 'VENUE', 1, 'CS Department', 'AVAILABLE'),
('CS Lab 1', 'LAB', 1, 'CS Department', 'AVAILABLE'),
('CS Lab 2', 'LAB', 1, 'CS Department', 'AVAILABLE'),
('Room 101', 'CLASSROOM', 1, 'Academic Block', 'AVAILABLE'),
('Room 102', 'CLASSROOM', 1, 'Academic Block', 'AVAILABLE'),
('Projector', 'EQUIPMENT', 5, 'IT Office', 'AVAILABLE'),
('Sound System', 'EQUIPMENT', 3, 'IT Office', 'AVAILABLE'),
('Chairs (Set of 50)', 'FURNITURE', 4, 'Storage Room', 'AVAILABLE');

-- =====================================================
-- INSERT APPROVAL RULES
-- =====================================================
INSERT INTO approval_rules (rule_category, rule_name, threshold_value, deadline_days, flag_threshold, created_by)
VALUES 
('BUDGET_THRESHOLD', 'Max budget per event', 100000, NULL, NULL, 7),
('DEADLINE_WINDOW', 'Mentor review deadline', NULL, 5, NULL, 7),
('DEADLINE_WINDOW', 'SAO approval deadline', NULL, 7, NULL, 7),
('FLAG_CONDITION', 'Budget overrun threshold', NULL, NULL, 3, 7);

-- =====================================================
-- VERIFY
-- =====================================================
SELECT user_id, full_name, email, role FROM users;
SELECT society_id, society_name, president_id, mentor_id, status FROM societies;
