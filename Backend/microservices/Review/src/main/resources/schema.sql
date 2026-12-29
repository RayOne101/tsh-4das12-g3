create table if not exists avis (
    id uuid primary key, auteur_id uuid not null, type_cible varchar(32) not null, cible_id uuid not null,
    note integer not null check (note between 1 and 5), commentaire varchar(2000) not null,
    visible boolean not null default true, unique(auteur_id, type_cible, cible_id)
);
create index if not exists avis_cible on avis(type_cible, cible_id);
create table if not exists reclamations (
    id uuid primary key, auteur_id uuid not null, type_cible varchar(32) not null, cible_id uuid not null,
    motif varchar(2000) not null, statut varchar(20) not null
);
create index if not exists reclamations_auteur on reclamations(auteur_id);
