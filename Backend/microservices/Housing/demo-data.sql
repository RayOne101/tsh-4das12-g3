BEGIN;

DO $$
BEGIN
    IF (
        SELECT COUNT(*) FROM utilisateurs
         WHERE role = 'ROLE_PROPRIETAIRE' AND email IN (
             'proprietaire1@demo.tsh.tn', 'proprietaire2@demo.tsh.tn', 'proprietaire3@demo.tsh.tn'
         )
    ) <> 3 THEN
        RAISE EXCEPTION 'Importer les trois comptes propriétaires de démonstration avant les annonces.';
    END IF;
END
$$;

INSERT INTO housing_listings (
    id, owner_id, title, city, district, price, kind, rooms, surface, floor, images,
    verified, rating, reviews, available, amenities, description
)
SELECT demo.id, utilisateurs.id, demo.title, demo.city, demo.district, demo.price, demo.kind,
       demo.rooms, demo.surface, demo.floor, demo.images, demo.verified, demo.rating,
       demo.reviews, CURRENT_DATE + demo.wait_days, demo.amenities, demo.description
  FROM (VALUES
    ('appart-lamarsa-lumiere', 'proprietaire1@demo.tsh.tn',
     'Appartement lumineux près de la corniche', 'La Marsa', 'Corniche', 1250, 'appartement', 3, 86, '2e étage',
     ARRAY['/img/interior-marsa.jpg', '/img/kitchen.jpg', '/img/bedroom-marsa.jpg'],
     TRUE, 4.9, 7, 5, ARRAY['Wifi fibre', 'Meublé', 'Cuisine équipée', 'Climatisation', 'Balcon'],
     'Appartement traversant avec deux chambres au calme, un séjour ouvert sur la cuisine et un balcon. La station TGM est à six minutes à pied.'),
    ('studio-ariana-campus', 'proprietaire2@demo.tsh.tn',
     'Studio meublé près du campus', 'Ariana', 'El Ghazala', 620, 'studio', 1, 32, '1er étage',
     ARRAY['/img/studio-ariana.jpg', '/img/bedroom-2.jpg'],
     TRUE, 4.7, 5, 0, ARRAY['Wifi fibre', 'Meublé', 'Cuisine équipée'],
     'Studio indépendant avec kitchenette, salle d’eau et bureau. Les bus pour le campus passent à proximité. Eau et wifi inclus.'),
    ('coloc-sousse-terrasse', 'proprietaire3@demo.tsh.tn',
     'Chambre en colocation avec terrasse', 'Sousse', 'Khezama Est', 480, 'colocation', 3, 110, '3e étage',
     ARRAY['/img/coloc-sousse.jpg', '/img/coloc-room.jpg', '/img/bedroom-2.jpg'],
     TRUE, 4.8, 4, 10, ARRAY['Wifi fibre', 'Meublé', 'Cuisine équipée', 'Balcon'],
     'Chambre privée dans un appartement partagé par deux étudiantes. Grande terrasse commune et cuisine équipée, avec rangements individuels.'),
    ('appart-tunis-bab-bhar', 'proprietaire1@demo.tsh.tn',
     'Deux-pièces rénové à Bab Bhar', 'Tunis', 'Bab Bhar', 890, 'appartement', 2, 64, '4e étage',
     ARRAY['/img/interior-tunis.jpg', '/img/apartment-2.jpg'],
     TRUE, 4.6, 6, 3, ARRAY['Wifi fibre', 'Meublé', 'Cuisine équipée'],
     'Deux-pièces avec cuisine séparée et grandes fenêtres. Accès rapide au métro, au marché central et aux commerces du quartier.'),
    ('chambre-monastir-mer', 'proprietaire3@demo.tsh.tn',
     'Chambre meublée à Skanes', 'Monastir', 'Skanes', 390, 'chambre', 1, 18, 'Rez-de-chaussée',
     ARRAY['/img/bedroom-monastir.jpg', '/img/bedroom-marsa.jpg'],
     FALSE, 4.5, 3, 1, ARRAY['Meublé', 'Wifi fibre', 'Machine à laver'],
     'Chambre avec entrée indépendante et salle d’eau partagée. La plage et la faculté de médecine sont accessibles à vélo.'),
    ('studio-sfax-centre', 'proprietaire2@demo.tsh.tn',
     'Studio équipé au centre de Sfax', 'Sfax', 'Centre', 540, 'studio', 1, 29, '5e étage',
     ARRAY['/img/studio-sfax.jpg', '/img/kitchen.jpg'],
     TRUE, 4.8, 4, 4, ARRAY['Wifi fibre', 'Meublé', 'Cuisine équipée', 'Climatisation', 'Parking'],
     'Studio dans une résidence avec ascenseur et parking. La kitchenette comprend une plaque et un réfrigérateur.'),
    ('appart-ariana-jardin', 'proprietaire2@demo.tsh.tn',
     'Appartement avec accès au jardin', 'Ariana', 'Borj Louzir', 980, 'appartement', 3, 92, 'Rez-de-chaussée',
     ARRAY['/img/interior-modern.jpg', '/img/interior-warm.jpg'],
     FALSE, 0, 0, 20, ARRAY['Cuisine équipée', 'Parking', 'Balcon'],
     'Deux chambres, grand séjour et coin jardin ombragé. Convient à deux étudiants qui cherchent un logement à partager.'),
    ('coloc-tunis-lac', 'proprietaire1@demo.tsh.tn',
     'Colocation aux Berges du Lac avec bureau partagé', 'Tunis', 'Les Berges du Lac', 720, 'colocation', 3, 128, '2e étage',
     ARRAY['/img/living-creative.jpg', '/img/coloc-creative.jpg', '/img/coloc-room.jpg'],
     TRUE, 4.9, 3, 7, ARRAY['Wifi fibre', 'Meublé', 'Cuisine équipée', 'Climatisation'],
     'Chambre meublée dans un appartement où deux colocataires partagent un grand salon et une pièce dédiée au télétravail.'),
    ('coloc-monastir-faculte', 'proprietaire3@demo.tsh.tn',
     'Colocation calme à Monastir', 'Monastir', 'Centre', 450, 'colocation', 2, 75, '1er étage',
     ARRAY['/img/apartment-3.jpg', '/img/bedroom-monastir.jpg', '/img/kitchen.jpg'],
     FALSE, 0, 0, 14, ARRAY['Wifi fibre', 'Meublé', 'Cuisine équipée', 'Balcon'],
     'Une chambre se libère dans un appartement à deux, à proximité de la faculté. Chaque chambre dispose de son espace de travail.')
  ) AS demo(id, email, title, city, district, price, kind, rooms, surface, floor, images,
            verified, rating, reviews, wait_days, amenities, description)
  JOIN utilisateurs ON utilisateurs.email = demo.email AND utilisateurs.role = 'ROLE_PROPRIETAIRE'
ON CONFLICT (id) DO NOTHING;

COMMIT;
