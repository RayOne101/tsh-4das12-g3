DO $$
BEGIN
    IF NOT EXISTS (
        SELECT FROM pg_constraint
        WHERE conrelid = 'utilisateurs'::regclass
          AND conname = 'utilisateurs_role_check'
          AND pg_get_constraintdef(oid) LIKE '%ROLE_TRANSPORTEUR%'
    ) THEN
        ALTER TABLE utilisateurs DROP CONSTRAINT IF EXISTS utilisateurs_role_check;
        ALTER TABLE utilisateurs ADD CONSTRAINT utilisateurs_role_check
            CHECK (role IN ('ROLE_USER', 'ROLE_ADMIN', 'ROLE_PROPRIETAIRE', 'ROLE_TRANSPORTEUR'));
    END IF;
END;
$$;^^^
