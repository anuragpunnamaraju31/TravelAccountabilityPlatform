-- Phase 3: trip currency, notifications and post-trip feedback.
-- Timestamps are UTC. Enum-valued columns are plain VARCHAR validated by the Java enums.

-- ISO-4217 code. Existing rows get the default; the application always sets it explicitly.
ALTER TABLE trips ADD COLUMN currency_code VARCHAR(3) NOT NULL DEFAULT 'USD';

CREATE TABLE notifications (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    user_id       BIGINT       NOT NULL,
    trip_id       BIGINT       NULL,
    channel       VARCHAR(30)  NOT NULL,
    subject       VARCHAR(200) NOT NULL,
    body          TEXT         NOT NULL,
    status        VARCHAR(30)  NOT NULL,
    scheduled_for TIMESTAMP    NOT NULL,
    sent_at       TIMESTAMP    NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_notifications_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_notifications_trip FOREIGN KEY (trip_id) REFERENCES trips (id) ON DELETE CASCADE
) ENGINE = InnoDB;

CREATE INDEX idx_notifications_user_scheduled ON notifications (user_id, scheduled_for);
CREATE INDEX idx_notifications_trip ON notifications (trip_id);

CREATE TABLE trip_feedback (
    id                        BIGINT    NOT NULL AUTO_INCREMENT,
    trip_id                   BIGINT    NOT NULL,
    user_id                   BIGINT    NOT NULL,
    readiness_accuracy_rating INT       NOT NULL,
    usefulness_rating         INT       NOT NULL,
    comments                  TEXT      NULL,
    created_at                TIMESTAMP NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_trip_feedback_trip UNIQUE (trip_id),
    CONSTRAINT fk_trip_feedback_trip FOREIGN KEY (trip_id) REFERENCES trips (id) ON DELETE CASCADE,
    CONSTRAINT fk_trip_feedback_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT chk_trip_feedback_ratings CHECK (
        readiness_accuracy_rating BETWEEN 1 AND 5 AND usefulness_rating BETWEEN 1 AND 5)
) ENGINE = InnoDB;

CREATE INDEX idx_trip_feedback_user ON trip_feedback (user_id);
