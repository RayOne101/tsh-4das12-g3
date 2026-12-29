package tn.esprit.tsh.colocation;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = {"spring.datasource.url=jdbc:h2:mem:colocation", "eureka.client.enabled=false"})
class ColocationApplicationTests {
    @Test
    void contextLoads() {
    }
}
