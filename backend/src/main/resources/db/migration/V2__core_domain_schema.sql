-- Phase 2: core domain schema.
-- All timestamps are stored in UTC (the application sets hibernate.jdbc.time_zone=UTC).
-- Money columns are DECIMAL(12,2); the currency is handled in application code (see docs).
-- Enum-valued columns are plain VARCHAR; values are validated by the Java enums.

CREATE TABLE users (
    id                      BIGINT       NOT NULL AUTO_INCREMENT,
    email                   VARCHAR(255) NOT NULL,
    password_hash           VARCHAR(255) NOT NULL,
    full_name               VARCHAR(150) NOT NULL,
    travel_preferences_json TEXT         NULL,
    created_at              TIMESTAMP    NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_users_email UNIQUE (email)
) ENGINE = InnoDB;

CREATE TABLE trips (
    id                 BIGINT        NOT NULL AUTO_INCREMENT,
    user_id            BIGINT        NOT NULL,
    title              VARCHAR(200)  NOT NULL,
    destination_name   VARCHAR(150)  NOT NULL,
    destination_country VARCHAR(100) NULL,
    start_date         DATE          NOT NULL,
    end_date           DATE          NOT NULL,
    traveler_count     INT           NOT NULL,
    travel_mode        VARCHAR(50)   NOT NULL,
    accommodation_tier VARCHAR(50)   NOT NULL,
    budget_tier        VARCHAR(30)   NOT NULL,
    total_budget_cap   DECIMAL(12,2) NULL,
    status             VARCHAR(30)   NOT NULL,
    created_at         TIMESTAMP     NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_trips_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT chk_trips_dates CHECK (end_date >= start_date),
    CONSTRAINT chk_trips_travelers CHECK (traveler_count > 0),
    CONSTRAINT chk_trips_budget_cap CHECK (total_budget_cap IS NULL OR total_budget_cap >= 0)
) ENGINE = InnoDB;

CREATE INDEX idx_trips_user_id ON trips (user_id);
CREATE INDEX idx_trips_user_status ON trips (user_id, status);

CREATE TABLE budget_items (
    id             BIGINT        NOT NULL AUTO_INCREMENT,
    trip_id        BIGINT        NOT NULL,
    category       VARCHAR(50)   NOT NULL,
    planned_amount DECIMAL(12,2) NOT NULL,
    actual_amount  DECIMAL(12,2) NOT NULL DEFAULT 0.00,
    notes          VARCHAR(255)  NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_budget_items_trip FOREIGN KEY (trip_id) REFERENCES trips (id) ON DELETE CASCADE,
    CONSTRAINT chk_budget_items_amounts CHECK (planned_amount >= 0 AND actual_amount >= 0)
) ENGINE = InnoDB;

CREATE INDEX idx_budget_items_trip_category ON budget_items (trip_id, category);

CREATE TABLE tasks (
    id                  BIGINT        NOT NULL AUTO_INCREMENT,
    trip_id             BIGINT        NOT NULL,
    title               VARCHAR(200)  NOT NULL,
    description         TEXT          NULL,
    task_type           VARCHAR(50)   NOT NULL,
    priority            VARCHAR(20)   NOT NULL,
    status              VARCHAR(30)   NOT NULL,
    deadline            DATE          NOT NULL,
    estimated_lead_days INT           NOT NULL DEFAULT 1,
    estimated_cost      DECIMAL(12,2) NOT NULL DEFAULT 0.00,
    mandatory           BOOLEAN       NOT NULL DEFAULT TRUE,
    completed_at        TIMESTAMP     NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_tasks_trip FOREIGN KEY (trip_id) REFERENCES trips (id) ON DELETE CASCADE,
    CONSTRAINT chk_tasks_lead_days CHECK (estimated_lead_days >= 0),
    CONSTRAINT chk_tasks_cost CHECK (estimated_cost >= 0)
) ENGINE = InnoDB;

CREATE INDEX idx_tasks_trip_status ON tasks (trip_id, status);
CREATE INDEX idx_tasks_trip_deadline ON tasks (trip_id, deadline);

-- No CHECK on the two task columns: MySQL forbids CHECK constraints on columns that carry
-- foreign keys with referential actions. The self-loop / cycle rule is enforced in
-- TaskDependencyGraphService before an edge is saved.
CREATE TABLE task_dependencies (
    id                   BIGINT NOT NULL AUTO_INCREMENT,
    trip_id              BIGINT NOT NULL,
    prerequisite_task_id BIGINT NOT NULL,
    dependent_task_id    BIGINT NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_task_dep_trip FOREIGN KEY (trip_id) REFERENCES trips (id) ON DELETE CASCADE,
    CONSTRAINT fk_task_dep_prerequisite FOREIGN KEY (prerequisite_task_id) REFERENCES tasks (id) ON DELETE CASCADE,
    CONSTRAINT fk_task_dep_dependent FOREIGN KEY (dependent_task_id) REFERENCES tasks (id) ON DELETE CASCADE,
    UNIQUE KEY uk_task_dep (prerequisite_task_id, dependent_task_id)
) ENGINE = InnoDB;

CREATE INDEX idx_task_dep_trip ON task_dependencies (trip_id);
CREATE INDEX idx_task_dep_dependent ON task_dependencies (dependent_task_id);
