package tn.esprit.tsh.housing;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/logements/annonces")
class HousingCatalogController {
    private static final String LISTINGS = """
            SELECT housing_listings.*, utilisateurs.nom AS owner_name,
                   utilisateurs.photo_url AS owner_avatar, utilisateurs.verifie AS owner_verified
              FROM housing_listings JOIN utilisateurs ON utilisateurs.id = housing_listings.owner_id
            """;
    private static final String PUBLIC_LISTINGS = LISTINGS + " WHERE housing_listings.status = 'publiee'";
    private static final String ORDER_BY = " ORDER BY housing_listings.available, housing_listings.id";

    private final JdbcTemplate jdbc;

    HousingCatalogController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping
    List<Listing> findPublished() {
        return jdbc.query(PUBLIC_LISTINGS + ORDER_BY, this::listing);
    }

    @GetMapping("/me")
    List<Listing> findMine(@AuthenticationPrincipal Jwt jwt) {
        return jdbc.query(LISTINGS + " WHERE utilisateurs.keycloak_id = ?" + ORDER_BY, this::listing, jwt.getSubject());
    }

    @GetMapping("/{id}")
    ResponseEntity<Listing> findPublished(@PathVariable String id) {
        return ResponseEntity.of(jdbc.query(PUBLIC_LISTINGS + " AND housing_listings.id = ?", this::listing, id)
                .stream().findFirst());
    }

    private Listing listing(ResultSet result, int rowNumber) throws SQLException {
        List<String> images = strings(result, "images");
        Owner owner = new Owner(result.getString("owner_name"),
                result.getString("owner_avatar"), result.getBoolean("owner_verified"));
        boolean verified = result.getBoolean("verified");
        return new Listing(result.getString("id"), result.getString("title"), result.getString("city"),
                result.getString("district"), result.getBigDecimal("price"), result.getString("kind"),
                result.getInt("rooms"), result.getInt("surface"), result.getString("floor"),
                images.get(0), images, verified, result.getBigDecimal("rating"), result.getInt("reviews"),
                result.getObject("available", LocalDate.class), strings(result, "amenities"), owner,
                result.getString("description"), verified ? "Vérifié" : null, result.getString("status"));
    }

    private List<String> strings(ResultSet result, String column) throws SQLException {
        return Arrays.asList((String[]) result.getArray(column).getArray());
    }

    public record Owner(String name, String avatar, boolean verified) {}

    public record Listing(String id, String title, String city, String district, BigDecimal price,
                          String kind, int rooms, int surface, String floor, String image, List<String> images,
                          boolean verified, BigDecimal rating, int reviews, LocalDate available,
                          List<String> amenities, Owner owner, String description, String badge, String status) {}
}
