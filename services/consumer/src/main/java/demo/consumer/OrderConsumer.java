package demo.consumer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.annotation.RetryableTopic;
import org.springframework.retry.annotation.Backoff;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.Map;
import java.util.UUID;

@Service
public class OrderConsumer {

    private static final Logger log = LoggerFactory.getLogger(OrderConsumer.class);

    private final RestTemplate restTemplate;
    private final String storageUrl;

    public OrderConsumer(@Value("${storage.service.url}") String storageUrl) {
        this.storageUrl = storageUrl;
        this.restTemplate = new RestTemplate();
    }

    @RetryableTopic(attempts = "3", backoff = @Backoff(delay = 500))
    @KafkaListener(topics = "orders", groupId = "order-consumer-group")
    public void consumeOrder(Map<String, Object> event) {
        log.info("Received order event: {}", event);

        String id = (String) event.get("id");
        String product = (String) event.get("product");
        int quantity = ((Number) event.get("quantity")).intValue();

        Map<String, Object> body = Map.of(
                "id", id,
                "product", product,
                "quantity", quantity
        );

        try {
            ResponseEntity<Map> response = restTemplate.postForEntity(storageUrl + "/api/orders", body, Map.class);
            String persistedId = (String) response.getBody().get("id");
            log.info("Order persisted in storage: {} -> {}", id, persistedId);

            restTemplate.patchForObject(
                    storageUrl + "/api/orders/" + persistedId + "/status?status=PROCESSING",
                    null,
                    Map.class
            );
            log.info("Order status updated to PROCESSING: {}", persistedId);
        } catch (Exception e) {
            log.error("Failed to process order: {}", id, e);
        }
    }
}
