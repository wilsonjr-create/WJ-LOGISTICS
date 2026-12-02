-- Preserve irreversible refresh token security states.

CREATE FUNCTION prevent_refresh_token_consumption_reversal()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN

    IF OLD.consumed_at IS NOT NULL
        AND NEW.consumed_at IS DISTINCT FROM OLD.consumed_at
    THEN
        RAISE EXCEPTION
            'Refresh token consumption state is immutable'
            USING ERRCODE = '23514';
    END IF;

    RETURN NEW;

END;
$$;

CREATE TRIGGER trg_protect_refresh_token_consumption
BEFORE UPDATE ON refresh_tokens
FOR EACH ROW
EXECUTE FUNCTION prevent_refresh_token_consumption_reversal();


CREATE FUNCTION prevent_refresh_token_family_revocation_reversal()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN

    IF OLD.revoked_at IS NOT NULL
        AND (
            NEW.revoked_at IS DISTINCT FROM OLD.revoked_at
            OR NEW.revocation_reason IS DISTINCT FROM OLD.revocation_reason
        )
    THEN
        RAISE EXCEPTION
            'Refresh token family revocation state is immutable'
            USING ERRCODE = '23514';
    END IF;

    RETURN NEW;

END;
$$;

CREATE TRIGGER trg_protect_refresh_token_family_revocation
BEFORE UPDATE ON refresh_token_families
FOR EACH ROW
EXECUTE FUNCTION prevent_refresh_token_family_revocation_reversal();
