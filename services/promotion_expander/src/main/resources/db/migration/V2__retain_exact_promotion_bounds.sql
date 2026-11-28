ALTER TABLE expander_tracker ADD COLUMN valid_start_time TIMESTAMPTZ;
ALTER TABLE expander_tracker ADD COLUMN valid_end_time TIMESTAMPTZ;
UPDATE expander_tracker SET
    valid_start_time = valid_start_date::timestamp AT TIME ZONE 'UTC',
    valid_end_time = (valid_end_date + 1)::timestamp AT TIME ZONE 'UTC';
ALTER TABLE expander_tracker ALTER COLUMN valid_start_time SET NOT NULL;
ALTER TABLE expander_tracker ALTER COLUMN valid_end_time SET NOT NULL;
