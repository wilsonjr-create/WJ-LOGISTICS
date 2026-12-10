-- A revoked demo session must never become active again.
-- Applies exclusively to the isolated demonstration database.

CREATE FUNCTION public.enforce_demo_session_revocation()
RETURNS trigger
LANGUAGE plpgsql
SET search_path = pg_catalog
AS $function$
BEGIN
    IF OLD.revoked_at IS NOT NULL
       AND NEW.revoked_at IS DISTINCT FROM OLD.revoked_at
    THEN
        RAISE EXCEPTION
            'Demo session revocation is irreversible'
            USING ERRCODE = '23514';
    END IF;

    RETURN NEW;
END;
$function$;

CREATE TRIGGER trg_demo_session_irreversible_revocation
BEFORE UPDATE OF revoked_at
ON public.demo_sessions
FOR EACH ROW
EXECUTE FUNCTION public.enforce_demo_session_revocation();
