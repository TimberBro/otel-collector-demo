package demo.storage.service;

import demo.storage.entity.Order;
import demo.storage.entity.OrderStatus;
import demo.storage.repository.OrderRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@Transactional
public class OrderService {

    private final OrderRepository orderRepository;

    public OrderService(OrderRepository orderRepository) {
        this.orderRepository = orderRepository;
    }

    public Order createOrUpdateOrder(UUID id, String product, int quantity) {
        orderRepository.insertOnConflictDoNothing(id, product, quantity);
        return orderRepository.findById(id)
                .orElseThrow(() -> new IllegalStateException("Order not found after insert: " + id));
    }

    public Order getOrder(UUID id) {
        return orderRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Order not found: " + id));
    }

    public List<Order> getAllOrders() {
        return orderRepository.findAll();
    }

    public Order updateStatus(UUID id, OrderStatus status) {
        orderRepository.updateStatus(id, status);
        return getOrder(id);
    }
}
