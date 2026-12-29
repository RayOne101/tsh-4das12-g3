package tn.esprit.tsh.transport.controller;

import static tn.esprit.tsh.transport.controller.TransportText.stripWhitespace;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
class TransporterProfiles {

    private static final String PUBLIC_COLUMNS =
            "id, name, city, zones, vehicle, capacity, base_rate, availability, helper_included, description, active";
    private static final String OWNER_COLUMNS = PUBLIC_COLUMNS + ", phone";

    private final JdbcClient jdbc;

    TransporterProfiles(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    List<Profile> search(String city, String vehicle, boolean helperIncluded,
                         BigDecimal maxRate, BigDecimal minCapacity) {
        return jdbc.sql("SELECT " + PUBLIC_COLUMNS + ", NULL AS phone FROM transporter_profiles " + """
                WHERE active
                  AND (:city = '' OR LOWER(BTRIM(city, :whitespace)) = LOWER(:city)
                       OR POSITION(LOWER(:city) IN LOWER(zones)) > 0)
                  AND (:vehicle = '' OR POSITION(LOWER(:vehicle) IN LOWER(vehicle)) > 0)
                  AND (NOT :helper OR helper_included)
                  AND (:maxRate <= 0 OR base_rate <= :maxRate)
                  AND (:minCapacity <= 0 OR capacity >= :minCapacity)
                ORDER BY name, id
                """)
                .param("city", city)
                .param("whitespace", TransportText.WHITESPACE_CHARACTERS)
                .param("vehicle", vehicle)
                .param("helper", helperIncluded)
                .param("maxRate", maxRate)
                .param("minCapacity", minCapacity)
                .query(Profile.class)
                .list();
    }

    Optional<Profile> findActive(UUID id) {
        return jdbc.sql("SELECT " + PUBLIC_COLUMNS + ", NULL AS phone FROM transporter_profiles WHERE id = :id AND active")
                .param("id", id)
                .query(Profile.class)
                .optional();
    }

    Optional<Profile> findByOwner(String owner) {
        return jdbc.sql("SELECT " + OWNER_COLUMNS + " FROM transporter_profiles WHERE owner_subject = :owner")
                .param("owner", owner)
                .query(Profile.class)
                .optional();
    }

    Optional<UUID> lockActiveId(UUID id) {
        return jdbc.sql("SELECT id FROM transporter_profiles WHERE id = :id AND active FOR UPDATE")
                .param("id", id)
                .query(UUID.class)
                .optional();
    }

    Optional<UUID> lockActiveIdByOwner(String owner) {
        return jdbc.sql("SELECT id FROM transporter_profiles WHERE owner_subject = :owner AND active FOR UPDATE")
                .param("owner", owner)
                .query(UUID.class)
                .optional();
    }

    Optional<UUID> lockIdByOwner(String owner) {
        return jdbc.sql("SELECT id FROM transporter_profiles WHERE owner_subject = :owner FOR UPDATE")
                .param("owner", owner)
                .query(UUID.class)
                .optional();
    }

    @Transactional
    Profile create(String owner, TransporterProfileInput input) {
        bind(jdbc.sql("""
                INSERT INTO transporter_profiles (id, owner_subject, name, phone, city, zones, vehicle, capacity,
                                                  base_rate, availability, helper_included, description)
                VALUES (:id, :owner, :name, :phone, :city, :zones, :vehicle, :capacity,
                        :baseRate, :availability, :helper, :description)
                """), owner, input)
                .param("id", UUID.randomUUID())
                .update();
        return findByOwner(owner).orElseThrow();
    }

    @Transactional
    Optional<Profile> update(String owner, TransporterProfileInput input) {
        bind(jdbc.sql("""
                UPDATE transporter_profiles
                SET name = :name, phone = :phone, city = :city, zones = :zones, vehicle = :vehicle,
                    capacity = :capacity, base_rate = :baseRate, availability = :availability,
                    helper_included = :helper, description = :description, active = TRUE
                WHERE owner_subject = :owner
                """), owner, input).update();
        return findByOwner(owner);
    }

    void deactivate(String owner) {
        jdbc.sql("UPDATE transporter_profiles SET active = FALSE WHERE owner_subject = :owner")
                .param("owner", owner)
                .update();
    }

    private JdbcClient.StatementSpec bind(JdbcClient.StatementSpec statement, String owner,
                                          TransporterProfileInput input) {
        return statement.param("owner", owner)
                .param("name", stripWhitespace(input.name()))
                .param("phone", input.phone())
                .param("city", stripWhitespace(input.city()))
                .param("zones", stripWhitespace(input.zones()))
                .param("vehicle", stripWhitespace(input.vehicle()))
                .param("capacity", input.capacity())
                .param("baseRate", input.baseRate())
                .param("availability", stripWhitespace(input.availability()))
                .param("helper", input.helperIncluded())
                .param("description", input.description() == null ? "" : stripWhitespace(input.description()));
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record Profile(UUID id, String name, String phone, String city, String zones, String vehicle,
                   BigDecimal capacity, BigDecimal baseRate, String availability,
                   boolean helperIncluded, String description, boolean active) {}
}
