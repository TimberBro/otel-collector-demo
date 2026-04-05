package demo.apigateway;

import demo.apigateway.config.RestClientConfig;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestTemplate;

import java.util.Map;

@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private final RestTemplate producerRestTemplate;
    private final RestTemplate storageRestTemplate;
    private final RestClientConfig config;

    public OrderController(RestTemplate producerRestTemplate,
                           RestTemplate storageRestTemplate,
                           RestClientConfig config) {
        this.producerRestTemplate = producerRestTemplate;
        this.storageRestTemplate = storageRestTemplate;
        this.config = config;
    }

    @PostMapping
    public ResponseEntity<Map> createOrder(@RequestBody Map<String, Object> body) {
        return producerRestTemplate.postForEntity(
                config.getProducerUrl() + "/api/orders", body, Map.class);
    }

    @GetMapping("/{id}")
    public ResponseEntity<Map> getOrder(@PathVariable String id) {
        return storageRestTemplate.getForEntity(
                config.getStorageUrl() + "/api/orders/" + id, Map.class);
    }

    @GetMapping
    public ResponseEntity<Map[]> getAllOrders() {
        return storageRestTemplate.getForEntity(
                config.getStorageUrl() + "/api/orders", Map[].class);
    }
}
