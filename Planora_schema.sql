-- Create database
CREATE DATABASE Planora;
GO

USE Planora;
GO

-- ==================== USERS ====================
CREATE TABLE users (
    user_id INT IDENTITY(1,1) PRIMARY KEY,
    full_name NVARCHAR(100) NOT NULL,
    email NVARCHAR(100) UNIQUE NOT NULL,
    phone_number NVARCHAR(20),
    password NVARCHAR(255) NOT NULL,
    role NVARCHAR(20) CHECK (role IN ('ADMIN', 'PRESIDENT', 'MENTOR')),
    is_active BIT DEFAULT 1,
    created_date DATETIME DEFAULT GETDATE(),
    last_login_date DATETIME
);
GO

-- ==================== SOCIETIES ====================
CREATE TABLE societies (
    society_id INT IDENTITY(1,1) PRIMARY KEY,
    society_name NVARCHAR(100) NOT NULL,
    description NVARCHAR(MAX),
    president_id INT NULL,
    mentor_id INT NULL,
    status NVARCHAR(20) DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'ACTIVE', 'INACTIVE', 'FROZEN')),
    allocated_budget DECIMAL(10,2) DEFAULT 0,
    freeze_count INT DEFAULT 0,
    overrun_count INT DEFAULT 0,
    created_at DATETIME DEFAULT GETDATE(),
    FOREIGN KEY (president_id) REFERENCES users(user_id),
    FOREIGN KEY (mentor_id) REFERENCES users(user_id)
);
GO

-- ==================== EVENT PROPOSALS ====================
CREATE TABLE event_proposals (
    proposal_id INT IDENTITY(1,1) PRIMARY KEY,
    society_id INT NOT NULL,
    event_name NVARCHAR(100) NOT NULL,
    objectives NVARCHAR(MAX),
    proposed_date DATE,
    venue NVARCHAR(100),
    estimated_budget DECIMAL(10,2),
    status NVARCHAR(30) DEFAULT 'DRAFT' CHECK (status IN (
        'DRAFT', 'PENDING_MENTOR_REVIEW', 'MODIFICATION_REQUESTED',
        'RECOMMENDED', 'APPROVED', 'REJECTED', 'CANCELLED', 'COMPLETED', 'FLAGGED'
    )),
    mentor_feedback NVARCHAR(MAX),
    admin_decision NVARCHAR(MAX),
    submitted_by INT,
    submitted_at DATETIME DEFAULT GETDATE(),
    FOREIGN KEY (society_id) REFERENCES societies(society_id),
    FOREIGN KEY (submitted_by) REFERENCES users(user_id)
);
GO

-- ==================== RESOURCES ====================
CREATE TABLE resources (
    resource_id INT IDENTITY(1,1) PRIMARY KEY,
    resource_name NVARCHAR(100) NOT NULL,
    resource_type NVARCHAR(30) CHECK (resource_type IN ('VENUE', 'EQUIPMENT', 'FURNITURE', 'STATIONARY')),
    quantity INT DEFAULT 1,
    location NVARCHAR(100),
    status NVARCHAR(20) DEFAULT 'AVAILABLE' CHECK (status IN ('AVAILABLE', 'ALLOCATED', 'MAINTENANCE'))
);
GO

-- ==================== RESOURCE ALLOCATIONS ====================
CREATE TABLE resource_allocations (
    allocation_id INT IDENTITY(1,1) PRIMARY KEY,
    proposal_id INT NOT NULL,
    resource_id INT NOT NULL,
    quantity_allocated INT DEFAULT 1,
    start_datetime DATETIME,
    end_datetime DATETIME,
    status NVARCHAR(20) DEFAULT 'TENTATIVE',
    FOREIGN KEY (proposal_id) REFERENCES event_proposals(proposal_id),
    FOREIGN KEY (resource_id) REFERENCES resources(resource_id)
);
GO

-- ==================== EXPENSES ====================
CREATE TABLE expenses (
    expense_id INT IDENTITY(1,1) PRIMARY KEY,
    proposal_id INT NOT NULL,
    actual_amount DECIMAL(10,2),
    overrun_flag BIT DEFAULT 0,
    submitted_by INT,
    submitted_at DATETIME DEFAULT GETDATE(),
    FOREIGN KEY (proposal_id) REFERENCES event_proposals(proposal_id),
    FOREIGN KEY (submitted_by) REFERENCES users(user_id)
);
GO

-- ==================== NOTIFICATIONS ====================
CREATE TABLE notifications (
    notification_id INT IDENTITY(1,1) PRIMARY KEY,
    recipient_id INT NOT NULL,
    message NVARCHAR(MAX),
    is_read BIT DEFAULT 0,
    sent_at DATETIME DEFAULT GETDATE(),
    FOREIGN KEY (recipient_id) REFERENCES users(user_id)
);
GO

-- ==================== AUDIT LOGS ====================
CREATE TABLE audit_logs (
    log_id INT IDENTITY(1,1) PRIMARY KEY,
    user_id INT,
    action_type NVARCHAR(50),
    affected_entity NVARCHAR(50),
    timestamp DATETIME DEFAULT GETDATE(),
    FOREIGN KEY (user_id) REFERENCES users(user_id)
);
GO

-- ==================== DUMMY DATA ====================
-- Admin
INSERT INTO users (full_name, email, password, role) 
VALUES ('Dr. Ahmed Raza', 'admin@planora.edu', 'admin123', 'ADMIN');

-- Presidents
INSERT INTO users (full_name, email, password, role) 
VALUES 
('Ali Hassan', 'ali@nu.edu.pk', 'pass123', 'PRESIDENT'),
('Sara Ahmed', 'sara@nu.edu.pk', 'pass123', 'PRESIDENT');

-- Mentors
INSERT INTO users (full_name, email, password, role) 
VALUES 
('Dr. Sana Khan', 'sana@nu.edu.pk', 'mentor123', 'MENTOR'),
('Dr. Omer Shah', 'omer@nu.edu.pk', 'mentor123', 'MENTOR');

-- Societies (Pending)
INSERT INTO societies (society_name, description, status)
VALUES 
('CS Society', 'Computer Science society', 'PENDING'),
('Literary Club', 'Literature enthusiasts', 'PENDING'),
('Sports Club', 'University sports', 'PENDING');

-- Sample Resources
INSERT INTO resources (resource_name, resource_type, quantity, location, status)
VALUES 
('Main Auditorium', 'VENUE', 1, 'Main Building', 'AVAILABLE'),
('Projector', 'EQUIPMENT', 5, 'IT Office', 'AVAILABLE'),
('Sound System', 'EQUIPMENT', 3, 'IT Office', 'AVAILABLE');