CREATE TABLE IF NOT EXISTS trip_mail_reminders (
  trip_id CHAR(36) NOT NULL,
  pickup_epoch BIGINT NOT NULL,
  PRIMARY KEY (trip_id, pickup_epoch)
);
