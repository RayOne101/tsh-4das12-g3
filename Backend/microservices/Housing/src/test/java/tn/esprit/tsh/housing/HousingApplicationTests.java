package tn.esprit.tsh.housing;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:housing",
        "spring.sql.init.mode=never",
        "eureka.client.enabled=false"
})
class HousingApplicationTests {
    @Test
    void contextLoads() {
    }
}
