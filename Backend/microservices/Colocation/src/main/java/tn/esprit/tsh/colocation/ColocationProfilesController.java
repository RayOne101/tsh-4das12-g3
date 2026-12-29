package tn.esprit.tsh.colocation;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;

@RestController
class ColocationProfilesController {
    private final JdbcTemplate jdbc;

    ColocationProfilesController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping("/api/colocations/profils")
    List<Profile> list() {
        return jdbc.query("""
                SELECT u.id, u.nom, u.verifie, COALESCE(u.photo_url, p.avatar) AS avatar,
                       p.age, p.studies, p.city, p.budget, p.bio, p.tags,
                       p.schedule_preference, p.tidiness_preference, p.guests_preference
                FROM colocation_profiles p
                JOIN utilisateurs u ON u.id = p.utilisateur_id
                WHERE p.active AND u.role = 'ROLE_USER'
                ORDER BY u.nom, u.id
                """, (row, index) -> new Profile(
                row.getObject("id", UUID.class), row.getString("nom"), row.getInt("age"),
                row.getString("studies"), row.getString("city"), row.getInt("budget"),
                row.getString("bio"), Arrays.stream((Object[]) row.getArray("tags").getArray())
                        .map(String.class::cast).toList(), row.getString("avatar"), row.getBoolean("verifie"),
                List.of(row.getInt("schedule_preference"), row.getInt("tidiness_preference"),
                        row.getInt("guests_preference"))
        ));
    }

    record Profile(UUID id, String name, int age, String studies, String city, int budget, String bio,
                   List<String> tags, String avatar, boolean verified, List<Integer> preferences) {}
}
