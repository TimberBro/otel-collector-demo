package demo.apigateway.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestTemplate;

@Configuration
public class RestClientConfig {

    @Bean
    public RestTemplate producerRestTemplate() {
        return new RestTemplate();
    }

    @Bean
    public RestTemplate storageRestTemplate() {
        return new RestTemplate();
    }

    @Value("${producer.service.url}")
    private String producerUrl;

    @Value("${storage.service.url}")
    private String storageUrl;

    public String getProducerUrl() { return producerUrl; }
    public String getStorageUrl() { return storageUrl; }
}
