INSERT INTO colocation_profiles (
    utilisateur_id, age, studies, city, budget, bio, tags, avatar,
    schedule_preference, tidiness_preference, guests_preference
)
SELECT u.id, demo.age, demo.studies, demo.city, demo.budget, demo.bio, demo.tags, demo.avatar,
       demo.schedule_preference, demo.tidiness_preference, demo.guests_preference
FROM (VALUES
    ('etudiant1@demo.tsh.tn', 22, 'Génie logiciel, 3e année', 'Ariana', 450,
     'Je cherche une chambre calme près du campus. Je cuisine le week-end et je préfère travailler tôt le matin.',
     ARRAY['Lève-tôt', 'Calme', 'Non-fumeuse'], '/img/avatar-44.jpg', 0, 0, 0),
    ('etudiant2@demo.tsh.tn', 24, 'Finance, M1', 'Tunis', 650,
     'Partant pour partager les repas de temps en temps. Je cherche un logement bien desservi pour mes journées de stage.',
     ARRAY['Horaires flexibles', 'Sociable', 'Cuisine partagée'], '/img/avatar-15.jpg', 1, 1, 1),
    ('etudiant3@demo.tsh.tn', 21, 'Architecture, 2e année', 'La Marsa', 720,
     'Je réalise mes maquettes le soir et je cherche une chambre lumineuse, à distance de marche du TGM.',
     ARRAY['Créative', 'Nocturne', 'Chat accepté'], '/img/avatar-32.jpg', 2, 1, 1),
    ('etudiant4@demo.tsh.tn', 23, 'Électronique, 3e année', 'Sfax', 350,
     'Cycliste et lève-tôt, je cherche un espace simple avec des règles claires pour le ménage et les courses communes.',
     ARRAY['Vélo', 'Organisé', 'Non-fumeur'], '/img/avatar-60.jpg', 0, 0, 1),
    ('etudiant5@demo.tsh.tn', 20, 'Médecine, 2e année', 'Sousse', 520,
     'Je cherche une colocation proche de la faculté, avec des moments calmes pour réviser et une cuisine conviviale.',
     ARRAY['Études au calme', 'Cuisine partagée', 'Horaires flexibles'], '/img/avatar-47.jpg', 1, 1, 0)
) AS demo (email, age, studies, city, budget, bio, tags, avatar,
           schedule_preference, tidiness_preference, guests_preference)
JOIN utilisateurs u ON u.email = demo.email AND u.role = 'ROLE_USER'
ON CONFLICT (utilisateur_id) DO NOTHING;
