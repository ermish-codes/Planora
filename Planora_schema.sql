USE [master]
GO
/****** Object:  Database [Planora]    Script Date: 24-Apr-26 12:00:08 AM ******/
CREATE DATABASE [Planora]
 CONTAINMENT = NONE
 ON  PRIMARY
( NAME = N'Planora', FILENAME = N'C:\Program Files\Microsoft SQL Server\MSSQL17.MSSQLSERVER\MSSQL\DATA\Planora.mdf' , SIZE = 8192KB , MAXSIZE = UNLIMITED, FILEGROWTH = 65536KB )
 LOG ON
( NAME = N'Planora_log', FILENAME = N'C:\Program Files\Microsoft SQL Server\MSSQL17.MSSQLSERVER\MSSQL\DATA\Planora_log.ldf' , SIZE = 8192KB , MAXSIZE = 2048GB , FILEGROWTH = 65536KB )
 WITH CATALOG_COLLATION = DATABASE_DEFAULT, LEDGER = OFF
GO
ALTER DATABASE [Planora] SET COMPATIBILITY_LEVEL = 170
GO
IF (1 = FULLTEXTSERVICEPROPERTY('IsFullTextInstalled'))
begin
EXEC [Planora].[dbo].[sp_fulltext_database] @action = 'enable'
end
GO
ALTER DATABASE [Planora] SET ANSI_NULL_DEFAULT OFF
GO
ALTER DATABASE [Planora] SET ANSI_NULLS OFF
GO
ALTER DATABASE [Planora] SET ANSI_PADDING OFF
GO
ALTER DATABASE [Planora] SET ANSI_WARNINGS OFF
GO
ALTER DATABASE [Planora] SET ARITHABORT OFF
GO
ALTER DATABASE [Planora] SET AUTO_CLOSE OFF
GO
ALTER DATABASE [Planora] SET AUTO_SHRINK OFF
GO
ALTER DATABASE [Planora] SET AUTO_UPDATE_STATISTICS ON
GO
ALTER DATABASE [Planora] SET CURSOR_CLOSE_ON_COMMIT OFF
GO
ALTER DATABASE [Planora] SET CURSOR_DEFAULT  GLOBAL
GO
ALTER DATABASE [Planora] SET CONCAT_NULL_YIELDS_NULL OFF
GO
ALTER DATABASE [Planora] SET NUMERIC_ROUNDABORT OFF
GO
ALTER DATABASE [Planora] SET QUOTED_IDENTIFIER OFF
GO
ALTER DATABASE [Planora] SET RECURSIVE_TRIGGERS OFF
GO
ALTER DATABASE [Planora] SET  ENABLE_BROKER
GO
ALTER DATABASE [Planora] SET AUTO_UPDATE_STATISTICS_ASYNC OFF
GO
ALTER DATABASE [Planora] SET DATE_CORRELATION_OPTIMIZATION OFF
GO
ALTER DATABASE [Planora] SET TRUSTWORTHY OFF
GO
ALTER DATABASE [Planora] SET ALLOW_SNAPSHOT_ISOLATION OFF
GO
ALTER DATABASE [Planora] SET PARAMETERIZATION SIMPLE
GO
ALTER DATABASE [Planora] SET READ_COMMITTED_SNAPSHOT OFF
GO
ALTER DATABASE [Planora] SET HONOR_BROKER_PRIORITY OFF
GO
ALTER DATABASE [Planora] SET RECOVERY FULL
GO
ALTER DATABASE [Planora] SET  MULTI_USER
GO
ALTER DATABASE [Planora] SET PAGE_VERIFY CHECKSUM
GO
ALTER DATABASE [Planora] SET DB_CHAINING OFF
GO
ALTER DATABASE [Planora] SET FILESTREAM( NON_TRANSACTED_ACCESS = OFF )
GO
ALTER DATABASE [Planora] SET TARGET_RECOVERY_TIME = 60 SECONDS
GO
ALTER DATABASE [Planora] SET DELAYED_DURABILITY = DISABLED
GO
ALTER DATABASE [Planora] SET OPTIMIZED_LOCKING = OFF
GO
ALTER DATABASE [Planora] SET ACCELERATED_DATABASE_RECOVERY = OFF
GO
ALTER DATABASE [Planora] SET QUERY_STORE = ON
GO
ALTER DATABASE [Planora] SET QUERY_STORE (OPERATION_MODE = READ_WRITE, CLEANUP_POLICY = (STALE_QUERY_THRESHOLD_DAYS = 30), DATA_FLUSH_INTERVAL_SECONDS = 900, INTERVAL_LENGTH_MINUTES = 60, MAX_STORAGE_SIZE_MB = 1000, QUERY_CAPTURE_MODE = AUTO, SIZE_BASED_CLEANUP_MODE = AUTO, MAX_PLANS_PER_QUERY = 200, WAIT_STATS_CAPTURE_MODE = ON)
GO
USE [Planora]
GO
/****** Object:  User [planora_user]    Script Date: 24-Apr-26 12:00:08 AM ******/
CREATE USER [planora_user] FOR LOGIN [planora_user] WITH DEFAULT_SCHEMA=[dbo]
GO
ALTER ROLE [db_owner] ADD MEMBER [planora_user]
GO
/****** Object:  UserDefinedFunction [dbo].[fn_CanBookResource]    Script Date: 24-Apr-26 12:00:08 AM ******/
SET ANSI_NULLS ON
GO
SET QUOTED_IDENTIFIER ON
GO

CREATE FUNCTION [dbo].[fn_CanBookResource](
    @resource_id  INT,
    @proposal_id  INT,
    @booking_date DATE,
    @start_time   TIME,
    @end_time     TIME,
    @max_hours    DECIMAL(10,2)  -- NULL = no limit
)
RETURNS INT
AS
BEGIN
    -- Check 1: Availability (no overlap)
    DECLARE @available INT;
SELECT @available = dbo.fn_GetAvailableQuantity(
        @resource_id, @booking_date, @start_time, @end_time, NULL
                    );

IF @available <= 0
        RETURN 0;

    -- Check 2: Daily hour limit
    IF @max_hours IS NOT NULL
BEGIN
        DECLARE @already_booked_hours DECIMAL(10,2);
SELECT @already_booked_hours = dbo.fn_GetTotalBookedHoursForProposal(
        @proposal_id, @resource_id, @booking_date
                               );

DECLARE @new_booking_hours DECIMAL(10,2);
        SET @new_booking_hours = DATEDIFF(MINUTE, @start_time, @end_time) / 60.0;

        IF (@already_booked_hours + @new_booking_hours) > @max_hours
            RETURN 0;
END

RETURN 1;
END;
GO
/****** Object:  UserDefinedFunction [dbo].[fn_GetAvailableQuantity]    Script Date: 24-Apr-26 12:00:08 AM ******/
SET ANSI_NULLS ON
GO
SET QUOTED_IDENTIFIER ON
GO
CREATE FUNCTION [dbo].[fn_GetAvailableQuantity](
    @resource_id  INT,
    @booking_date DATE,
    @start_time   TIME,
    @end_time     TIME,
    @exclude_booking_id INT = NULL
)
RETURNS INT
AS
BEGIN
    DECLARE @total_qty  INT;
    DECLARE @booked_qty INT;
SELECT @total_qty = quantity FROM resources WHERE resource_id = @resource_id;
SELECT @booked_qty = COUNT(*)
FROM resource_bookings
WHERE resource_id    = @resource_id
  AND booking_date   = @booking_date
  AND status        IN ('CONFIRMED', 'TENTATIVE')
  AND (@exclude_booking_id IS NULL OR booking_id <> @exclude_booking_id)
  AND start_time     < @end_time
  AND end_time       > @start_time;
RETURN @total_qty - @booked_qty;
END;
GO
/****** Object:  UserDefinedFunction [dbo].[fn_GetTotalBookedHoursForProposal]    Script Date: 24-Apr-26 12:00:08 AM ******/
SET ANSI_NULLS ON
GO
SET QUOTED_IDENTIFIER ON
GO

CREATE FUNCTION [dbo].[fn_GetTotalBookedHoursForProposal](
    @proposal_id  INT,
    @resource_id  INT,
    @booking_date DATE
)
RETURNS DECIMAL(10,2)
AS
BEGIN
    DECLARE @total_minutes INT;

SELECT @total_minutes = SUM(
        DATEDIFF(MINUTE, start_time, end_time)
                        )
FROM resource_bookings
WHERE proposal_id = @proposal_id
  AND resource_id = @resource_id
  AND booking_date = @booking_date
  AND status IN ('CONFIRMED', 'TENTATIVE');

RETURN ISNULL(@total_minutes, 0) / 60.0;
END;
GO
/****** Object:  Table [dbo].[resource_bookings]    Script Date: 24-Apr-26 12:00:08 AM ******/
SET ANSI_NULLS ON
GO
SET QUOTED_IDENTIFIER ON
GO
CREATE TABLE [dbo].[resource_bookings](
    [booking_id] [int] IDENTITY(1,1) NOT NULL,
    [resource_id] [int] NOT NULL,
    [proposal_id] [int] NULL,
    [booking_date] [date] NOT NULL,
    [start_time] [time](7) NOT NULL,
    [end_time] [time](7) NOT NULL,
    [status] [varchar](20) NULL,
    [submitted_by] [int] NULL,
    PRIMARY KEY CLUSTERED
(
[booking_id] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, IGNORE_DUP_KEY = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON, OPTIMIZE_FOR_SEQUENTIAL_KEY = OFF) ON [PRIMARY]
    ) ON [PRIMARY]
    GO
/****** Object:  Table [dbo].[societies]    Script Date: 24-Apr-26 12:00:09 AM ******/
    SET ANSI_NULLS ON
    GO
    SET QUOTED_IDENTIFIER ON
    GO
CREATE TABLE [dbo].[societies](
    [society_id] [int] IDENTITY(1,1) NOT NULL,
    [society_name] [nvarchar](100) NOT NULL,
    [description] [nvarchar](max) NULL,
    [president_id] [int] NULL,
    [mentor_id] [int] NULL,
    [status] [nvarchar](20) NULL,
    [allocated_budget] [decimal](10, 2) NULL,
    [freeze_count] [int] NULL,
    [overrun_count] [int] NULL,
    [created_at] [datetime] NULL,
    [updated_at] [datetime] NULL,
    PRIMARY KEY CLUSTERED
(
[society_id] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, IGNORE_DUP_KEY = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON, OPTIMIZE_FOR_SEQUENTIAL_KEY = OFF) ON [PRIMARY]
    ) ON [PRIMARY] TEXTIMAGE_ON [PRIMARY]
    GO
/****** Object:  Table [dbo].[event_proposals]    Script Date: 24-Apr-26 12:00:09 AM ******/
    SET ANSI_NULLS ON
    GO
    SET QUOTED_IDENTIFIER ON
    GO
CREATE TABLE [dbo].[event_proposals](
    [proposal_id] [int] IDENTITY(1,1) NOT NULL,
    [society_id] [int] NOT NULL,
    [event_name] [nvarchar](100) NOT NULL,
    [objectives] [nvarchar](max) NULL,
    [proposed_date] [date] NULL,
    [proposed_start_time] [time](7) NULL,
    [proposed_end_time] [time](7) NULL,
    [venue] [nvarchar](100) NULL,
    [estimated_budget] [decimal](10, 2) NULL,
    [status] [nvarchar](30) NULL,
    [mentor_feedback] [nvarchar](max) NULL,
    [admin_decision] [nvarchar](max) NULL,
    [rejection_reason] [nvarchar](max) NULL,
    [cancellation_reason] [nvarchar](max) NULL,
    [version_number] [int] NULL,
    [original_proposal_id] [int] NULL,
    [submitted_by] [int] NULL,
    [submitted_at] [datetime] NULL,
    [updated_at] [datetime] NULL,
    [end_date] [date] NULL,
    PRIMARY KEY CLUSTERED
(
[proposal_id] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, IGNORE_DUP_KEY = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON, OPTIMIZE_FOR_SEQUENTIAL_KEY = OFF) ON [PRIMARY]
    ) ON [PRIMARY] TEXTIMAGE_ON [PRIMARY]
    GO
/****** Object:  UserDefinedFunction [dbo].[fn_GetBookedSlots]    Script Date: 24-Apr-26 12:00:09 AM ******/
    SET ANSI_NULLS ON
    GO
    SET QUOTED_IDENTIFIER ON
    GO
CREATE FUNCTION [dbo].[fn_GetBookedSlots](
    @resource_id  INT,
    @booking_date DATE
)
RETURNS TABLE
AS
RETURN
(
    SELECT rb.booking_id, rb.start_time, rb.end_time, rb.status,
           ep.event_name, s.society_name
    FROM resource_bookings rb
    LEFT JOIN event_proposals ep ON rb.proposal_id = ep.proposal_id
    LEFT JOIN societies        s  ON ep.society_id  = s.society_id
    WHERE rb.resource_id  = @resource_id
      AND rb.booking_date = @booking_date
      AND rb.status      IN ('CONFIRMED', 'TENTATIVE')
);
GO
/****** Object:  Table [dbo].[approval_rules]    Script Date: 24-Apr-26 12:00:09 AM ******/
SET ANSI_NULLS ON
GO
SET QUOTED_IDENTIFIER ON
GO
CREATE TABLE [dbo].[approval_rules](
    [rule_id] [int] IDENTITY(1,1) NOT NULL,
    [rule_category] [nvarchar](50) NULL,
    [rule_name] [nvarchar](100) NOT NULL,
    [threshold_value] [decimal](10, 2) NULL,
    [deadline_days] [int] NULL,
    [flag_condition_type] [nvarchar](50) NULL,
    [flag_threshold] [int] NULL,
    [is_active] [bit] NULL,
    [version] [int] NULL,
    [created_by] [int] NULL,
    [created_at] [datetime] NULL,
    PRIMARY KEY CLUSTERED
(
[rule_id] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, IGNORE_DUP_KEY = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON, OPTIMIZE_FOR_SEQUENTIAL_KEY = OFF) ON [PRIMARY]
    ) ON [PRIMARY]
    GO
/****** Object:  Table [dbo].[audit_logs]    Script Date: 24-Apr-26 12:00:09 AM ******/
    SET ANSI_NULLS ON
    GO
    SET QUOTED_IDENTIFIER ON
    GO
CREATE TABLE [dbo].[audit_logs](
    [log_id] [int] IDENTITY(1,1) NOT NULL,
    [user_id] [int] NULL,
    [user_role] [nvarchar](20) NULL,
    [action_type] [nvarchar](50) NULL,
    [affected_entity] [nvarchar](50) NULL,
    [affected_entity_id] [int] NULL,
    [old_value] [nvarchar](max) NULL,
    [new_value] [nvarchar](max) NULL,
    [ip_address] [nvarchar](50) NULL,
    [timestamp] [datetime] NULL,
    PRIMARY KEY CLUSTERED
(
[log_id] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, IGNORE_DUP_KEY = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON, OPTIMIZE_FOR_SEQUENTIAL_KEY = OFF) ON [PRIMARY]
    ) ON [PRIMARY] TEXTIMAGE_ON [PRIMARY]
    GO
/****** Object:  Table [dbo].[budget_allocations]    Script Date: 24-Apr-26 12:00:09 AM ******/
    SET ANSI_NULLS ON
    GO
    SET QUOTED_IDENTIFIER ON
    GO
CREATE TABLE [dbo].[budget_allocations](
    [allocation_id] [int] IDENTITY(1,1) NOT NULL,
    [proposal_id] [int] NOT NULL,
    [society_id] [int] NOT NULL,
    [allocated_amount] [decimal](10, 2) NOT NULL,
    [approved_by] [int] NULL,
    [approved_at] [datetime] NULL,
    [notes] [nvarchar](max) NULL,
    PRIMARY KEY CLUSTERED
(
[allocation_id] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, IGNORE_DUP_KEY = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON, OPTIMIZE_FOR_SEQUENTIAL_KEY = OFF) ON [PRIMARY]
    ) ON [PRIMARY] TEXTIMAGE_ON [PRIMARY]
    GO
/****** Object:  Table [dbo].[budget_revisions]    Script Date: 24-Apr-26 12:00:09 AM ******/
    SET ANSI_NULLS ON
    GO
    SET QUOTED_IDENTIFIER ON
    GO
CREATE TABLE [dbo].[budget_revisions](
    [revision_id] [int] IDENTITY(1,1) NOT NULL,
    [proposal_id] [int] NOT NULL,
    [original_budget] [decimal](10, 2) NULL,
    [revised_budget] [decimal](10, 2) NOT NULL,
    [justification] [nvarchar](max) NULL,
    [status] [nvarchar](20) NULL,
    [requested_by] [int] NULL,
    [requested_at] [datetime] NULL,
    [reviewed_by] [int] NULL,
    [reviewed_at] [datetime] NULL,
    PRIMARY KEY CLUSTERED
(
[revision_id] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, IGNORE_DUP_KEY = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON, OPTIMIZE_FOR_SEQUENTIAL_KEY = OFF) ON [PRIMARY]
    ) ON [PRIMARY] TEXTIMAGE_ON [PRIMARY]
    GO
/****** Object:  Table [dbo].[expenses]    Script Date: 24-Apr-26 12:00:09 AM ******/
    SET ANSI_NULLS ON
    GO
    SET QUOTED_IDENTIFIER ON
    GO
CREATE TABLE [dbo].[expenses](
    [expense_id] [int] IDENTITY(1,1) NOT NULL,
    [proposal_id] [int] NOT NULL,
    [society_id] [int] NOT NULL,
    [total_actual_amount] [decimal](10, 2) NULL,
    [expense_breakdown] [nvarchar](max) NULL,
    [receipt_path] [nvarchar](500) NULL,
    [approved_budget] [decimal](10, 2) NULL,
    [overrun_amount] [decimal](10, 2) NULL,
    [overrun_percentage] [decimal](5, 2) NULL,
    [is_overrun] [bit] NULL,
    [is_flagged] [bit] NULL,
    [submitted_by] [int] NULL,
    [submitted_at] [datetime] NULL,
    [verified_by] [int] NULL,
    [verified_at] [datetime] NULL,
    PRIMARY KEY CLUSTERED
(
[expense_id] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, IGNORE_DUP_KEY = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON, OPTIMIZE_FOR_SEQUENTIAL_KEY = OFF) ON [PRIMARY]
    ) ON [PRIMARY] TEXTIMAGE_ON [PRIMARY]
    GO
/****** Object:  Table [dbo].[freeze_records]    Script Date: 24-Apr-26 12:00:09 AM ******/
    SET ANSI_NULLS ON
    GO
    SET QUOTED_IDENTIFIER ON
    GO
CREATE TABLE [dbo].[freeze_records](
    [freeze_id] [int] IDENTITY(1,1) NOT NULL,
    [entity_type] [nvarchar](20) NULL,
    [entity_id] [int] NOT NULL,
    [freeze_reason] [nvarchar](max) NULL,
    [frozen_by] [int] NULL,
    [frozen_at] [datetime] NULL,
    [unfrozen_by] [int] NULL,
    [unfrozen_at] [datetime] NULL,
    PRIMARY KEY CLUSTERED
(
[freeze_id] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, IGNORE_DUP_KEY = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON, OPTIMIZE_FOR_SEQUENTIAL_KEY = OFF) ON [PRIMARY]
    ) ON [PRIMARY] TEXTIMAGE_ON [PRIMARY]
    GO
/****** Object:  Table [dbo].[notifications]    Script Date: 24-Apr-26 12:00:09 AM ******/
    SET ANSI_NULLS ON
    GO
    SET QUOTED_IDENTIFIER ON
    GO
CREATE TABLE [dbo].[notifications](
    [notification_id] [int] IDENTITY(1,1) NOT NULL,
    [recipient_id] [int] NOT NULL,
    [recipient_role] [nvarchar](20) NULL,
    [event_type] [nvarchar](50) NULL,
    [message] [nvarchar](max) NULL,
    [is_read] [bit] NULL,
    [sent_at] [datetime] NULL,
    [read_at] [datetime] NULL,
    PRIMARY KEY CLUSTERED
(
[notification_id] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, IGNORE_DUP_KEY = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON, OPTIMIZE_FOR_SEQUENTIAL_KEY = OFF) ON [PRIMARY]
    ) ON [PRIMARY] TEXTIMAGE_ON [PRIMARY]
    GO
/****** Object:  Table [dbo].[reports]    Script Date: 24-Apr-26 12:00:09 AM ******/
    SET ANSI_NULLS ON
    GO
    SET QUOTED_IDENTIFIER ON
    GO
CREATE TABLE [dbo].[reports](
    [report_id] [int] IDENTITY(1,1) NOT NULL,
    [report_type] [nvarchar](50) NULL,
    [filters] [nvarchar](max) NULL,
    [generated_by] [int] NULL,
    [generated_at] [datetime] NULL,
    [export_format] [nvarchar](10) NULL,
    PRIMARY KEY CLUSTERED
(
[report_id] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, IGNORE_DUP_KEY = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON, OPTIMIZE_FOR_SEQUENTIAL_KEY = OFF) ON [PRIMARY]
    ) ON [PRIMARY] TEXTIMAGE_ON [PRIMARY]
    GO
/****** Object:  Table [dbo].[resource_allocations]    Script Date: 24-Apr-26 12:00:09 AM ******/
    SET ANSI_NULLS ON
    GO
    SET QUOTED_IDENTIFIER ON
    GO
CREATE TABLE [dbo].[resource_allocations](
    [allocation_id] [int] IDENTITY(1,1) NOT NULL,
    [proposal_id] [int] NOT NULL,
    [resource_id] [int] NOT NULL,
    [quantity_allocated] [int] NULL,
    [start_datetime] [datetime] NULL,
    [end_datetime] [datetime] NULL,
    [status] [nvarchar](20) NULL,
    [allocated_by] [int] NULL,
    [allocated_at] [datetime] NULL,
    [released_at] [datetime] NULL,
    PRIMARY KEY CLUSTERED
(
[allocation_id] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, IGNORE_DUP_KEY = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON, OPTIMIZE_FOR_SEQUENTIAL_KEY = OFF) ON [PRIMARY]
    ) ON [PRIMARY]
    GO
/****** Object:  Table [dbo].[resources]    Script Date: 24-Apr-26 12:00:09 AM ******/
    SET ANSI_NULLS ON
    GO
    SET QUOTED_IDENTIFIER ON
    GO
CREATE TABLE [dbo].[resources](
    [resource_id] [int] IDENTITY(1,1) NOT NULL,
    [resource_name] [nvarchar](100) NOT NULL,
    [resource_type] [nvarchar](30) NULL,
    [quantity] [int] NULL,
    [location] [nvarchar](100) NULL,
    [status] [nvarchar](20) NULL,
    [created_by] [int] NULL,
    [created_at] [datetime] NULL,
    [updated_at] [datetime] NULL,
    PRIMARY KEY CLUSTERED
(
[resource_id] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, IGNORE_DUP_KEY = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON, OPTIMIZE_FOR_SEQUENTIAL_KEY = OFF) ON [PRIMARY]
    ) ON [PRIMARY]
    GO
/****** Object:  Table [dbo].[users]    Script Date: 24-Apr-26 12:00:09 AM ******/
    SET ANSI_NULLS ON
    GO
    SET QUOTED_IDENTIFIER ON
    GO
CREATE TABLE [dbo].[users](
    [user_id] [int] IDENTITY(1,1) NOT NULL,
    [full_name] [nvarchar](100) NOT NULL,
    [email] [nvarchar](100) NOT NULL,
    [phone_number] [nvarchar](20) NULL,
    [password] [nvarchar](255) NOT NULL,
    [role] [nvarchar](20) NULL,
    [is_active] [bit] NULL,
    [created_date] [datetime] NULL,
    [last_login_date] [datetime] NULL,
    PRIMARY KEY CLUSTERED
(
[user_id] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, IGNORE_DUP_KEY = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON, OPTIMIZE_FOR_SEQUENTIAL_KEY = OFF) ON [PRIMARY],
    UNIQUE NONCLUSTERED
(
[email] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, IGNORE_DUP_KEY = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON, OPTIMIZE_FOR_SEQUENTIAL_KEY = OFF) ON [PRIMARY]
    ) ON [PRIMARY]
    GO
ALTER TABLE [dbo].[approval_rules] ADD  DEFAULT ((1)) FOR [is_active]
    GO
ALTER TABLE [dbo].[approval_rules] ADD  DEFAULT ((1)) FOR [version]
    GO
ALTER TABLE [dbo].[approval_rules] ADD  DEFAULT (getdate()) FOR [created_at]
    GO
ALTER TABLE [dbo].[audit_logs] ADD  DEFAULT (getdate()) FOR [timestamp]
    GO
ALTER TABLE [dbo].[budget_allocations] ADD  DEFAULT (getdate()) FOR [approved_at]
    GO
ALTER TABLE [dbo].[budget_revisions] ADD  DEFAULT ('PENDING') FOR [status]
    GO
ALTER TABLE [dbo].[budget_revisions] ADD  DEFAULT (getdate()) FOR [requested_at]
    GO
ALTER TABLE [dbo].[event_proposals] ADD  DEFAULT ('DRAFT') FOR [status]
    GO
ALTER TABLE [dbo].[event_proposals] ADD  DEFAULT ((1)) FOR [version_number]
    GO
ALTER TABLE [dbo].[event_proposals] ADD  DEFAULT (getdate()) FOR [submitted_at]
    GO
ALTER TABLE [dbo].[expenses] ADD  DEFAULT ((0)) FOR [is_overrun]
    GO
ALTER TABLE [dbo].[expenses] ADD  DEFAULT ((0)) FOR [is_flagged]
    GO
ALTER TABLE [dbo].[expenses] ADD  DEFAULT (getdate()) FOR [submitted_at]
    GO
ALTER TABLE [dbo].[freeze_records] ADD  DEFAULT (getdate()) FOR [frozen_at]
    GO
ALTER TABLE [dbo].[notifications] ADD  DEFAULT ((0)) FOR [is_read]
    GO
ALTER TABLE [dbo].[notifications] ADD  DEFAULT (getdate()) FOR [sent_at]
    GO
ALTER TABLE [dbo].[reports] ADD  DEFAULT (getdate()) FOR [generated_at]
    GO
ALTER TABLE [dbo].[resource_allocations] ADD  DEFAULT ((1)) FOR [quantity_allocated]
    GO
ALTER TABLE [dbo].[resource_allocations] ADD  DEFAULT ('TENTATIVE') FOR [status]
    GO
ALTER TABLE [dbo].[resource_allocations] ADD  DEFAULT (getdate()) FOR [allocated_at]
    GO
ALTER TABLE [dbo].[resource_bookings] ADD  DEFAULT ('CONFIRMED') FOR [status]
    GO
ALTER TABLE [dbo].[resources] ADD  DEFAULT ((1)) FOR [quantity]
    GO
ALTER TABLE [dbo].[resources] ADD  DEFAULT ('AVAILABLE') FOR [status]
    GO
ALTER TABLE [dbo].[resources] ADD  DEFAULT (getdate()) FOR [created_at]
    GO
ALTER TABLE [dbo].[societies] ADD  DEFAULT ('PENDING') FOR [status]
    GO
ALTER TABLE [dbo].[societies] ADD  DEFAULT ((0)) FOR [allocated_budget]
    GO
ALTER TABLE [dbo].[societies] ADD  DEFAULT ((0)) FOR [freeze_count]
    GO
ALTER TABLE [dbo].[societies] ADD  DEFAULT ((0)) FOR [overrun_count]
    GO
ALTER TABLE [dbo].[societies] ADD  DEFAULT (getdate()) FOR [created_at]
    GO
ALTER TABLE [dbo].[users] ADD  DEFAULT ((1)) FOR [is_active]
    GO
ALTER TABLE [dbo].[users] ADD  DEFAULT (getdate()) FOR [created_date]
    GO
ALTER TABLE [dbo].[approval_rules]  WITH CHECK ADD FOREIGN KEY([created_by])
    REFERENCES [dbo].[users] ([user_id])
    GO
ALTER TABLE [dbo].[audit_logs]  WITH CHECK ADD FOREIGN KEY([user_id])
    REFERENCES [dbo].[users] ([user_id])
    GO
ALTER TABLE [dbo].[budget_allocations]  WITH CHECK ADD FOREIGN KEY([approved_by])
    REFERENCES [dbo].[users] ([user_id])
    GO
ALTER TABLE [dbo].[budget_allocations]  WITH CHECK ADD FOREIGN KEY([proposal_id])
    REFERENCES [dbo].[event_proposals] ([proposal_id])
    GO
ALTER TABLE [dbo].[budget_allocations]  WITH CHECK ADD FOREIGN KEY([society_id])
    REFERENCES [dbo].[societies] ([society_id])
    GO
ALTER TABLE [dbo].[budget_revisions]  WITH CHECK ADD FOREIGN KEY([proposal_id])
    REFERENCES [dbo].[event_proposals] ([proposal_id])
    GO
ALTER TABLE [dbo].[budget_revisions]  WITH CHECK ADD FOREIGN KEY([requested_by])
    REFERENCES [dbo].[users] ([user_id])
    GO
ALTER TABLE [dbo].[budget_revisions]  WITH CHECK ADD FOREIGN KEY([reviewed_by])
    REFERENCES [dbo].[users] ([user_id])
    GO
ALTER TABLE [dbo].[event_proposals]  WITH CHECK ADD FOREIGN KEY([original_proposal_id])
    REFERENCES [dbo].[event_proposals] ([proposal_id])
    GO
ALTER TABLE [dbo].[event_proposals]  WITH CHECK ADD FOREIGN KEY([society_id])
    REFERENCES [dbo].[societies] ([society_id])
    GO
ALTER TABLE [dbo].[event_proposals]  WITH CHECK ADD FOREIGN KEY([submitted_by])
    REFERENCES [dbo].[users] ([user_id])
    GO
ALTER TABLE [dbo].[expenses]  WITH CHECK ADD FOREIGN KEY([proposal_id])
    REFERENCES [dbo].[event_proposals] ([proposal_id])
    GO
ALTER TABLE [dbo].[expenses]  WITH CHECK ADD FOREIGN KEY([society_id])
    REFERENCES [dbo].[societies] ([society_id])
    GO
ALTER TABLE [dbo].[expenses]  WITH CHECK ADD FOREIGN KEY([submitted_by])
    REFERENCES [dbo].[users] ([user_id])
    GO
ALTER TABLE [dbo].[expenses]  WITH CHECK ADD FOREIGN KEY([verified_by])
    REFERENCES [dbo].[users] ([user_id])
    GO
ALTER TABLE [dbo].[freeze_records]  WITH CHECK ADD FOREIGN KEY([frozen_by])
    REFERENCES [dbo].[users] ([user_id])
    GO
ALTER TABLE [dbo].[freeze_records]  WITH CHECK ADD FOREIGN KEY([unfrozen_by])
    REFERENCES [dbo].[users] ([user_id])
    GO
ALTER TABLE [dbo].[notifications]  WITH CHECK ADD FOREIGN KEY([recipient_id])
    REFERENCES [dbo].[users] ([user_id])
    GO
ALTER TABLE [dbo].[reports]  WITH CHECK ADD FOREIGN KEY([generated_by])
    REFERENCES [dbo].[users] ([user_id])
    GO
ALTER TABLE [dbo].[resource_allocations]  WITH CHECK ADD FOREIGN KEY([allocated_by])
    REFERENCES [dbo].[users] ([user_id])
    GO
ALTER TABLE [dbo].[resource_allocations]  WITH CHECK ADD FOREIGN KEY([proposal_id])
    REFERENCES [dbo].[event_proposals] ([proposal_id])
    GO
ALTER TABLE [dbo].[resource_allocations]  WITH CHECK ADD FOREIGN KEY([resource_id])
    REFERENCES [dbo].[resources] ([resource_id])
    GO
ALTER TABLE [dbo].[resource_bookings]  WITH CHECK ADD FOREIGN KEY([proposal_id])
    REFERENCES [dbo].[event_proposals] ([proposal_id])
    GO
ALTER TABLE [dbo].[resource_bookings]  WITH CHECK ADD FOREIGN KEY([resource_id])
    REFERENCES [dbo].[resources] ([resource_id])
    GO
ALTER TABLE [dbo].[resource_bookings]  WITH CHECK ADD  CONSTRAINT [FK_rb_submitted_by] FOREIGN KEY([submitted_by])
    REFERENCES [dbo].[users] ([user_id])
    GO
ALTER TABLE [dbo].[resource_bookings] CHECK CONSTRAINT [FK_rb_submitted_by]
    GO
ALTER TABLE [dbo].[resources]  WITH CHECK ADD FOREIGN KEY([created_by])
    REFERENCES [dbo].[users] ([user_id])
    GO
ALTER TABLE [dbo].[societies]  WITH CHECK ADD FOREIGN KEY([mentor_id])
    REFERENCES [dbo].[users] ([user_id])
    GO
ALTER TABLE [dbo].[societies]  WITH CHECK ADD FOREIGN KEY([president_id])
    REFERENCES [dbo].[users] ([user_id])
    GO
ALTER TABLE [dbo].[approval_rules]  WITH CHECK ADD CHECK  (([rule_category]='FLAG_CONDITION' OR [rule_category]='DEADLINE_WINDOW' OR [rule_category]='BUDGET_THRESHOLD'))
    GO
ALTER TABLE [dbo].[budget_revisions]  WITH CHECK ADD CHECK  (([status]='REJECTED' OR [status]='APPROVED' OR [status]='PENDING'))
    GO
ALTER TABLE [dbo].[event_proposals]  WITH CHECK ADD CHECK  (([status]='FROZEN' OR [status]='FLAGGED' OR [status]='COMPLETED' OR [status]='CANCELLED' OR [status]='REJECTED' OR [status]='APPROVED' OR [status]='BUDGET_REVISION_REQUESTED' OR [status]='RECOMMENDED' OR [status]='MODIFICATION_REQUESTED' OR [status]='PENDING_MENTOR_REVIEW' OR [status]='DRAFT'))
    GO
ALTER TABLE [dbo].[freeze_records]  WITH CHECK ADD CHECK  (([entity_type]='EVENT' OR [entity_type]='SOCIETY'))
    GO
ALTER TABLE [dbo].[resource_allocations]  WITH CHECK ADD CHECK  (([status]='RELEASED' OR [status]='CONFIRMED' OR [status]='TENTATIVE'))
    GO
ALTER TABLE [dbo].[resources]  WITH CHECK ADD CHECK  (([status]='MAINTENANCE' OR [status]='ALLOCATED' OR [status]='AVAILABLE'))
    GO
ALTER TABLE [dbo].[resources]  WITH CHECK ADD  CONSTRAINT [CK_resources_type] CHECK  (([resource_type]='CLASSROOM' OR [resource_type]='LAB' OR [resource_type]='STATIONARY' OR [resource_type]='FURNITURE' OR [resource_type]='EQUIPMENT' OR [resource_type]='VENUE'))
    GO
ALTER TABLE [dbo].[resources] CHECK CONSTRAINT [CK_resources_type]
    GO
ALTER TABLE [dbo].[societies]  WITH CHECK ADD CHECK  (([status]='FROZEN' OR [status]='INACTIVE' OR [status]='ACTIVE' OR [status]='PENDING'))
    GO
ALTER TABLE [dbo].[users]  WITH CHECK ADD CHECK  (([role]='MENTOR' OR [role]='PRESIDENT' OR [role]='ADMIN'))
    GO
/****** Object:  StoredProcedure [dbo].[sp_CheckAndInsertBooking]    Script Date: 24-Apr-26 12:00:09 AM ******/
    SET ANSI_NULLS ON
    GO
    SET QUOTED_IDENTIFIER ON
    GO
CREATE PROCEDURE [dbo].[sp_CheckAndInsertBooking]
    @resource_id   INT,
    @proposal_id   INT,
    @booking_date  DATE,
    @start_time    TIME,
    @end_time      TIME,
    @status        VARCHAR(20) = 'CONFIRMED',
    @submitted_by  INT         = NULL,
    @result_code   INT OUTPUT,
    @conflict_msg  NVARCHAR(500) OUTPUT,
    @new_booking_id INT OUTPUT
AS
BEGIN
    SET NOCOUNT ON;
BEGIN TRANSACTION;
    DECLARE @res_status NVARCHAR(20);
SELECT @res_status = status FROM resources WHERE resource_id = @resource_id;
IF @res_status = 'MAINTENANCE'
BEGIN
        SET @result_code    = 2;
        SET @conflict_msg   = N'Resource is under maintenance.';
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
         LEFT JOIN societies        s  ON ep.society_id  = s.society_id
WHERE rb.resource_id  = @resource_id
  AND rb.booking_date = @booking_date
  AND rb.status      IN ('CONFIRMED', 'TENTATIVE')
  AND rb.start_time   < @end_time
  AND rb.end_time     > @start_time;
SET @result_code  = 1;
        SET @conflict_msg = N'Resource fully booked by ' + @conflict_info;
        SET @new_booking_id = -1;
ROLLBACK;
RETURN;
END;
INSERT INTO resource_bookings (resource_id, proposal_id, booking_date, start_time, end_time, status, submitted_by)
VALUES (@resource_id, @proposal_id, @booking_date, @start_time, @end_time, @status, @submitted_by);
SET @new_booking_id = SCOPE_IDENTITY();
    SET @result_code    = 0;
    SET @conflict_msg   = N'';
COMMIT;
END;
GO
/****** Object:  StoredProcedure [dbo].[sp_ReleaseProposalBookings]    Script Date: 24-Apr-26 12:00:09 AM ******/
SET ANSI_NULLS ON
GO
SET QUOTED_IDENTIFIER ON
GO
CREATE PROCEDURE [dbo].[sp_ReleaseProposalBookings]
    @proposal_id   INT,
    @rows_released INT OUTPUT
AS
BEGIN
    SET NOCOUNT ON;
UPDATE resource_bookings
SET status = 'RELEASED'
WHERE proposal_id = @proposal_id AND status IN ('CONFIRMED', 'TENTATIVE');
SET @rows_released = @@ROWCOUNT;
END;
GO
USE [master]
GO
ALTER DATABASE [Planora] SET  READ_WRITE
GO
