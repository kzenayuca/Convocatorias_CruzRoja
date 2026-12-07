-- DA-07: el listado paginado filtra por fin, ordena por inicio e id y comprueba asistencia propia.
CREATE INDEX IF NOT EXISTS callout_listing_order ON callouts(start_at, id);
CREATE INDEX IF NOT EXISTS callout_listing_end ON callouts(end_at);
CREATE INDEX IF NOT EXISTS attendance_callout_volunteer
    ON attendance_records(callout_id, volunteer_id) WHERE check_in IS NOT NULL;
