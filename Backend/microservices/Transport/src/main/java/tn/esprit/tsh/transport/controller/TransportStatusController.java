package tn.esprit.tsh.transport.controller;

import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/transports")
class TransportStatusController {

    @GetMapping("/status")
    Map<String, String> status() {
        return Map.of("service", "Transport", "status", "UP");
    }
}
