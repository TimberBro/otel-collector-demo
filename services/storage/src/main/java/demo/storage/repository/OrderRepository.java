package demo.storage.repository;

import demo.storage.entity.Order;
import demo.storage.entity.OrderStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class OrderRepository {

    private final JdbcTemplate jdbc;

    private final RowMapper<Order> rowMapper = (rs, rowNum) -> new Order(
            rs.getObject("id", UUID.class),
            rs.getString("product"),
            rs.getInt("quantity"),
            OrderStatus.valueOf(rs.getString("status")),
            rs.getTimestamp("created_at").toInstant()
    );

    public OrderRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void insertOnConflictDoNothing(UUID id, String product, int quantity) {
        jdbc.update(
                "INSERT INTO orders (id, product, quantity, status, created_at) VALUES (?, ?, ?, 'CREATED', now()) ON CONFLICT (id) DO NOTHING",
                id, product, quantity
        );
    }

    public Optional<Order> findById(UUID id) {
        List<Order> result = jdbc.query("SELECT * FROM orders WHERE id = ?", rowMapper, id);
        return result.stream().findFirst();
    }

    public List<Order> findAll() {
        return jdbc.query("SELECT * FROM orders", rowMapper);
    }

    public void updateStatus(UUID id, OrderStatus status) {
        jdbc.update("UPDATE orders SET status = ? WHERE id = ?", status.name(), id);
    }
}
