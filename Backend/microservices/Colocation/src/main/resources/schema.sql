CREATE TABLE IF NOT EXISTS colocation_profiles (
    utilisateur_id UUID PRIMARY KEY,
    age INTEGER NOT NULL CHECK (age >= 18),
    studies VARCHAR(120) NOT NULL,
    city VARCHAR(80) NOT NULL,
    budget INTEGER NOT NULL CHECK (budget > 0),
    bio VARCHAR(500) NOT NULL,
    tags VARCHAR(60) ARRAY NOT NULL,
    avatar VARCHAR(512),
    schedule_preference INTEGER NOT NULL CHECK (schedule_preference BETWEEN 0 AND 2),
    tidiness_preference INTEGER NOT NULL CHECK (tidiness_preference BETWEEN 0 AND 2),
    guests_preference INTEGER NOT NULL CHECK (guests_preference BETWEEN 0 AND 2),
    active BOOLEAN NOT NULL DEFAULT TRUE
);
