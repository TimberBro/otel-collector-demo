package demo.producer;

import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.UUID;

@Service
public class OrderProducer {

    private final KafkaTemplate<String, Map<String, Object>> kafkaTemplate;

    public OrderProducer(KafkaTemplate<String, Map<String, Object>> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }

    public Map<String, Object> sendOrder(Map<String, Object> orderEvent) {
        String key = UUID.randomUUID().toString();
        orderEvent.put("id", key);
        kafkaTemplate.send("orders", key, orderEvent);
        return orderEvent;
    }
}
